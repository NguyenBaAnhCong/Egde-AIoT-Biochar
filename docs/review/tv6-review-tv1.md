# Review chéo: TV6 review code TV1

Người review: TV6 (Alongle) · Phạm vi: `modules/auth`, `modules/users`, `config/SecurityConfig.java`,
`config/DevelopmentPasswordSeeder.java` trên nhánh `main` (commit `0479a4b`, 06/12/2026).

Kết luận: phần xác thực và phân quyền của TV1 làm chắc tay. JWT tách access/refresh và kiểm tra
loại token, mật khẩu băm BCrypt, API key chỉ lưu SHA-256, không cho xoá quản trị viên cuối cùng,
mật khẩu mặc định chỉ được gieo ngoài môi trường production. Có 1 lỗi nên sửa trước khi nộp và
3 điểm nên cải thiện.

## Nên sửa trước khi nộp

### 1. API key vẫn dùng được khi tài khoản chủ key đã bị khoá

- File: `modules/auth/ApiKeyService.java`, hàm `authenticate`; câu SQL `findCredential` trong DAO API key.
- Hiện chỉ kiểm tra key đã thu hồi hay hết hạn, không kiểm tra `iam.users.is_active` của
  `owner_user_id`.
- Hậu quả: khoá tài khoản một người (ví dụ nghỉ việc, lộ mật khẩu) thì đăng nhập bị chặn, nhưng
  các gateway hoặc script dùng API key người đó tạo vẫn ghi dữ liệu và gọi API OTA bình thường.
- Đề xuất: thêm `JOIN iam.users u ON u.user_id = k.owner_user_id` và điều kiện `u.is_active` vào
  `findCredential`, hoặc kiểm tra trong `authenticate`; thêm unit test "khoá chủ key thì key bị từ chối".

## Nên cải thiện

### 2. Token cũ vẫn hợp lệ sau khi đổi hoặc đặt lại mật khẩu

- File: `modules/auth/JwtService.java`, `AuthService.changePassword`, `UserAdminService.resetPassword`.
- Access token sống 30 phút, refresh token 7 ngày (`application.properties`). Đổi mật khẩu
  không làm token cũ mất hiệu lực, nên người đang giữ token bị lộ vẫn dùng được tới 7 ngày.
- Đề xuất: lưu `password_changed_at` (hoặc `token_version`) cho user, ghi vào claim khi tạo token,
  và từ chối token phát hành trước thời điểm đó trong `verifyToken`.

### 3. Giới hạn đăng nhập sai

- File: `modules/auth/LoginRateLimiter.java`.
- Đếm cả lần đăng nhập thành công; map `buckets` không bao giờ xoá IP cũ nên tăng mãi theo số IP;
  chỉ giới hạn theo IP nên thử mật khẩu từ nhiều IP vẫn không bị chặn.
- Nếu sau này đặt backend sau reverse proxy, `getRemoteAddr()` là IP của proxy, mọi người dùng
  chung một bucket và 10 lần sai của ai đó khoá đăng nhập của cả hệ thống trong 15 phút.
- Đề xuất: chỉ tính lần sai (reset khi đăng nhập đúng), thêm khoá theo username, dọn bucket hết hạn.

### 4. Nhật ký đăng nhập sai lưu nguyên chuỗi username

- File: `modules/auth/AuthService.java`, `writeAccessLog(... "username=" + username ...)`.
- Người dùng gõ nhầm mật khẩu vào ô tên đăng nhập thì mật khẩu nằm trong `audit.access_logs`.
  `LoginRequest.username` cũng chưa giới hạn độ dài.
- Đề xuất: thêm `@Size(max = 255)` cho username và chỉ ghi username khi tài khoản tồn tại.

## Điểm tốt

- `JwtService` từ chối secret dưới 32 byte và kiểm tra `typ` để refresh token không dùng thay access token.
- `AuthService.login` dùng hash giả khi user không tồn tại nên thời gian phản hồi không lộ username có tồn tại hay không.
- `UserAdminService` chặn xoá hoặc hạ quyền quản trị viên cuối cùng (`LAST_ADMIN`).
- `DevelopmentPasswordSeeder` tắt mặc định và không chạy ở môi trường production.
