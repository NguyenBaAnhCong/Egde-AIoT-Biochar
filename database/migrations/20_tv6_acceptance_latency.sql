-- Require measured Edge p95 latency before approving classification/anomaly models.
CREATE OR REPLACE VIEW ml.v_model_acceptance AS
WITH m AS (
    SELECT model_version_id,
           max(metric_value) FILTER (WHERE metric_name = 'ACCURACY')  AS accuracy,
           max(metric_value) FILTER (WHERE metric_name = 'PRECISION') AS precision_,
           max(metric_value) FILTER (WHERE metric_name = 'RECALL')    AS recall,
           max(metric_value) FILTER (WHERE metric_name = 'F1')        AS f1
    FROM ml.model_metrics
    WHERE split = 'TEST' AND environment = 'OFFLINE'
    GROUP BY model_version_id
),
lat AS (
    SELECT model_version_id,
           count(*) AS n_inferences,
           avg(latency_ms) AS latency_ms_avg,
           percentile_cont(0.95) WITHIN GROUP (ORDER BY latency_ms) AS latency_ms_p95
    FROM ml.inference_results
    WHERE latency_ms IS NOT NULL
    GROUP BY model_version_id
)
SELECT mo.model_code, mo.task_type, mv.version, mv.status, mv.model_version_id,
       m.accuracy, m.precision_ AS precision, m.recall, m.f1,
       lat.n_inferences, round(lat.latency_ms_avg, 2) AS latency_ms_avg,
       round(lat.latency_ms_p95::numeric, 2) AS latency_ms_p95,
       (m.accuracy >= 0.90) AS accuracy_ok,
       (m.precision_ >= 0.90) AS precision_ok,
       (m.recall >= 0.80) AS recall_ok,
       (m.f1 >= 0.85) AS f1_ok,
       COALESCE(lat.latency_ms_p95 <= 2000, false) AS latency_ok,
       COALESCE(
           m.accuracy >= 0.90
           AND m.precision_ >= 0.90
           AND m.recall >= 0.80
           AND m.f1 >= 0.85
           AND lat.latency_ms_p95 IS NOT NULL
           AND lat.latency_ms_p95 <= 2000,
           false
       ) AS passed
FROM ml.model_versions mv
JOIN ml.models mo USING (model_id)
LEFT JOIN m USING (model_version_id)
LEFT JOIN lat USING (model_version_id);

CREATE OR REPLACE FUNCTION ml.approve_model_version(p_model_version_id UUID, p_user UUID)
RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE
    v_task VARCHAR;
    v_passed BOOLEAN;
BEGIN
    SELECT task_type, passed INTO v_task, v_passed
    FROM ml.v_model_acceptance
    WHERE model_version_id = p_model_version_id;

    IF v_task IS NULL THEN
        RAISE EXCEPTION 'Model version % không tồn tại', p_model_version_id;
    END IF;
    IF v_task IN ('CLASSIFICATION', 'ANOMALY_DETECTION') AND NOT v_passed THEN
        RAISE EXCEPTION 'Model version % chưa đạt tiêu chí nghiệm thu (ACC≥0.90, P≥0.90, R≥0.80, F1≥0.85, EDGE p95≤2000ms)',
            p_model_version_id;
    END IF;

    UPDATE ml.model_versions
    SET status = 'APPROVED', approved_by = p_user, approved_at = now()
    WHERE model_version_id = p_model_version_id;
END;
$$;
