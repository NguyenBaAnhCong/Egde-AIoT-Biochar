CREATE OR REPLACE FUNCTION audit.is_sensitive_field(p_key TEXT)
RETURNS BOOLEAN
LANGUAGE SQL
IMMUTABLE
PARALLEL SAFE
AS $$
    SELECT regexp_replace(lower(p_key), '[^a-z0-9]', '', 'g') IN
               ('apikey', 'apikeyhash', 'apikeyvalue', 'keyhash', 'credentialvalue')
        OR regexp_replace(lower(p_key), '[^a-z0-9]', '', 'g')
               ~ '(password|passwd|passphrase|secret|token|credential|authorization|privatekey)';
$$;

CREATE OR REPLACE FUNCTION audit.redact_sensitive(p_value JSONB)
RETURNS JSONB
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    v_redacted JSONB;
BEGIN
    IF p_value IS NULL THEN
        RETURN NULL;
    ELSIF jsonb_typeof(p_value) = 'object' THEN
        SELECT COALESCE(
                   jsonb_object_agg(key, audit.redact_sensitive(value)),
                   '{}'::jsonb)
          INTO v_redacted
          FROM jsonb_each(p_value)
         WHERE NOT audit.is_sensitive_field(key);
        RETURN v_redacted;
    ELSIF jsonb_typeof(p_value) = 'array' THEN
        SELECT COALESCE(
                   jsonb_agg(audit.redact_sensitive(value) ORDER BY ordinal),
                   '[]'::jsonb)
          INTO v_redacted
          FROM jsonb_array_elements(p_value) WITH ORDINALITY AS item(value, ordinal);
        RETURN v_redacted;
    END IF;
    RETURN p_value;
END;
$$;

CREATE OR REPLACE FUNCTION audit.log_change()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_old_raw JSONB;
    v_new_raw JSONB;
    v_old JSONB;
    v_new JSONB;
    v_record JSONB;
    v_pk JSONB;
    v_changed TEXT[];
    v_actor_id_text TEXT;
    v_actor_type TEXT;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        v_old_raw := to_jsonb(OLD);
        v_old := audit.redact_sensitive(v_old_raw);
    END IF;
    IF TG_OP <> 'DELETE' THEN
        v_new_raw := to_jsonb(NEW);
        v_new := audit.redact_sensitive(v_new_raw);
    END IF;

    v_record := COALESCE(v_new_raw, v_old_raw);
    SELECT jsonb_object_agg(pk.column_name, v_record -> pk.column_name)
      INTO v_pk
      FROM unnest(TG_ARGV) AS pk(column_name);

    IF TG_OP = 'UPDATE' THEN
        SELECT array_agg(changed.field_name ORDER BY changed.field_name)
          INTO v_changed
          FROM (
              SELECT DISTINCT CASE
                         WHEN audit.is_sensitive_field(field.key) THEN 'credential_changed'
                         ELSE field.key
                     END AS field_name
                FROM jsonb_each(v_new_raw) AS field
               WHERE field.value IS DISTINCT FROM (v_old_raw -> field.key)
                 AND field.key NOT IN ('updated_at', 'last_seen_at', 'battery_v')
          ) AS changed;
        IF v_changed IS NULL THEN
            RETURN NULL;
        END IF;
    END IF;

    v_actor_id_text := COALESCE(
        NULLIF(current_setting('app.audit_actor_id', true), ''),
        NULLIF(current_setting('app.user_id', true), ''));
    v_actor_type := COALESCE(
        NULLIF(current_setting('app.audit_actor_type', true), ''),
        CASE WHEN v_actor_id_text IS NULL THEN 'SYSTEM' ELSE 'USER' END);

    IF v_actor_type NOT IN ('USER', 'SYSTEM', 'GATEWAY') THEN
        RAISE EXCEPTION 'Invalid audit actor type: %', v_actor_type;
    END IF;
    IF v_actor_type = 'GATEWAY' AND v_actor_id_text IS NULL THEN
        RAISE EXCEPTION 'Gateway audit events require an actor id';
    END IF;

    INSERT INTO audit.audit_logs (
        actor_id, actor_type, schema_name, table_name, operation,
        record_pk, old_data, new_data, changed_fields)
    VALUES (
        v_actor_id_text::UUID, v_actor_type, TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP,
        v_pk, v_old, v_new, v_changed);
    RETURN NULL;
END;
$$;

CREATE OR REPLACE FUNCTION audit.log_reading_correction()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_actor_id_text TEXT;
    v_actor_type TEXT;
BEGIN
    IF NEW.quality_status = 'CORRECTED' AND OLD.quality_status IS DISTINCT FROM 'CORRECTED' THEN
        v_actor_id_text := COALESCE(
            NULLIF(current_setting('app.audit_actor_id', true), ''),
            NULLIF(current_setting('app.user_id', true), ''));
        v_actor_type := COALESCE(
            NULLIF(current_setting('app.audit_actor_type', true), ''),
            CASE WHEN v_actor_id_text IS NULL THEN 'SYSTEM' ELSE 'USER' END);

        IF v_actor_type NOT IN ('USER', 'SYSTEM', 'GATEWAY') THEN
            RAISE EXCEPTION 'Invalid audit actor type: %', v_actor_type;
        END IF;
        IF v_actor_type = 'GATEWAY' AND v_actor_id_text IS NULL THEN
            RAISE EXCEPTION 'Gateway audit events require an actor id';
        END IF;

        INSERT INTO data_quality.data_audit (
            source_table, record_id, action, reason, old_value, new_value, actor_id, actor_type)
        VALUES (
            'iot.sensor_readings', NEW.reading_id::TEXT, 'CLEAN',
            COALESCE(NULLIF(current_setting('app.change_reason', true), ''), 'Manual correction'),
            jsonb_build_object(
                'ph', OLD.ph, 'ec', OLD.ec, 'soil_moisture', OLD.soil_moisture,
                'soil_temperature', OLD.soil_temperature, 'n', OLD.n, 'p', OLD.p, 'k', OLD.k,
                'quality_status', OLD.quality_status),
            jsonb_build_object(
                'ph', NEW.ph, 'ec', NEW.ec, 'soil_moisture', NEW.soil_moisture,
                'soil_temperature', NEW.soil_temperature, 'n', NEW.n, 'p', NEW.p, 'k', NEW.k,
                'quality_status', NEW.quality_status),
            v_actor_id_text::UUID, v_actor_type);
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_audit ON iam.user_roles;
CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON iam.user_roles
    FOR EACH ROW EXECUTE FUNCTION audit.log_change('user_id', 'role_id');

DROP TRIGGER IF EXISTS trg_audit ON iam.role_permissions;
CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON iam.role_permissions
    FOR EACH ROW EXECUTE FUNCTION audit.log_change('role_id', 'permission_id');

DO $$
DECLARE
    t RECORD;
BEGIN
    FOR t IN
        SELECT * FROM (VALUES
            ('iam', 'organizations', 'organization_id'),
            ('iam', 'roles', 'role_id'),
            ('iam', 'permissions', 'permission_id'),
            ('ref', 'parameters', 'parameter_code'),
            ('farm', 'sites', 'site_id'),
            ('farm', 'crops', 'crop_id'),
            ('farm', 'crop_seasons', 'crop_season_id'),
            ('experiment', 'growth_stages', 'growth_stage_id'),
            ('experiment', 'plot_growth_stages', 'plot_growth_stage_id'),
            ('biochar', 'feedstock_batches', 'feedstock_batch_id'),
            ('biochar', 'enrichment_batches', 'enrichment_batch_id'),
            ('biochar', 'enrichment_results', 'enrichment_result_id'),
            ('iot', 'sensors', 'sensor_id'),
            ('calibration', 'reference_devices', 'reference_device_id'),
            ('calibration', 'calibration_sessions', 'session_id'),
            ('calibration', 'calibration_points', 'point_id'),
            ('laboratory', 'lab_methods', 'method_id'),
            ('laboratory', 'soil_samples', 'sample_id'),
            ('dataset', 'datasets', 'dataset_id'),
            ('dataset', 'labels', 'label_id'),
            ('ml', 'models', 'model_id'),
            ('ml', 'model_metrics', 'metric_id'),
            ('ota', 'rollback_events', 'rollback_id'),
            ('reporting', 'reports', 'report_id'),
            ('reporting', 'economic_results', 'economic_result_id')
        ) AS targets(schema_name, table_name, primary_key)
    LOOP
        IF NOT EXISTS (
            SELECT 1
              FROM pg_trigger
             WHERE tgrelid = to_regclass(format('%I.%I', t.schema_name, t.table_name))
               AND tgname = 'trg_audit'
               AND NOT tgisinternal
        ) THEN
            EXECUTE format(
                'CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON %I.%I
                 FOR EACH ROW EXECUTE FUNCTION audit.log_change(%L)',
                t.schema_name, t.table_name, t.primary_key);
        END IF;
    END LOOP;
END;
$$;
