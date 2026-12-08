\set ON_ERROR_STOP 1
BEGIN;
CREATE TEMP TABLE r(name text, ok boolean);
DO $$
DECLARE v_m uuid; v_v11 uuid; v_v10 uuid; v_gw uuid; v_pkg11 uuid; v_pkgold uuid; v_dep uuid; v_dep2 uuid; v_user uuid; v_anom uuid; v_err text; v_fw uuid; v_node uuid;
BEGIN
  SELECT user_id INTO v_user FROM iam.users ORDER BY username LIMIT 1;
  SELECT gateway_id INTO v_gw FROM iot.gateways LIMIT 1;
  SELECT model_id INTO v_m FROM ml.models WHERE model_code='SOIL-HEALTH-CLS';
  SELECT model_version_id INTO v_v10 FROM ml.model_versions WHERE model_id=v_m AND version='1.0.0';
  SELECT model_version_id INTO v_anom FROM ml.model_versions mv JOIN ml.models m USING(model_id) WHERE m.model_code='SENSOR-ANOMALY';
  SELECT package_id INTO v_pkgold FROM ota.ota_packages WHERE package_code='PKG-SHC-1.0.0';
  SELECT package_id INTO v_fw FROM ota.ota_packages WHERE package_code='PKG-FW-NODE-1.0.0';
  SELECT node_id INTO v_node FROM iot.sensor_nodes ORDER BY node_code LIMIT 1;

  BEGIN PERFORM ml.approve_model_version(v_v10, v_user); INSERT INTO r VALUES ('approve DEPLOYED bị chặn', false);
  EXCEPTION WHEN raise_exception THEN INSERT INTO r VALUES ('approve DEPLOYED bị chặn', true); END;
  INSERT INTO ml.inference_results (model_version_id, gateway_id, inferred_at, task_type, prediction, latency_ms)
  SELECT v_anom, v_gw, now(), 'ANOMALY_DETECTION', '{"anomaly":false}', 400 WHERE NOT EXISTS (
      SELECT 1 FROM ml.inference_results WHERE model_version_id = v_anom AND latency_ms IS NOT NULL);
  PERFORM ml.approve_model_version(v_anom, v_user);
  INSERT INTO r SELECT 'approve TRAINED đạt', status='APPROVED' FROM ml.model_versions WHERE model_version_id=v_anom;

  INSERT INTO ml.model_versions (model_id, version, framework, quantization, artifact_uri, artifact_sha256)
  VALUES (v_m, '1.1.0', 'TFLITE', 'INT8', 's3://m/1.1.0.tflite', repeat('ab',32)) RETURNING model_version_id INTO v_v11;
  BEGIN
    INSERT INTO ota.ota_packages (package_code, package_type, model_version_id, version, artifact_uri, sha256, size_bytes, compatible_hardware, status)
    VALUES ('PKG-X', 'MODEL', v_v11, '1.1.0', 's3://p', repeat('ee',32), 10, '{"Raspberry Pi 5"}', 'RELEASED');
    INSERT INTO r VALUES ('đóng gói model chưa duyệt bị chặn', false);
  EXCEPTION WHEN raise_exception THEN INSERT INTO r VALUES ('đóng gói model chưa duyệt bị chặn', true); END;

  INSERT INTO ml.model_metrics (model_version_id, split, metric_name, metric_value) VALUES
   (v_v11,'TEST','ACCURACY',0.95),(v_v11,'TEST','PRECISION',0.94),(v_v11,'TEST','RECALL',0.9),(v_v11,'TEST','F1',0.92);
  BEGIN PERFORM ml.approve_model_version(v_v11, v_user); INSERT INTO r VALUES ('chưa đo độ trễ EDGE thì không duyệt', false);
  EXCEPTION WHEN raise_exception THEN INSERT INTO r VALUES ('chưa đo độ trễ EDGE thì không duyệt', true); END;
  INSERT INTO ml.inference_results (model_version_id, gateway_id, inferred_at, task_type, prediction, latency_ms)
  VALUES (v_v11, v_gw, now(), 'CLASSIFICATION', '{"class":"GOOD"}', 820);
  PERFORM ml.approve_model_version(v_v11, v_user);
  INSERT INTO ota.ota_packages (package_code, package_type, model_version_id, version, artifact_uri, sha256, size_bytes, compatible_hardware, status)
  VALUES ('PKG-SHC-1.1.0', 'MODEL', v_v11, '1.1.0', 's3://p', repeat('ee',32), 10, '{"Raspberry Pi 5"}', 'DRAFT') RETURNING package_id INTO v_pkg11;

  BEGIN INSERT INTO ota.ota_deployments (package_id, gateway_id) VALUES (v_pkg11, v_gw); INSERT INTO r VALUES ('triển khai gói DRAFT bị chặn', false);
  EXCEPTION WHEN raise_exception THEN INSERT INTO r VALUES ('triển khai gói DRAFT bị chặn', true); END;
  UPDATE ota.ota_packages SET status='RELEASED' WHERE package_id=v_pkg11;

  INSERT INTO ota.ota_deployments (package_id, gateway_id) VALUES (v_pkg11, v_gw) RETURNING deployment_id INTO v_dep;
  INSERT INTO r SELECT 'tự điền gói trước', previous_package_id = v_pkgold FROM ota.ota_deployments WHERE deployment_id=v_dep;
  BEGIN INSERT INTO ota.ota_deployments (package_id, gateway_id) VALUES (v_pkg11, v_gw); INSERT INTO r VALUES ('chặn 2 lượt song song', false);
  EXCEPTION WHEN unique_violation THEN INSERT INTO r VALUES ('chặn 2 lượt song song', true); END;

  UPDATE ota.ota_deployments SET status='DOWNLOADING' WHERE deployment_id=v_dep;
  UPDATE ota.ota_deployments SET status='VERIFY', integrity_ok=true WHERE deployment_id=v_dep;
  BEGIN UPDATE ota.ota_deployments SET status='ACTIVE' WHERE deployment_id=v_dep; INSERT INTO r VALUES ('ACTIVE cần compatibility_ok', false);
  EXCEPTION WHEN check_violation THEN INSERT INTO r VALUES ('ACTIVE cần compatibility_ok', true); END;
  UPDATE ota.ota_deployments SET status='ACTIVE', compatibility_ok=true WHERE deployment_id=v_dep;
  INSERT INTO r SELECT 'gateway chạy 1.1.0', current_model_version_id=v_v11 FROM iot.gateways WHERE gateway_id=v_gw;
  INSERT INTO r SELECT 'DEPLOYED duy nhất', (SELECT status FROM ml.model_versions WHERE model_version_id=v_v11)='DEPLOYED' AND (SELECT status FROM ml.model_versions WHERE model_version_id=v_v10)='APPROVED';

  PERFORM set_config('app.user_id', v_user::text, true);
  UPDATE ota.ota_deployments SET status='ROLLBACK', error_message='Độ chính xác thực địa giảm' WHERE deployment_id=v_dep;
  INSERT INTO r SELECT 'rollback trả model 1.0.0', current_model_version_id=v_v10 FROM iot.gateways WHERE gateway_id=v_gw;
  INSERT INTO r SELECT 'trạng thái sau rollback', (SELECT status FROM ml.model_versions WHERE model_version_id=v_v10)='DEPLOYED' AND (SELECT status FROM ml.model_versions WHERE model_version_id=v_v11)='APPROVED';
  INSERT INTO r SELECT 'rollback_events MANUAL', trigger_type='MANUAL' AND to_package_id=v_pkgold AND triggered_by=v_user FROM ota.rollback_events WHERE deployment_id=v_dep;
  PERFORM set_config('app.user_id', '', true);

  SELECT deployment_id INTO v_dep2 FROM ota.ota_deployments WHERE package_id=v_pkgold;
  BEGIN UPDATE ota.ota_deployments SET status='ROLLBACK' WHERE deployment_id=v_dep2; INSERT INTO r VALUES ('rollback không có gói trước bị chặn', false);
  EXCEPTION WHEN raise_exception THEN INSERT INTO r VALUES ('rollback không có gói trước bị chặn', true); END;
  INSERT INTO r SELECT 'model không bị xoá', current_model_version_id=v_v10 FROM iot.gateways WHERE gateway_id=v_gw;

  INSERT INTO ota.ota_packages (package_code, package_type, version, artifact_uri, sha256, size_bytes, compatible_hardware, status)
  VALUES ('PKG-FW-NODE-1.1.0','FIRMWARE','1.1.0','s3://f',repeat('ff',32),10,'{"ESP32-S3"}','RELEASED') RETURNING package_id INTO v_pkg11;
  INSERT INTO ota.ota_deployments (package_id, gateway_id, node_id) VALUES (v_pkg11, v_gw, v_node) RETURNING deployment_id INTO v_dep;
  UPDATE ota.ota_deployments SET status='DOWNLOADING' WHERE deployment_id=v_dep;
  UPDATE ota.ota_deployments SET status='VERIFY', integrity_ok=true, compatibility_ok=true WHERE deployment_id=v_dep;
  UPDATE ota.ota_deployments SET status='ACTIVE' WHERE deployment_id=v_dep;
  INSERT INTO r SELECT 'firmware node lên 1.1.0', firmware_version='1.1.0' FROM iot.sensor_nodes WHERE node_id=v_node;
  UPDATE ota.ota_deployments SET status='ROLLBACK' WHERE deployment_id=v_dep;
  INSERT INTO r SELECT 'rollback firmware về 1.0.0', firmware_version='1.0.0' FROM iot.sensor_nodes WHERE node_id=v_node;

  INSERT INTO ota.ota_deployments (package_id, gateway_id, node_id) VALUES (v_pkg11, v_gw, v_node) RETURNING deployment_id INTO v_dep;
  UPDATE ota.ota_deployments SET status='FAILED', error_message='Sai checksum' WHERE deployment_id=v_dep;
  UPDATE ota.ota_deployments SET status='ROLLBACK' WHERE deployment_id=v_dep;
  INSERT INTO r SELECT 'FAILED->ROLLBACK AUTO, firmware giữ nguyên', (SELECT trigger_type FROM ota.rollback_events WHERE deployment_id=v_dep)='AUTO' AND firmware_version='1.0.0' FROM iot.sensor_nodes WHERE node_id=v_node;
END $$;
-- Câu SQL JdbcTemplate gửi khi đưa rollback về trạng thái chờ (OtaDeploymentDaoImpl.setRollbackResult).
-- Tham số không khai kiểu như JDBC gửi giá trị NULL; trước đây "? IS NULL" làm PostgreSQL báo lỗi và API trả 500.
PREPARE tv6_rollback_result AS
  UPDATE ota.rollback_events SET success = $1, reason = COALESCE($2, reason)
  WHERE rollback_id = (SELECT rollback_id FROM ota.rollback_events WHERE deployment_id = $3
                       ORDER BY triggered_at DESC, rollback_id DESC LIMIT 1)
    AND (success IS NULL OR CAST($4 AS boolean) IS NULL);
SELECT deployment_id AS tv6_dep FROM ota.rollback_events ORDER BY triggered_at DESC, rollback_id DESC LIMIT 1 \gset
EXECUTE tv6_rollback_result(NULL, NULL, :'tv6_dep', NULL);
INSERT INTO r SELECT 'rollback về chờ xác nhận với tham số NULL', success IS NULL
  FROM ota.rollback_events ORDER BY triggered_at DESC, rollback_id DESC LIMIT 1;
DEALLOCATE tv6_rollback_result;
SELECT CASE WHEN ok THEN 'PASS' ELSE 'FAIL' END AS kq, name FROM r;
ROLLBACK;
