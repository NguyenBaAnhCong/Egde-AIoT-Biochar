# API của TV1 – xác thực, quản trị, nhật ký, danh mục, dashboard

Địa chỉ gốc: `/api/v1`. Trừ khi ghi khác, gửi `Authorization: Bearer <accessToken>`.
Thành công: `{ "data": ..., "meta": { "page", "limit", "total" } }`. Lỗi: `{ "error": { "code", "message", "details?" } }`.
JSON dùng **snake_case** giống tên cột (riêng `/auth` dùng camelCase). Danh sách có phân trang: `?page=1&limit=20`.

## Xác thực (công khai trừ khi ghi khác)
| Phương thức | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| POST | `/auth/login` | công khai (giới hạn 10 lần/15 phút/IP) | `{username, password}` → `accessToken`, `refreshToken`, `user` |
| POST | `/auth/refresh` | công khai | `{refreshToken}` → `accessToken` mới |
| GET | `/auth/me` | đăng nhập | Thông tin, vai trò, quyền của người dùng hiện tại |
| POST | `/auth/change-password` | đăng nhập | `{currentPassword, newPassword}` (≥ 8 ký tự, có chữ và số) |

## Người dùng (`iam.users`)
| Phương thức | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| GET | `/users?q=&active=&role=` | `iam.read` | Danh sách, kèm vai trò và `last_login_at` |
| GET | `/users/:id` | `iam.read` | Chi tiết, kèm danh sách quyền hiệu lực |
| POST | `/users` | `iam.write` | `{username, email, full_name, password, role_codes[], organization_id?}` |
| PATCH | `/users/:id` | `iam.write` | `{full_name?, email?, organization_id?, role_codes?}` |
| DELETE | `/users/:id` | `iam.write` | Xóa cứng nếu không còn bản ghi tham chiếu; trả `409 USER_IN_USE` nếu lịch sử/audit hoặc dữ liệu nghiệp vụ đang tham chiếu |
| POST | `/users/:id/reset-password` | `iam.write` | `{new_password?}`. Bỏ trống thì sinh mật khẩu tạm, trả về một lần |

Quy tắc an toàn (trả `400 SELF_DELETE`, `400 SELF_LOCKOUT` hoặc `409 LAST_ADMIN`):
- Không tự xóa tài khoản hoặc tự đổi vai trò của mình.
- Không xóa hoặc gỡ vai trò ADMIN của quản trị viên cuối cùng đang hoạt động.
- Xóa là thao tác cứng, không thể hoàn tác; audit trigger ghi nhận sự kiện DELETE và che thông tin mật khẩu.
- Bản ghi người dùng được lịch sử truy cập hoặc dữ liệu nghiệp vụ tham chiếu không thể xóa cho đến khi các quan hệ đó được xử lý an toàn.
- Thay đổi vai trò có hiệu lực **ngay** (xóa bộ nhớ đệm quyền); token của tài khoản không tồn tại hoặc không còn hoạt động bị từ chối.

## Vai trò, quyền, tổ chức
| Phương thức | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| GET | `/roles` · `/roles/:id` | `iam.read` | Danh sách / chi tiết kèm quyền |
| PUT | `/roles/:id/permissions` | `iam.admin` | `{permission_codes[]}` thay toàn bộ quyền của vai trò |
| GET | `/permissions` | `iam.read` | Toàn bộ mã quyền |
| GET / POST / PATCH | `/organizations` | `iam.read` / `iam.write` | Danh sách, tạo, sửa tổ chức |

Quy tắc: vai trò `ADMIN` luôn giữ `iam.admin`, `iam.read`, `iam.write` (`400 PROTECTED_ROLE`); người thực hiện không được tự mất `iam.admin` (`400 SELF_LOCKOUT`, giao dịch bị hủy).

## API key (thiết bị)
| Phương thức | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| GET | `/api-keys` · `/api-keys/scopes` | `iam.read` | Danh sách (không bao giờ có key gốc hay hash) |
| POST | `/api-keys` | `iam.admin` | `{label, scopes[], expiresInDays?}` → key gốc hiển thị **một lần** |
| POST | `/api-keys/:id/revoke` | `iam.admin` | Thu hồi |
| GET | `/gateway/ping` | header `X-API-Key`, phạm vi `iot.ingest` | Kiểm tra key hoạt động |

## Nhật ký (`audit`)
| Phương thức | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| GET | `/audit/logs?schema=&table=&operation=&actor_id=&record=&from=&to=` | `audit.read` | Ai sửa gì (do trigger ghi) |
| GET | `/audit/logs/:id` | `audit.read` | Chi tiết, có `old_data` / `new_data` |
| GET | `/audit/access-logs?action=&user_id=&api_key_id=&status=&method=&from=&to=` | `audit.read` | Đăng nhập, thao tác ghi, request bị từ chối, tải xuống/xuất tệp |
| GET | `/audit/summary` | `audit.read` | Số liệu 24 giờ gần nhất |

Audit trigger áp dụng cho dữ liệu nghiệp vụ/cấu hình có tần suất thấp; không ghi từng sensor
reading, inference hoặc bản ghi dataset. `old_data` / `new_data` che đệ quy password, token,
secret và key hash; cập nhật credential chỉ hiện `credential_changed`. Actor được phân loại
`USER`, `SYSTEM` hoặc `GATEWAY` (actor ID của gateway là API key ID). Access log không ghi mọi GET thành công; lượt tải/xuất được
nhận diện từ response attachment, còn login được ghi tại AuthService để tránh ghi trùng.
Request lỗi lặp từ API key/địa chỉ IP được lấy mẫu theo chu kỳ để giới hạn log spam.

Kiểm tra migration và chính sách audit trên database đã cập nhật:
`Get-Content database/tests/23_tv1_audit_hardening_test.sql | docker compose exec -T db psql -U biochar -d edge_aiot_biochar`

## Danh mục chung (`ref`)
| Phương thức | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| GET | `/ref/parameters?category=` · `/ref/parameters/:code` | đăng nhập | Danh mục chỉ tiêu (PH, EC, N, P, K…) |
| POST / PATCH | `/ref/parameters` · `/ref/parameters/:code` | `iam.admin` | Thêm / sửa; kiểm tra `physical_min ≤ physical_max` kể cả khi chỉ sửa một đầu. Không có DELETE vì bảng khác tham chiếu |

## Màn hình 01 và 14
| Phương thức | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| GET | `/dashboard/summary` | `reporting.read` | 12 KPI nghiệm thu (`acceptance`), danh sách ô (`plots`), `open_alerts` |
| GET | `/system/status` | `iam.read` | Máy chủ, database, số liệu, danh sách migration |
