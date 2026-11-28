CREATE OR REPLACE FUNCTION audit.log_reading_correction()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.quality_status = 'CORRECTED' AND OLD.quality_status IS DISTINCT FROM 'CORRECTED' THEN
        INSERT INTO data_quality.data_audit (source_table, record_id, action, reason, old_value, new_value,
                                             actor_id, actor_type)
        VALUES ('iot.sensor_readings', NEW.reading_id::text, 'CLEAN',
                COALESCE(NULLIF(current_setting('app.change_reason', true), ''), 'Manual correction'),
                jsonb_build_object('ph', OLD.ph, 'ec', OLD.ec, 'soil_moisture', OLD.soil_moisture,
                                   'soil_temperature', OLD.soil_temperature, 'n', OLD.n, 'p', OLD.p, 'k', OLD.k,
                                   'quality_status', OLD.quality_status),
                jsonb_build_object('ph', NEW.ph, 'ec', NEW.ec, 'soil_moisture', NEW.soil_moisture,
                                   'soil_temperature', NEW.soil_temperature, 'n', NEW.n, 'p', NEW.p, 'k', NEW.k,
                                   'quality_status', NEW.quality_status),
                NULLIF(current_setting('app.user_id', true), '')::uuid,
                CASE WHEN NULLIF(current_setting('app.user_id', true), '') IS NULL THEN 'SYSTEM' ELSE 'USER' END);
    END IF;
    RETURN NULL;
END;
$$;
