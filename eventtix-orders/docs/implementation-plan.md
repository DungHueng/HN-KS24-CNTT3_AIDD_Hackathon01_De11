# Kế hoạch triển khai (Implementation Plan) – EventTix Orders

Kế hoạch chia nhỏ công việc cho **Task 1** (Sửa lỗi phân trang, lọc loại vé, huỷ đơn vé) cùng các hạng mục nền tảng bắt buộc (ngày hệ thống tập trung, xử lý lỗi `400/404/409`, an toàn đồng thời sức chứa), kèm thứ tự thực hiện chi tiết.

---

## Thứ tự thực hiện tổng thể

1. **Task 1.1**: Chuẩn hoá ngày hệ thống tập trung & xử lý lỗi toàn cục (`GlobalExceptionHandler`) + khoá đồng thời sức chứa.
2. **Task 1.2**: Sửa lỗi phân trang và bổ sung lọc `ticketType` ở Backend (`GET /api/orders`).
3. **Task 1.3**: Triển khai API huỷ đơn vé ở Backend (`POST /api/orders/{id}/cancel`).
4. **Task 1.4**: Cập nhật Frontend (`ordersApi.js`, `App.jsx`, `styles.css`) cho lọc loại vé, phân trang và huỷ đơn.
5. **Task 1.5**: Viết kiểm thử tự động Backend (Unit / MockMvc / Concurrency) và kiểm thử tích hợp thực tế (Backend + MySQL `init.sql` + Frontend).

---

## Chi tiết từng task nhỏ

### Task 1.1 – Chuẩn hoá ngày hệ thống, xử lý lỗi và an toàn đồng thời sức chứa

- **Mục tiêu**:
  - Tập trung việc đọc `EVENTTIX_TODAY` (`eventtix.today`) qua một component chuyên trách để dễ kiểm thử và không viết cứng ngày trong code nghiệp vụ.
  - Đảm bảo `GlobalExceptionHandler` xử lý đầy đủ lỗi tham số/kiểu dữ liệu (không rơi vào `500` cho input sai).
  - Bổ sung `@Transactional` và khoá bi quan (`PESSIMISTIC_WRITE`) trên `Event` khi tạo đơn (`createOrder`) để tránh race condition vượt sức chứa khi hai nhân viên thao tác cùng lúc.
  - Bổ sung kiểm tra độ dài `customerName <= 100` để không gây lỗi SQL `500`.
- **Tệp dự kiến thay đổi**:
  - Tạo mới: `backend/src/main/java/com/eventtix/config/SystemDateProvider.java`
  - Sửa: `backend/src/main/java/com/eventtix/exception/GlobalExceptionHandler.java`
  - Sửa: `backend/src/main/java/com/eventtix/repository/EventRepository.java`
  - Sửa: `backend/src/main/java/com/eventtix/service/TicketOrderService.java`
- **Cách kiểm thử**:
  - Gọi `GET /api/health` xác nhận `today` khớp `EVENTTIX_TODAY` trong `.env`.
  - Gọi `POST /api/orders` với JSON sai, `customerName` quá 100 ký tự, hoặc concurrent 2 luồng đặt hết chỗ còn lại; kiểm tra trả đúng mã `400`/`409` và tổng giữ chỗ trong MySQL không vượt `standard_capacity`/`vip_capacity`.
- **Điều kiện hoàn thành**:
  - Build Gradle thành công, không còn logic parse ngày trực tiếp rải rác, `createOrder` có `@Transactional` + pessimistic lock trên `Event`, không trả `500` với input không hợp lệ.

---

### Task 1.2 – Sửa lỗi phân trang và thêm lọc theo `ticketType` (Backend)

- **Mục tiêu**:
  - Sửa công thức tính `totalPages = ceil(totalItems / size)` (trả `0` khi `totalItems == 0`).
  - Sửa logic khi `page > totalPages`: trả danh sách rỗng `orders: []`, giữ nguyên `page` yêu cầu, HTTP `200`.
  - Kiểm tra nghiêm ngặt `page` (số nguyên `>= 1`) và `size` (số nguyên `1..50`), sai trả `400`.
  - Bổ sung tham số `ticketType` (`STANDARD` hoặc `VIP`, giá trị khác trả `400`), kết hợp đồng thời với `status`, `page`, `size`; tính `totalItems` và `totalPages` sau khi lọc; bảo đảm thứ tự `id ASC` không trùng lặp hay bỏ sót.
- **Tệp dự kiến thay đổi**:
  - Sửa: `backend/src/main/java/com/eventtix/controller/TicketOrderController.java`
  - Sửa: `backend/src/main/java/com/eventtix/service/TicketOrderService.java`
  - (Tuỳ chọn tối ưu) Sửa: `backend/src/main/java/com/eventtix/repository/TicketOrderRepository.java`
- **Cách kiểm thử**:
  - Kiểm thử API `GET /api/orders` với dữ liệu mẫu 22 đơn: `size=5` (`totalPages=5`, `page=5` trả 2 đơn ID 21, 22), `page=6` trả `[]` HTTP `200`.
  - Kiểm thử đầu vào sai: `page=0`, `page=-1`, `page=abc`, `page=1.5`, `size=0`, `size=51`, `ticketType=GOLD`, `status=UNKNOWN` → đều trả `400` với `{ "error": "..." }`.
  - Kiểm thử kết hợp `status=PENDING&ticketType=VIP&page=1&size=5`.
- **Điều kiện hoàn thành**:
  - Tất cả ca phân trang và lọc trả đúng số trang, đúng bản ghi, đúng mã HTTP `200`/`400`, không làm hỏng lọc `status` cũ.

---

### Task 1.3 – Triển khai API huỷ đơn vé (`POST /api/orders/{id}/cancel`)

- **Mục tiêu**:
  - Cho phép huỷ đơn vé qua `POST /api/orders/{id}/cancel`.
  - Kiểm tra đủ các điều kiện: đơn tồn tại (`404`), trạng thái là `PENDING` (`409` nếu `PAID`/`CANCELLED`), `eventDate - TODAY >= 3` ngày (`409` nếu `< 3` ngày).
  - Cập nhật `status = CANCELLED` (không `DELETE` bản ghi), giải phóng sức chứa và an toàn đồng thời (`@Transactional` + khoá `Event`/`TicketOrder`).
- **Tệp dự kiến thay đổi**:
  - Sửa: `backend/src/main/java/com/eventtix/controller/TicketOrderController.java`
  - Sửa: `backend/src/main/java/com/eventtix/service/TicketOrderService.java`
  - Sửa: `backend/src/main/java/com/eventtix/repository/TicketOrderRepository.java` (nếu bổ sung query khoá)
- **Cách kiểm thử**:
  - Huỷ đơn `PENDING` cách ngày sự kiện đúng 3 ngày (ID #1, sự kiện `2026-12-22`, `TODAY=2026-12-19`) → `200`, kiểm tra MySQL còn bản ghi với `status='CANCELLED'`, sức chứa `STANDARD` sự kiện #1 giảm tương ứng và tạo đơn mới bù chỗ thành công.
  - Huỷ đơn `PENDING` còn 2 ngày (ID #5, `2026-12-21`) → `409`.
  - Huỷ đơn `PAID` (ID #3) hoặc đã `CANCELLED` (ID #12) → `409`.
  - Huỷ đơn không tồn tại (`id=999`) → `404`; `id=abc` → `400`.
- **Điều kiện hoàn thành**:
  - API tuân thủ đầy đủ quy tắc nghiệp vụ, dữ liệu MySQL nhất quán, không xoá bản ghi.

---

### Task 1.4 – Cập nhật giao diện React Frontend

- **Mục tiêu**:
  - Thêm hàm `cancelOrder(id)` và cập nhật `fetchOrders` hỗ trợ `ticketType` trong `ordersApi.js`.
  - Thêm ô lọc `Loại vé` (`Tất cả loại vé`, `STANDARD`, `VIP`) kết hợp mượt với `status`, `size`, `page`.
  - Thêm cột thao tác và nút `Huỷ` cho từng đơn đủ điều kiện (`PENDING` và `eventDate - today >= 3` ngày), có xác nhận trước khi huỷ, hiển thị banner thành công/lỗi từ Backend và tự tải lại danh sách.
  - Sửa khởi tạo `eventId` mặc định ở form tạo đơn theo danh sách `events` thực tế từ DB (tránh phụ thuộc cứng vào `eventId = "1"`).
- **Tệp dự kiến thay đổi**:
  - Sửa: `frontend/src/api/ordersApi.js`
  - Sửa: `frontend/src/App.jsx`
  - Sửa: `frontend/src/styles.css` (style nút Huỷ / badge hoặc cột hành động gọn gàng)
- **Cách kiểm thử**:
  - Chạy `npm run build` kiểm tra không lỗi biên dịch.
  - Chạy Backend + Frontend (`localhost:5173`), thao tác lọc loại vé kết hợp trạng thái, chuyển trang, huỷ đơn có xác nhận, xác minh UI cập nhật đúng và thử tạo đơn sau khi giải phóng chỗ.
- **Điều kiện hoàn thành**:
  - Giao diện hiển thị sạch sẽ, bộ lọc và phân trang đồng bộ với API, huỷ đơn hoạt động đầy đủ xác nhận/thông báo, không hỏng chức năng tạo đơn và xem sự kiện.

---

### Task 1.5 – Kiểm thử tự động và kiểm thử thực tế toàn trình (E2E)

- **Mục tiêu**:
  - Xây dựng bộ test JUnit 5 + MockMvc (và test concurrency) cho toàn bộ Task 1 và chức năng tạo đơn hiện có.
  - Thực hiện quy trình kiểm thử thực tế: dừng Backend → chạy `database/init.sql` → khởi động lại Backend + Frontend → chạy toàn bộ ca API, MySQL và UI theo `docs/test-plan.md`.
- **Tệp dự kiến thay đổi**:
  - Tạo mới: `backend/src/test/java/com/eventtix/service/TicketOrderServiceTest.java`
  - Tạo mới: `backend/src/test/java/com/eventtix/controller/TicketOrderControllerTest.java`
- **Cách kiểm thử**:
  - Chạy `.\gradlew.bat test` trong `eventtix-orders/backend/`.
  - Chạy script kiểm thử API thực tế (`Invoke-RestMethod` / `curl`) và kiểm tra dữ liệu bằng `mysql` CLI, kiểm tra UI trên trình duyệt.
- **Điều kiện hoàn thành**:
  - 100% test tự động PASS, toàn bộ test case trong `docs/test-plan.md` đạt PASS, working tree sạch sau khi commit đúng phạm vi.

---

## Kế hoạch triển khai Task 4.2 – Thêm vé vào đơn có tính phí và lưu lịch sử

### Thứ tự thực hiện Task 4.2 (theo 10 phần)

1. **Phần 1**: Phân tích code hiện có, thiết kế bảng lịch sử & API, cập nhật tài liệu đặc tả/kế hoạch/test plan.
2. **Phần 2 & 3**: Thiết kế bảng `order_ticket_addition_history`, tạo Entity `OrderTicketAdditionHistory`, Repository `OrderTicketAdditionHistoryRepository`, DTO `AddTicketsRequest`.
3. **Phần 4**: Triển khai nghiệp vụ thêm vé, tính phí, khoá đồng thời (`Event -> TicketOrder`) và transaction trong `TicketOrderService`.
4. **Phần 5**: Triển khai endpoints `POST /api/orders/{orderId}/add-tickets` và `GET /api/orders/{orderId}/ticket-addition-history` trong `TicketOrderController`.
5. **Phần 6**: Viết và chạy bộ test Backend (Unit test JUnit 5 + MockMvc + kiểm tra rollback transaction).
6. **Phần 7**: Triển khai giao diện thêm vé (nút `Thêm vé`, form/modal, tính phí dự kiến, kiểm tra input, xử lý lỗi/thành công).
7. **Phần 8**: Triển khai giao diện lịch sử thêm vé (tải lịch sử từ API, hiển thị cũ → mới, thông báo khi rỗng).
8. **Phần 9**: Kiểm thử tích hợp thực tế Backend + MySQL (`init.sql`) + React Frontend + kiểm tra đồng thời.
9. **Phần 10**: Review code, kiểm tra `git diff` / `.gitignore` và commit.

### Chi tiết từng nhóm công việc Task 4.2

#### Task 4.2.1 – Entity lịch sử, Repository và DTO (`Phần 2 & 3`)
- **Mục tiêu**: Định nghĩa bảng `order_ticket_addition_history` qua JPA (`id`, `order_id` FK + index, `previous_quantity`, `new_quantity`, `added_tickets`, `fee`, `added_date`) và DTO `AddTicketsRequest` (`JsonNode addedTickets`) để bắt chặt số nguyên.
- **Tệp dự kiến thay đổi**:
  - Tạo mới: `backend/src/main/java/com/eventtix/model/OrderTicketAdditionHistory.java`
  - Tạo mới: `backend/src/main/java/com/eventtix/repository/OrderTicketAdditionHistoryRepository.java`
  - Tạo mới: `backend/src/main/java/com/eventtix/dto/AddTicketsRequest.java`
- **Cách kiểm thử**: Biên dịch `.\gradlew.bat compileJava` và khởi động Backend sau `init.sql` để xác nhận Hibernate tạo đúng bảng, FK và index trong MySQL (`SHOW CREATE TABLE order_ticket_addition_history`).
- **Điều kiện hoàn thành**: Bảng `order_ticket_addition_history` tự sinh đúng cấu trúc khi khởi động Backend, không ảnh hưởng `init.sql`.

#### Task 4.2.2 – Service & Controller (`Phần 4 & 5`)
- **Mục tiêu**: Triển khai `addTickets(orderId, rawAddedTickets)` và `getTicketAdditionHistory(orderId)` với đầy đủ kiểm tra (`400/404/409`), công thức phí số nguyên chính xác, `@Transactional`, khoá `Event -> TicketOrder`, cùng 2 endpoint REST mới.
- **Tệp dự kiến thay đổi**:
  - Sửa: `backend/src/main/java/com/eventtix/service/TicketOrderService.java`
  - Sửa: `backend/src/main/java/com/eventtix/controller/TicketOrderController.java`
- **Cách kiểm thử**: Test `.\gradlew.bat test` (Unit + MockMvc cho toàn bộ nhóm A–H).
- **Điều kiện hoàn thành**: Toàn bộ ca kiểm tra trạng thái, số vé thêm, ngày sự kiện, số lần thêm, sức chứa, làm tròn phí, lịch sử và rollback đều đạt.

#### Task 4.2.3 – Frontend React Thêm vé & Lịch sử (`Phần 7 & 8`)
- **Mục tiêu**: Bổ sung `addTicketsToOrder` và `fetchTicketAdditionHistory` trong `ordersApi.js`; hiển thị nút `Thêm vé` (chỉ cho `PENDING`), form/modal thêm vé có ước tính phí & validate `1..6`, nút/khu vực `Lịch sử thêm vé` tải trực tiếp từ Backend theo thứ tự cũ → mới.
- **Tệp dự kiến thay đổi**:
  - Sửa: `frontend/src/api/ordersApi.js`
  - Sửa: `frontend/src/App.jsx`
  - Sửa: `frontend/src/styles.css`
- **Cách kiểm thử**: `npm run build`, thao tác trực tiếp và kiểm tra qua Vite proxy + MySQL sau `F5` reload trang.
- **Điều kiện hoàn thành**: Build không lỗi, giao diện cập nhật `quantity`/`addedFee`/`addCount` đồng bộ từ Backend, lịch sử bền vững qua reload và không hỏng chức năng Task 4.1.

#### Task 4.2.4 – Kiểm thử tích hợp & Commit (`Phần 6, 9, 10`)
- **Mục tiêu**: Chạy toàn bộ test tự động Backend, chạy kịch bản API + MySQL + đồng thời trên dữ liệu `init.sql` sạch, kiểm tra giao diện và commit sạch phạm vi.
- **Tệp dự kiến thay đổi**:
  - Sửa: `backend/src/test/java/com/eventtix/service/TicketOrderServiceTest.java`
  - Sửa: `backend/src/test/java/com/eventtix/controller/TicketOrderControllerTest.java`
- **Điều kiện hoàn thành**: Tất cả test case Nhóm A–H (45 test case) đều PASS và được đối chiếu trên MySQL thực tế.
