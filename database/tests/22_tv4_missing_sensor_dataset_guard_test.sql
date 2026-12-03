\set ON_ERROR_STOP 1
BEGIN;
DO $$
DECLARE
    v_gateway UUID;
    v_plot UUID;
    v_node UUID;
    v_sensor UUID;
    v_from TIMESTAMPTZ := date_trunc('minute', now() - INTERVAL '30 minutes');
    v_to TIMESTAMPTZ := date_trunc('minute', now() - INTERVAL '10 minutes');
    v_check UUID;
    v_missing_count INTEGER;
    v_dataset UUID;
    v_version UUID;
    v_blocked BOOLEAN := false;
    v_checksum TEXT;
BEGIN
    SELECT gateway_id INTO v_gateway FROM iot.gateways ORDER BY gateway_code LIMIT 1;
    SELECT plot_id INTO v_plot FROM farm.plots ORDER BY plot_code LIMIT 1;
    IF v_gateway IS NULL OR v_plot IS NULL THEN
        RAISE EXCEPTION 'Seed data must include a gateway and plot';
    END IF;

    INSERT INTO iot.sensor_nodes (gateway_id, plot_id, node_code, sampling_interval_s, installed_at)
    VALUES (v_gateway, v_plot, 'TV4-MISS-' || substr(gen_random_uuid()::TEXT, 1, 8), 60, v_from)
    RETURNING node_id INTO v_node;
    INSERT INTO iot.sensors (node_id, sensor_code, measured_parameters, installed_at)
    VALUES (v_node, 'TV4-MISS-' || substr(gen_random_uuid()::TEXT, 1, 8), ARRAY['PH'], v_from)
    RETURNING sensor_id INTO v_sensor;

    INSERT INTO data_quality.quality_checks (scope_from, scope_to)
    VALUES (v_from, v_to)
    RETURNING check_id INTO v_check;
    v_missing_count := data_quality.run_missing_sensor_checks(v_check);
    IF v_missing_count < 1 OR NOT EXISTS (
        SELECT 1
        FROM data_quality.data_issues
        WHERE check_id = v_check AND sensor_id = v_sensor AND issue_type = 'MISSING'
    ) THEN
        RAISE EXCEPTION 'Expected missing sensor slots to create MISSING issues';
    END IF;

    INSERT INTO dataset.datasets (dataset_code, name, purpose, min_valid_observations)
    VALUES ('TV4_GUARD_' || substr(gen_random_uuid()::TEXT, 1, 8), 'TV4 guard test', 'TRAINING', 1)
    RETURNING dataset_id INTO v_dataset;
    INSERT INTO dataset.dataset_versions (
        dataset_id, version_no, status, time_from, time_to, valid_count)
    VALUES (v_dataset, 1, 'BUILT', v_from, v_to, 2)
    RETURNING dataset_version_id INTO v_version;
    INSERT INTO dataset.dataset_records (
        dataset_version_id, observed_at, plot_id, split, group_key, valid_flag)
    VALUES
        (v_version, v_from, v_plot, 'TRAIN', 'leaking-group', true),
        (v_version, v_from + INTERVAL '1 second', v_plot, 'TEST', 'leaking-group', true);

    BEGIN
        PERFORM dataset.freeze_version(v_version);
    EXCEPTION WHEN raise_exception THEN
        v_blocked := true;
    END;
    IF NOT v_blocked THEN
        RAISE EXCEPTION 'Dataset freeze should reject group leakage';
    END IF;

    UPDATE dataset.dataset_records
    SET group_key = 'test-group'
    WHERE dataset_version_id = v_version AND split = 'TEST';
    v_checksum := dataset.freeze_version(v_version);
    IF v_checksum IS NULL OR NOT EXISTS (
        SELECT 1 FROM dataset.dataset_versions
        WHERE dataset_version_id = v_version AND status = 'FROZEN'
    ) THEN
        RAISE EXCEPTION 'A built dataset without leakage should freeze';
    END IF;
END $$;
SELECT 'PASS: missing sensor detection and dataset freeze guards';
ROLLBACK;
