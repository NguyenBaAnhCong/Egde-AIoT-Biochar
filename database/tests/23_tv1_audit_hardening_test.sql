\set ON_ERROR_STOP 1
BEGIN;

CREATE TEMP TABLE audit_probe (
    record_id UUID NOT NULL,
    part_id UUID NOT NULL,
    password_hash TEXT,
    key_hash TEXT,
    payload JSONB,
    PRIMARY KEY (record_id, part_id)
);

CREATE TRIGGER trg_audit_probe
AFTER INSERT OR UPDATE OR DELETE ON audit_probe
FOR EACH ROW EXECUTE FUNCTION audit.log_change('record_id', 'part_id');

DO $$
DECLARE
    v_actor_id UUID := gen_random_uuid();
    v_record_id UUID := gen_random_uuid();
    v_part_id UUID := gen_random_uuid();
    v_audit_id BIGINT;
    v_old_data JSONB;
    v_new_data JSONB;
    v_changed TEXT[];
    v_org_id UUID;
    v_parameter_code TEXT;
    v_role_id UUID;
    v_permission_id UUID;
    v_user_id UUID;
    v_actor_type TEXT;
    v_reading_id BIGINT;
    v_lineage_actor_id UUID;
    v_lineage_actor_type TEXT;
    v_lineage_reason TEXT;
BEGIN
    PERFORM set_config('app.audit_actor_id', v_actor_id::TEXT, true);
    PERFORM set_config('app.audit_actor_type', 'GATEWAY', true);
    PERFORM set_config('app.user_id', '', true);
    PERFORM set_config('app.change_reason', 'audit hardening test', true);

    INSERT INTO audit_probe (record_id, part_id, password_hash, key_hash, payload)
    VALUES (
        v_record_id, v_part_id, 'password-secret', 'key-secret',
        '{"settings":{"access_token":"nested-secret","retained":"visible"},
          "items":[{"token":"array-secret","retained":"also-visible"}],
          "api_key_id":"not-a-secret"}'::JSONB);
    UPDATE audit_probe
       SET password_hash = 'updated-password-secret',
           key_hash = 'updated-key-secret'
     WHERE record_id = v_record_id AND part_id = v_part_id;

    SELECT audit_log_id, old_data, new_data, changed_fields
      INTO v_audit_id, v_old_data, v_new_data, v_changed
      FROM audit.audit_logs
     WHERE table_name = 'audit_probe'
       AND record_pk = jsonb_build_object('record_id', v_record_id, 'part_id', v_part_id)
       AND operation = 'UPDATE'
     ORDER BY audit_log_id DESC
     LIMIT 1;

    IF v_audit_id IS NULL THEN
        RAISE EXCEPTION 'Missing UPDATE audit event for composite primary key';
    END IF;
    IF v_new_data ? 'password_hash' OR v_new_data ? 'key_hash'
       OR v_new_data::TEXT LIKE '%password-secret%'
       OR v_new_data::TEXT LIKE '%key-secret%'
       OR v_new_data::TEXT LIKE '%nested-secret%'
       OR v_new_data::TEXT LIKE '%array-secret%'
       OR v_old_data::TEXT LIKE '%password-secret%'
       OR v_old_data::TEXT LIKE '%key-secret%'
       OR v_old_data::TEXT LIKE '%nested-secret%'
       OR v_old_data::TEXT LIKE '%array-secret%' THEN
        RAISE EXCEPTION 'Sensitive values were not recursively redacted: %', v_new_data;
    END IF;
    IF EXISTS (
        SELECT 1
          FROM audit.audit_logs
         WHERE table_name = 'audit_probe'
           AND record_pk = jsonb_build_object('record_id', v_record_id, 'part_id', v_part_id)
           AND operation = 'INSERT'
           AND (new_data::TEXT LIKE '%password-secret%'
                OR new_data::TEXT LIKE '%key-secret%'
                OR new_data::TEXT LIKE '%nested-secret%'
                OR new_data::TEXT LIKE '%array-secret%')
    ) THEN
        RAISE EXCEPTION 'Sensitive values leaked in INSERT audit event';
    END IF;
    IF v_new_data #>> '{payload,settings,retained}' <> 'visible'
       OR v_new_data #>> '{payload,items,0,retained}' <> 'also-visible'
       OR v_new_data #>> '{payload,api_key_id}' <> 'not-a-secret' THEN
        RAISE EXCEPTION 'Redaction removed non-sensitive fields: %', v_new_data;
    END IF;
    IF NOT ('credential_changed' = ANY(v_changed))
       OR 'password_hash' = ANY(v_changed)
       OR 'key_hash' = ANY(v_changed) THEN
        RAISE EXCEPTION 'Sensitive field changes were not represented safely: %', v_changed;
    END IF;
    IF EXISTS (
        SELECT 1
          FROM audit.audit_logs
         WHERE table_name = 'audit_probe'
           AND record_pk = jsonb_build_object('record_id', v_record_id, 'part_id', v_part_id)
           AND actor_type <> 'GATEWAY'
    ) THEN
        RAISE EXCEPTION 'Gateway actor type was not preserved';
    END IF;

    SELECT reading_id INTO v_reading_id
      FROM iot.sensor_readings
     WHERE quality_status <> 'CORRECTED'
     ORDER BY reading_id
     LIMIT 1;
    IF v_reading_id IS NULL THEN
        RAISE EXCEPTION 'Seed data is required to test correction lineage';
    END IF;
    UPDATE iot.sensor_readings
       SET quality_status = 'CORRECTED'
     WHERE reading_id = v_reading_id
       AND quality_status <> 'CORRECTED';
    SELECT actor_id, actor_type, reason
      INTO v_lineage_actor_id, v_lineage_actor_type, v_lineage_reason
      FROM data_quality.data_audit
     WHERE source_table = 'iot.sensor_readings'
       AND record_id = v_reading_id::TEXT
     ORDER BY audit_id DESC
     LIMIT 1;
    IF v_lineage_actor_id <> v_actor_id
       OR v_lineage_actor_type <> 'GATEWAY'
       OR v_lineage_reason <> 'audit hardening test' THEN
        RAISE EXCEPTION 'Correction lineage lost gateway actor or reason';
    END IF;

    PERFORM set_config('app.audit_actor_id', v_actor_id::TEXT, true);
    PERFORM set_config('app.audit_actor_type', 'USER', true);
    PERFORM set_config('app.user_id', v_actor_id::TEXT, true);

    INSERT INTO iam.organizations (code, name, org_type)
    VALUES ('AUDIT_' || upper(substr(replace(gen_random_uuid()::TEXT, '-', ''), 1, 8)),
            'Audit test organization', 'RESEARCH')
    RETURNING organization_id INTO v_org_id;

    SELECT actor_type INTO STRICT v_actor_type
      FROM audit.audit_logs
     WHERE schema_name = 'iam'
       AND table_name = 'organizations'
       AND record_pk ->> 'organization_id' = v_org_id::TEXT
     ORDER BY audit_log_id DESC
     LIMIT 1;
    IF v_actor_type <> 'USER' THEN
        RAISE EXCEPTION 'Organization changes should be attributed to USER';
    END IF;

    v_parameter_code := 'AUDIT_' || upper(substr(replace(gen_random_uuid()::TEXT, '-', ''), 1, 8));
    INSERT INTO ref.parameters (parameter_code, name_vi, unit, category)
    VALUES (v_parameter_code, 'Audit test parameter', 'unit', 'ENV');
    IF NOT EXISTS (
        SELECT 1
          FROM audit.audit_logs
         WHERE schema_name = 'ref'
           AND table_name = 'parameters'
           AND record_pk ->> 'parameter_code' = v_parameter_code
           AND actor_type = 'USER'
    ) THEN
        RAISE EXCEPTION 'Reference parameter changes are not audited';
    END IF;

    INSERT INTO iam.roles (role_code, name)
    VALUES ('AUDIT_' || upper(substr(replace(gen_random_uuid()::TEXT, '-', ''), 1, 8)),
            'Audit test role')
    RETURNING role_id INTO v_role_id;
    INSERT INTO iam.permissions (permission_code, domain, action)
    VALUES ('audit.test.' || lower(substr(replace(gen_random_uuid()::TEXT, '-', ''), 1, 8)),
            'audit', 'READ')
    RETURNING permission_id INTO v_permission_id;

    INSERT INTO iam.role_permissions (role_id, permission_id)
    VALUES (v_role_id, v_permission_id);
    IF NOT EXISTS (
        SELECT 1
          FROM audit.audit_logs
         WHERE schema_name = 'iam'
           AND table_name = 'role_permissions'
           AND record_pk ->> 'role_id' = v_role_id::TEXT
           AND record_pk ->> 'permission_id' = v_permission_id::TEXT
    ) THEN
        RAISE EXCEPTION 'Role-permission audit event is missing its composite key';
    END IF;

    INSERT INTO iam.users (username, email, full_name)
    VALUES ('audit_' || lower(substr(replace(gen_random_uuid()::TEXT, '-', ''), 1, 12)),
            'audit_' || lower(substr(replace(gen_random_uuid()::TEXT, '-', ''), 1, 12)) || '@example.test',
            'Audit test user')
    RETURNING user_id INTO v_user_id;
    INSERT INTO iam.user_roles (user_id, role_id)
    VALUES (v_user_id, v_role_id);
    IF NOT EXISTS (
        SELECT 1
          FROM audit.audit_logs
         WHERE schema_name = 'iam'
           AND table_name = 'user_roles'
           AND record_pk ->> 'user_id' = v_user_id::TEXT
           AND record_pk ->> 'role_id' = v_role_id::TEXT
    ) THEN
        RAISE EXCEPTION 'User-role audit event is missing its composite key';
    END IF;
END;
$$;

SELECT 'PASS' AS result, 'audit redaction, actor types, trigger coverage, composite keys' AS check_name;
ROLLBACK;
