-- =====================================================================
-- 21_tv6_ml_ota_rules.sql : TV6 - quy tắc vòng đời model và OTA
--  1. Chỉ duyệt model version đang TRAINED hoặc VALIDATING (không hạ bản DEPLOYED về APPROVED)
--  2. Gói MODEL phải trỏ tới version đã duyệt; chỉ triển khai gói RELEASED; gói REVOKED không phát hành lại
--  3. Không cho 2 lượt OTA chạy song song trên cùng thiết bị
--  4. ACTIVE bắt buộc compatibility_ok
--  5. Mỗi gateway chỉ một model DEPLOYED; rollback trả đúng trạng thái model/firmware
-- Giữ nguyên luật độ trễ EDGE của migration 20 (đọc cột passed từ ml.v_model_acceptance).
-- =====================================================================

CREATE OR REPLACE FUNCTION ml.approve_model_version(p_model_version_id UUID, p_user UUID)
RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE
    v_task   VARCHAR;
    v_passed BOOLEAN;
    v_status VARCHAR;
BEGIN
    SELECT a.task_type, a.passed, a.status INTO v_task, v_passed, v_status
    FROM ml.v_model_acceptance a WHERE a.model_version_id = p_model_version_id;
    IF v_task IS NULL THEN
        RAISE EXCEPTION 'Model version % không tồn tại', p_model_version_id;
    END IF;
    IF v_status NOT IN ('TRAINED','VALIDATING') THEN
        RAISE EXCEPTION 'Model version đang ở trạng thái %, chỉ duyệt được bản TRAINED hoặc VALIDATING', v_status;
    END IF;
    IF v_task IN ('CLASSIFICATION','ANOMALY_DETECTION') AND NOT v_passed THEN
        RAISE EXCEPTION 'Model version % chưa đạt tiêu chí nghiệm thu (ACC≥0.90, P≥0.90, R≥0.80, F1≥0.85, EDGE p95≤2000ms)',
            p_model_version_id;
    END IF;
    UPDATE ml.model_versions
    SET status = 'APPROVED', approved_by = p_user, approved_at = now()
    WHERE model_version_id = p_model_version_id;
END;
$$;

CREATE OR REPLACE FUNCTION ota.check_package()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_status VARCHAR;
BEGIN
    IF NEW.package_type = 'MODEL'
       AND (TG_OP = 'INSERT' OR NEW.model_version_id IS DISTINCT FROM OLD.model_version_id OR NEW.status IS DISTINCT FROM OLD.status)
       AND NEW.status <> 'REVOKED' THEN
        SELECT status INTO v_status FROM ml.model_versions WHERE model_version_id = NEW.model_version_id;
        IF v_status NOT IN ('APPROVED','DEPLOYED') THEN
            RAISE EXCEPTION 'Model version của gói đang ở trạng thái %, cần được duyệt trước khi đóng gói OTA', v_status;
        END IF;
    END IF;
    IF TG_OP = 'UPDATE' AND OLD.status = 'REVOKED' AND NEW.status <> 'REVOKED' THEN
        RAISE EXCEPTION 'Gói đã thu hồi không thể phát hành lại';
    END IF;
    IF TG_OP = 'UPDATE' AND OLD.status = 'RELEASED' AND NEW.status = 'DRAFT' THEN
        RAISE EXCEPTION 'Gói đã phát hành không thể trở về DRAFT';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_ota_package_check ON ota.ota_packages;
CREATE TRIGGER trg_ota_package_check BEFORE INSERT OR UPDATE ON ota.ota_packages
    FOR EACH ROW EXECUTE FUNCTION ota.check_package();

CREATE OR REPLACE FUNCTION ota.prepare_deployment()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_pkg ota.ota_packages%ROWTYPE;
BEGIN
    SELECT * INTO v_pkg FROM ota.ota_packages WHERE package_id = NEW.package_id;
    IF v_pkg.status <> 'RELEASED' THEN
        RAISE EXCEPTION 'Chỉ triển khai được gói RELEASED, gói % đang %', v_pkg.package_code, v_pkg.status;
    END IF;
    IF v_pkg.package_type = 'MODEL' AND NEW.node_id IS NOT NULL THEN
        RAISE EXCEPTION 'Gói MODEL chỉ triển khai cho gateway';
    END IF;
    IF NEW.previous_package_id IS NULL THEN
        SELECT d.package_id INTO NEW.previous_package_id
        FROM ota.ota_deployments d
        JOIN ota.ota_packages p ON p.package_id = d.package_id
        WHERE d.gateway_id = NEW.gateway_id
          AND d.node_id IS NOT DISTINCT FROM NEW.node_id
          AND d.status = 'ACTIVE'
          AND p.package_type = v_pkg.package_type
          AND d.package_id <> NEW.package_id
        ORDER BY d.finished_at DESC NULLS LAST, d.created_at DESC
        LIMIT 1;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_ota_prepare ON ota.ota_deployments;
CREATE TRIGGER trg_ota_prepare BEFORE INSERT ON ota.ota_deployments
    FOR EACH ROW EXECUTE FUNCTION ota.prepare_deployment();

CREATE UNIQUE INDEX IF NOT EXISTS ux_ota_one_running_per_target
    ON ota.ota_deployments (gateway_id, COALESCE(node_id, '00000000-0000-0000-0000-000000000000'::uuid))
    WHERE status IN ('PENDING','DOWNLOADING','VERIFY');

ALTER TABLE ota.ota_deployments DROP CONSTRAINT IF EXISTS ck_ota_active_compatible;
ALTER TABLE ota.ota_deployments
    ADD CONSTRAINT ck_ota_active_compatible CHECK (status <> 'ACTIVE' OR compatibility_ok IS TRUE) NOT VALID;

CREATE OR REPLACE FUNCTION ml.refresh_deployed_status(p_model_version_id UUID)
RETURNS VOID LANGUAGE plpgsql AS $$
BEGIN
    IF p_model_version_id IS NULL THEN
        RETURN;
    END IF;
    IF EXISTS (SELECT 1 FROM iot.gateways WHERE current_model_version_id = p_model_version_id) THEN
        UPDATE ml.model_versions SET status = 'DEPLOYED'
        WHERE model_version_id = p_model_version_id AND status <> 'DEPLOYED';
    ELSE
        UPDATE ml.model_versions SET status = 'APPROVED'
        WHERE model_version_id = p_model_version_id AND status = 'DEPLOYED';
    END IF;
END;
$$;

CREATE OR REPLACE FUNCTION ota.on_deployment_status()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_pkg       ota.ota_packages%ROWTYPE;
    v_prev      ota.ota_packages%ROWTYPE;
    v_old_model UUID;
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.status IS NOT DISTINCT FROM OLD.status THEN
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' AND NOT (
           (OLD.status = 'PENDING'     AND NEW.status IN ('DOWNLOADING','FAILED'))
        OR (OLD.status = 'DOWNLOADING' AND NEW.status IN ('VERIFY','FAILED'))
        OR (OLD.status = 'VERIFY'      AND NEW.status IN ('ACTIVE','FAILED'))
        OR (OLD.status = 'ACTIVE'      AND NEW.status = 'ROLLBACK')
        OR (OLD.status = 'FAILED'      AND NEW.status = 'ROLLBACK')) THEN
        RAISE EXCEPTION 'Chuyển trạng thái OTA không hợp lệ: % -> %', OLD.status, NEW.status;
    END IF;

    IF NEW.status = 'DOWNLOADING' AND NEW.started_at IS NULL THEN
        NEW.started_at := now();
    END IF;
    IF NEW.status IN ('ACTIVE','FAILED') AND NEW.finished_at IS NULL THEN
        NEW.finished_at := now();
    END IF;
    IF NEW.status = 'ACTIVE' THEN
        NEW.progress_pct := 100;
    END IF;

    SELECT * INTO v_pkg FROM ota.ota_packages WHERE package_id = NEW.package_id;

    IF NEW.status = 'ACTIVE' AND v_pkg.package_type = 'MODEL' AND NEW.node_id IS NULL THEN
        SELECT current_model_version_id INTO v_old_model FROM iot.gateways WHERE gateway_id = NEW.gateway_id;
        UPDATE iot.gateways SET current_model_version_id = v_pkg.model_version_id
        WHERE gateway_id = NEW.gateway_id;
        PERFORM ml.refresh_deployed_status(v_pkg.model_version_id);
        IF v_old_model IS DISTINCT FROM v_pkg.model_version_id THEN
            PERFORM ml.refresh_deployed_status(v_old_model);
        END IF;
    ELSIF NEW.status = 'ACTIVE' AND v_pkg.package_type = 'FIRMWARE' THEN
        IF NEW.node_id IS NULL THEN
            UPDATE iot.gateways SET firmware_version = v_pkg.version WHERE gateway_id = NEW.gateway_id;
        ELSE
            UPDATE iot.sensor_nodes SET firmware_version = v_pkg.version WHERE node_id = NEW.node_id;
        END IF;
    END IF;

    IF NEW.status = 'ROLLBACK' THEN
        IF NEW.previous_package_id IS NOT NULL THEN
            SELECT * INTO v_prev FROM ota.ota_packages WHERE package_id = NEW.previous_package_id;
        END IF;
        IF OLD.status = 'ACTIVE' THEN
            IF v_pkg.package_type IN ('MODEL','FIRMWARE') AND NEW.previous_package_id IS NULL THEN
                RAISE EXCEPTION 'Không có gói trước để rollback cho lượt triển khai này';
            END IF;
            IF v_pkg.package_type = 'MODEL' AND NEW.node_id IS NULL THEN
                UPDATE iot.gateways SET current_model_version_id = v_prev.model_version_id
                WHERE gateway_id = NEW.gateway_id;
                PERFORM ml.refresh_deployed_status(v_prev.model_version_id);
                PERFORM ml.refresh_deployed_status(v_pkg.model_version_id);
            ELSIF v_pkg.package_type = 'FIRMWARE' THEN
                IF NEW.node_id IS NULL THEN
                    UPDATE iot.gateways SET firmware_version = v_prev.version WHERE gateway_id = NEW.gateway_id;
                ELSE
                    UPDATE iot.sensor_nodes SET firmware_version = v_prev.version WHERE node_id = NEW.node_id;
                END IF;
            END IF;
        END IF;
        INSERT INTO ota.rollback_events (deployment_id, from_package_id, to_package_id, reason, trigger_type,
                                         triggered_by, success)
        VALUES (NEW.deployment_id, NEW.package_id, NEW.previous_package_id,
                COALESCE(NEW.error_message, 'Rollback'),
                CASE WHEN NULLIF(current_setting('app.user_id', true), '') IS NULL THEN 'AUTO' ELSE 'MANUAL' END,
                NULLIF(current_setting('app.user_id', true), '')::uuid,
                true);
    END IF;

    RETURN NEW;
END;
$$;
