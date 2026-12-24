# TV6 — Embedded ML và OTA

TV6 được tích hợp vào ứng dụng Java/Spring Boot và vanilla JavaScript hiện tại.
Hai màn hình là **Mô hình & suy luận** (màn hình 10) và **Triển khai OTA** (màn hình 11).
Các notebook và model TFLite cũ được giữ tại `ml/`; không có mã backend Express/React
được đưa vào ứng dụng.

## Cấu trúc mã theo mẫu Thiet_Ke_Quan_Ly_UAV

Backend (`backend/src/main/java/vn/aiot/biochar/`), luồng gọi `rest → service → dao`:

| Tầng | File TV6 |
|---|---|
| `rest/` + `rest/impl/` | `IModelRest`, `IInferenceRest`, `IOtaPackageRest`, `IOtaDeploymentRest`, `IOtaAgentRest` và các `*RestImpl` (giữ nguyên đường dẫn `/api/v1/ml`, `/api/v1/ota` và quyền `@PreAuthorize`) |
| `service/` + `service/impl/` | `IModelService`, `IInferenceService`, `IOtaPackageService`, `IOtaDeploymentService`, `IOtaAgentService` và các `*ServiceImpl` (kiểm tra nghiệp vụ, transaction) |
| `dao/` + `dao/impl/` | `IGenericDao` → `IPaginationSortingDao` → `IModelDao`, `IModelVersionDao`, `IInferenceResultDao`, `IOtaPackageDao`, `IOtaDeploymentDao`; thêm `IModelMetricDao`, `IEdgeDeviceDao`. `AbstractJdbcDao` cài sẵn `getById`, `getAll` (phân trang, sắp xếp theo cột cho phép), `count`, `search` |
| `entity/` | `Model`, `ModelVersion`, `ModelMetric`, `ModelAcceptance`, `InferenceResult`, `OtaPackage`, `OtaDeployment`, `DeploymentEvent`, `OtaKpi`, `OtaAgentTask`, `EdgeDevice` |
| `dto/request/`, `dto/response/` | Request có `@Valid`; response là record với `@JsonProperty` snake_case, giữ nguyên tên trường JSON cũ |
| `mapper/` | `Tv6Mapper`: request → entity (chuẩn hoá chuỗi) và entity → response |
| `wrapper/` | `DeploymentProgress`, `InferenceFilter` |
| `common/constant`, `common/util` | `Tv6Constants`, `Tv6Actor`, `Tv6Text`, `FirmwareCompatibility` |

Frontend (`static/assets/js/`): `tv6.js` là điểm vào cho `app.js`; bên trong là
`tv6/pages/{ml,ota}.page.js → tv6/api/{ml,ota}-api.js → api()` của `app.js`, cùng
`tv6/core/` (trạng thái, định dạng) và `tv6/components/ui.js` (bảng, nhãn, thống kê).

## ML registry và inference

API dùng schema hiện có trong `database/init/11_ml.sql`:

| Phương thức | Endpoint | Quyền | Chức năng |
|---|---|---|---|
| GET | `/api/v1/ml/models` | `ml.read` | Danh sách model |
| POST | `/api/v1/ml/models` | `ml.write` | Đăng ký model |
| GET | `/api/v1/ml/models/{modelId}` | `ml.read` | Model, version và metrics nghiệm thu |
| POST | `/api/v1/ml/models/{modelId}/versions` | `ml.write` | Đăng ký version/artifact |
| POST | `/api/v1/ml/versions/{versionId}/metrics` | `ml.write` | Upsert metrics theo split/environment |
| GET | `/api/v1/ml/versions/{versionId}/acceptance` | `ml.read` | Đối chiếu ngưỡng nghiệm thu |
| POST | `/api/v1/ml/versions/{versionId}/approve` | `ml.approve` | Gọi `ml.approve_model_version()` |
| GET | `/api/v1/ml/inference-results` | `ml.read` | Xem lịch sử, lọc model/gateway/anomaly |
| POST | `/api/v1/ml/inference-results` | `ml.write` hoặc API-key scope `ml.inference` | Ghi batch tối đa 500 kết quả |

Accuracy, precision, recall, F1 và AUC nhận giá trị từ `0` đến `1`. Với model
classification/anomaly, database chỉ cho duyệt khi TEST/OFFLINE đạt Accuracy ≥ 0,90,
Precision ≥ 0,90, Recall ≥ 0,80, F1 ≥ 0,85 và có inference EDGE đủ để đo p95 ≤ 2.000 ms.
Migration `20_tv6_acceptance_latency.sql` áp dụng điều kiện latency này; nếu chưa có đo
latency EDGE, model không đạt nghiệm thu và không thể duyệt.
Metrics edge được lưu với `environment=EDGE`; inference yêu cầu version `APPROVED` hoặc
`DEPLOYED`, task type đúng với model và gateway code tồn tại. Batch sai bị từ chối nguyên lô.

Ví dụ gửi inference từ gateway:

```json
{
  "results": [{
    "model_version_id": "UUID",
    "gateway_code": "GW01",
    "inferred_at": "2026-11-13T08:00:05+07:00",
    "task_type": "CLASSIFICATION",
    "input_features": {"ph": 5.8, "moisture": 29},
    "prediction": {"class": "GOOD"},
    "predicted_label": "GOOD",
    "confidence": 0.93,
    "latency_ms": 12.4
  }]
}
```

## OTA và gateway agent

API dùng schema có sẵn tại `database/init/12_ota.sql`:

| Phương thức | Endpoint | Quyền | Chức năng |
|---|---|---|---|
| GET/POST | `/api/v1/ota/packages` | `ota.read` / `ota.write` | Danh sách và tạo gói DRAFT |
| POST | `/api/v1/ota/packages/{id}/release` | `ota.write` | Phát hành gói |
| POST | `/api/v1/ota/packages/{id}/revoke` | `ota.write` | Thu hồi gói chưa triển khai |
| GET | `/api/v1/ota/kpis` | `ota.read` | Tỷ lệ thành công và thời lượng triển khai |
| GET | `/api/v1/ota/deployments` | `ota.read` | Tiến độ triển khai |
| POST | `/api/v1/ota/deployments` | `ota.deploy` | Tạo đợt PENDING sau khi kiểm hardware/firmware |
| POST | `/api/v1/ota/deployments/{id}/rollback` | `ota.deploy` | Yêu cầu rollback về gói trước |
| GET | `/api/v1/ota/agent/next?gatewayCode=GW01` | API-key scope `ota.update` | Lấy công việc gateway |
| PATCH | `/api/v1/ota/agent/deployments/{id}` | API-key scope `ota.update` | Agent báo DOWNLOADING/VERIFY/ACTIVE/FAILED |
| POST | `/api/v1/ota/agent/deployments/{id}/rollback-result` | API-key scope `ota.update` | Xác nhận rollback đã chạy tại gateway |

Backend kiểm SHA-256 có đúng 64 ký tự hex, kích thước gói, loại package, hardware tương
thích, firmware tối thiểu và trạng thái model đã duyệt. Trigger database ghi timeline và
cập nhật version đang chạy. Agent chỉ được báo ACTIVE sau khi tải artifact, kiểm đúng
kích thước và SHA-256. Rollback cập nhật desired version trên backend và giữ trạng thái
chờ cho tới khi agent xác nhận đã khôi phục.

### Quy tắc bổ sung (migration `21_tv6_ml_ota_rules.sql`)

- Chỉ duyệt được model version đang `TRAINED` hoặc `VALIDATING`; bản đang `DEPLOYED` không
  bị hạ về `APPROVED` khi bấm duyệt lại.
- Gói `MODEL` phải trỏ tới version `APPROVED`/`DEPLOYED`; chỉ triển khai gói `RELEASED`;
  gói `REVOKED` không phát hành lại.
- Mỗi gateway/node chỉ có một đợt OTA đang chạy (`PENDING`, `DOWNLOADING`, `VERIFY`);
  backend trả 409 nếu tạo đợt thứ hai.
- `ACTIVE` bắt buộc `integrity_ok` và `compatibility_ok`.
- Mỗi gateway chỉ một model `DEPLOYED`: kích hoạt bản mới đưa bản cũ về `APPROVED`;
  rollback đưa gateway và trạng thái version về đúng bản trước.
- Khi agent gửi `sha256` (SHA-256 tự tính trên file đã tải) trong PATCH
  `/api/v1/ota/agent/deployments/{id}`, backend tự so với SHA-256 của gói và quyết định
  `integrity_ok`; báo `integrity_ok=true` nhưng hash sai sẽ bị từ chối. Gateway simulator đã
  gửi trường này ở bước VERIFY.
- Lỗi nghiệp vụ do trigger/hàm database `RAISE EXCEPTION` trả về HTTP 409 kèm thông điệp thay
  vì 500.
- Đưa rollback về trạng thái chờ gateway xác nhận không còn trả HTTP 500: câu SQL ghi kết quả
  rollback ép kiểu tham số NULL (`CAST(? AS boolean)`), vì PostgreSQL không suy ra được kiểu của
  `? IS NULL`.

Kiểm tra quy tắc database (19 tình huống, chạy trong transaction rồi ROLLBACK, không đổi dữ liệu):

```powershell
Get-Content database/tests/21_tv6_ml_ota_rules_test.sql | docker compose exec -T db psql -U biochar -d edge_aiot_biochar
```

Báo cáo 5 KPI nghiệm thu của TV6 (theo từng model version và từng loại gói OTA, kèm số mẫu; chỉ đọc):

```powershell
Get-Content database/tests/tv6_kpi_report.sql | docker compose exec -T db psql -U biochar -d edge_aiot_biochar
```

Gateway simulator mặc định không chạy OTA. Để bật, API key phải có đồng thời scope
`iot.ingest` và `ota.update`; đặt trong `.env`:

```dotenv
GATEWAY_API_KEY=<one-time-api-key>
GATEWAY_CODE=GW01
OTA_AGENT_ENABLED=true
OTA_ARTIFACT_BASE_URL=https://artifact-host.example/
```

Với `artifact_uri=s3://bucket/key`, agent ánh xạ thành
`OTA_ARTIFACT_BASE_URL/bucket/key`; HTTP(S) URI được tải trực tiếp. Artifact S3 và checksum
trong database demo hiện là dữ liệu placeholder, không phải file có thể tải/xác minh. Chỉ
bật agent khi đã thay bằng artifact thật, đúng `size_bytes`/SHA-256 và có URL truy cập.
Compose lưu file đã tải cùng active marker trong volume `ota_artifacts`; đây là mô phỏng
kích hoạt, không phải firmware flasher cho phần cứng thật.

## Notebook và model được tái sử dụng

`ml/` được sao chép từ dự án tham khảo để giữ dữ liệu, hai notebook huấn luyện/chuyển đổi,
metrics, model TFLite và `edge/edge_runtime.py`. Notebook dùng dữ liệu demo giả lập; kiểm
tra phần kết luận trước khi dùng làm kết quả thực nghiệm. Chạy model trên gateway vẫn dùng
Python/TFLite theo yêu cầu ML; backend nghiệp vụ vẫn là Java và UI vẫn là JavaScript thuần.

Không chạy trực tiếp `ml/output/register_models.sql` hoặc
`ml/output/register_tflite.sql` trên database hiện tại vì các script được tạo cho trạng
thái/version cũ; dùng API registry ở trên để tránh đăng ký lặp và sai contract.
