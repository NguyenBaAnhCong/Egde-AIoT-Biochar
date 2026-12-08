-- Báo cáo 5 KPI nghiệm thu của TV6 (Embedded ML & OTA). Chỉ đọc, không thay đổi dữ liệu.
-- Chạy: Get-Content database/tests/tv6_kpi_report.sql | docker compose exec -T db psql -U biochar -d edge_aiot_biochar
--
-- reporting.v_acceptance_summary chỉ lấy MỘT model tốt nhất; file này tách theo từng model version
-- và từng loại gói OTA, kèm số mẫu, để biết KPI đạt có đủ dữ liệu làm căn cứ hay không.

\echo '== 1. KPI mô hình theo từng phiên bản (ngưỡng: Acc >= 90, Prec >= 90, Recall >= 80, F1 >= 85, p95 <= 2000 ms) =='
SELECT model_code,
       version,
       status,
       round(accuracy * 100, 1)  AS accuracy_pct,
       round(precision * 100, 1) AS precision_pct,
       round(recall * 100, 1)    AS recall_pct,
       round(f1 * 100, 1)        AS f1_pct,
       n_inferences              AS so_lan_suy_luan_edge,
       round(latency_ms_p95, 2)  AS latency_p95_ms,
       CASE WHEN passed THEN 'ĐẠT' ELSE 'CHƯA ĐẠT' END AS ket_qua
FROM ml.v_model_acceptance
ORDER BY model_code, version;

\echo '== 2. Thời gian suy luận đo tại gateway, theo model version (yêu cầu p95 <= 2000 ms) =='
SELECT m.model_code,
       v.version,
       count(*)                                                                    AS so_mau,
       round(avg(i.latency_ms), 2)                                                 AS tb_ms,
       round(percentile_cont(0.95) WITHIN GROUP (ORDER BY i.latency_ms)::numeric, 2) AS p95_ms,
       round(max(i.latency_ms), 2)                                                 AS max_ms,
       sum(CASE WHEN i.is_anomaly THEN 1 ELSE 0 END)                               AS so_bat_thuong
FROM ml.inference_results i
JOIN ml.model_versions v ON v.model_version_id = i.model_version_id
JOIN ml.models m ON m.model_id = v.model_id
WHERE i.latency_ms IS NOT NULL
GROUP BY m.model_code, v.version
ORDER BY m.model_code, v.version;

\echo '== 3. OTA theo loại gói (yêu cầu thành công >= 95 %, mỗi lần <= 10 phút) =='
SELECT package_type,
       finished         AS so_dot_ket_thuc,
       succeeded        AS so_dot_thanh_cong,
       success_rate_pct AS ty_le_thanh_cong_pct,
       avg_duration_min AS tb_phut,
       max_duration_min AS lau_nhat_phut,
       over_10_min      AS so_dot_qua_10_phut
FROM ota.v_ota_kpi
ORDER BY package_type;

\echo '== 4. Tổng hợp 5 KPI của TV6 =='
WITH best AS (
    SELECT *
    FROM ml.v_model_acceptance
    WHERE task_type IN ('CLASSIFICATION', 'ANOMALY_DETECTION')
    ORDER BY status IN ('APPROVED', 'DEPLOYED') DESC, f1 DESC NULLS LAST
    LIMIT 1
), ota AS (
    SELECT sum(finished) AS finished,
           sum(succeeded) * 100.0 / NULLIF(sum(finished), 0) AS success_pct,
           max(max_duration_min) AS max_min
    FROM ota.v_ota_kpi
), kpi(thu_tu, kpi, yeu_cau, gia_tri, dat, can_cu) AS (
    SELECT 1, 'Accuracy / Precision', '>= 90 % / >= 90 %',
           round(accuracy * 100, 1) || ' % / ' || round(precision * 100, 1) || ' %',
           accuracy >= 0.90 AND precision >= 0.90, best.model_code || ' ' || best.version FROM best
    UNION ALL
    SELECT 2, 'Recall / F1', '>= 80 % / >= 85 %',
           round(recall * 100, 1) || ' % / ' || round(f1 * 100, 1) || ' %',
           recall >= 0.80 AND f1 >= 0.85, best.model_code || ' ' || best.version FROM best
    UNION ALL
    SELECT 3, 'Thời gian suy luận p95', '<= 2000 ms',
           coalesce(round(latency_ms_p95, 2) || ' ms', 'chưa đo'),
           latency_ms_p95 <= 2000, n_inferences || ' lần suy luận tại gateway' FROM best
    UNION ALL
    SELECT 4, 'OTA thành công', '>= 95 %',
           coalesce(round(success_pct, 1) || ' %', 'chưa có đợt nào kết thúc'),
           success_pct >= 95, finished || ' đợt đã kết thúc' FROM ota
    UNION ALL
    SELECT 5, 'Thời gian cập nhật OTA (lâu nhất)', '<= 10 phút',
           coalesce(round(max_min, 2) || ' phút', 'chưa đo'),
           max_min <= 10, finished || ' đợt đã kết thúc' FROM ota
)
SELECT kpi, yeu_cau, gia_tri,
       CASE WHEN dat THEN 'ĐẠT' WHEN dat IS NULL THEN 'CHƯA CÓ DỮ LIỆU' ELSE 'CHƯA ĐẠT' END AS ket_qua,
       can_cu
FROM kpi
ORDER BY thu_tu;

\echo 'Lưu ý: dưới 20 đợt OTA thì tỷ lệ thành công chưa đủ tin cậy; nên chạy thêm bằng gateway-simulator.'
