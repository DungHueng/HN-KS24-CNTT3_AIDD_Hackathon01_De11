# Quy ước dự án (Project Conventions) – EventTix Orders

Tài liệu này mô tả các quy ước kỹ thuật được kế thừa từ mã nguồn hiện có và chuẩn hoá cho quá trình phát triển tiếp theo của dự án `eventtix-orders`.

---

## 1. Công nghệ sử dụng

- **Backend**: Java 17 (Gradle toolchain), Spring Boot `3.3.5` (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-test`), cổng `8080`.
- **Database**: MySQL 8.x (`mysql-connector-j`), cơ sở dữ liệu `eventtix_db`, charset `utf8mb4` / `utf8mb4_unicode_ci`.
- **Frontend**: React `18.3.1`, Vite `5.4.10`, CSS thuần (`styles.css`), `fetch` API qua Vite proxy `/api` → `http://localhost:8080`, cổng `5173`.
- **Cấu hình môi trường**: Tệp `.env` đặt tại `eventtix-orders/.env` (nạp vào Spring qua `spring.config.import=optional:file:../.env[.properties]` khi chạy backend từ thư mục `eventtix-orders/backend/`).

---

## 2. Cấu trúc thư mục

```text
starter-kit/
├── .git/
├── submission.md
├── sample-agent.diff
└── eventtix-orders/
    ├── .env                        # Biến môi trường cục bộ (không commit)
    ├── .env.example                # Mẫu biến môi trường
    ├── .gitignore
    ├── docs/                       # Tài liệu phân tích, đặc tả, kế hoạch, kiểm thử
    │   ├── project-conventions.md
    │   ├── business-spec.md
    │   ├── implementation-plan.md
    │   └── test-plan.md
    ├── database/
    │   └── init.sql                # Script reset và khởi tạo dữ liệu mẫu
    ├── backend/
    │   ├── build.gradle
    │   ├── settings.gradle
    │   ├── gradlew / gradlew.bat
    │   └── src/
    │       ├── main/
    │       │   ├── java/com/eventtix/
    │       │   │   ├── EventTixApplication.java
    │       │   │   ├── config/     # Cấu hình (CORS, clock/system date)
    │       │   │   ├── controller/ # REST Controllers
    │       │   │   ├── dto/        # Request / Response DTO
    │       │   │   ├── exception/  # ApiException, GlobalExceptionHandler
    │       │   │   ├── model/      # JPA Entities và Enums
    │       │   │   ├── repository/ # Spring Data JPA Repositories
    │       │   │   └── service/    # Business Logic Services
    │       │   └── resources/
    │       │       └── application.properties
    │       └── test/
    │           └── java/com/eventtix/  # Unit tests & Integration tests (JUnit 5 / MockMvc)
    └── frontend/
        ├── index.html
        ├── package.json
        ├── vite.config.js
        └── src/
            ├── main.jsx
            ├── App.jsx
            ├── styles.css
            └── api/
                └── ordersApi.js    # Tập trung toàn bộ lời gọi HTTP tới Backend
```

---

## 3. Quy tắc đặt tên

- **Ngôn ngữ mã nguồn**: Toàn bộ tên package, class, method, biến, hằng số, tệp mới, tên endpoint API sử dụng **tiếng Anh có nghĩa**, rõ ràng, nhất quán với mã nguồn hiện có.
- **Nhãn hiển thị UI & thông báo người dùng**: Giữ nhất quán với giao diện hiện có (tiếng Việt trên UI React, thông báo lỗi API rõ ràng).
- **Backend Java**:
  - Package viết thường: `com.eventtix.<layer>`.
  - Class / Enum: `PascalCase` (VD: `TicketOrderService`, `OrderStatus`, `SystemDateProvider`).
  - Method / biến: `camelCase` (VD: `cancelOrder`, `ticketType`).
  - Hằng số: `UPPER_SNAKE_CASE` (VD: `MAX_TICKETS_PER_ORDER`, `MAX_PAGE_SIZE`).
  - Cột DB map sang field Java theo chuẩn `snake_case` (DB) ↔ `camelCase` (Java) qua `@Column(name = "...")`.
- **Database**: Tên bảng và tên cột dùng `snake_case` số nhiều cho bảng (`events`, `ticket_orders`).
- **Frontend React**:
  - Component: `PascalCase` (`.jsx`).
  - Module hàm tiện ích / API: `camelCase` (`.js`, VD: `ordersApi.js`).
  - CSS classes: `kebab-case` (VD: `.filter-row`, `.form-grid`).

---

## 4. Quy tắc viết API

- **Tiền tố chung**: Tất cả API đều bắt đầu bằng `/api`.
- **Danh sách endpoint hiện có và mở rộng cho Task 1**:
  - `GET /api/health` → trả `{ "ok": true, "today": "YYYY-MM-DD" }`.
  - `GET /api/events` → trả `{ "events": [...] }`.
  - `GET /api/orders?status=&ticketType=&page=1&size=10` → trả `{ "orders": [...], "page": 1, "size": 10, "totalItems": N, "totalPages": M }`.
  - `POST /api/orders` → tạo đơn mới, trả HTTP `201 Created` với `{ "order": {...} }`.
  - `POST /api/orders/{id}/cancel` → huỷ đơn vé, trả HTTP `200 OK` với `{ "order": {...} }`.
- **Nguyên tắc thiết kế**:
  - Không tạo API trùng chức năng.
  - Luôn bọc đối tượng trả về trong JSON object có key rõ nghĩa (`order`, `orders`, `events`) theo đúng phong cách sẵn có của dự án.
  - Định dạng ngày ISO-8601 (`YYYY-MM-DD`), tiền tệ dùng số nguyên VND (`int`).

---

## 5. Quy tắc xử lý lỗi

- **Cấu trúc JSON lỗi thống nhất** (`ApiErrorResponse`):
  ```json
  {
    "error": "Mô tả lỗi"
  }
  ```
- **Mã HTTP chuẩn**:
  - `400 Bad Request`: Dữ liệu đầu vào không hợp lệ (sai kiểu dữ liệu, thiếu trường bắt buộc, `page < 1`, `size` ngoài `1..50`, `ticketType` hoặc `status` không hợp lệ, `quantity` ngoài `1..6`, JSON hỏng).
  - `404 Not Found`: Không tìm thấy tài nguyên (`eventId` hoặc `orderId` không tồn tại).
  - `409 Conflict`: Vi phạm trạng thái hoặc quy tắc nghiệp vụ (sự kiện đã qua, hết sức chứa, đơn không ở trạng thái `PENDING`, huỷ đơn khi còn dưới 3 ngày).
- **Xử lý tập trung tại `GlobalExceptionHandler` (`@RestControllerAdvice`)**:
  - `ApiException` → trả đúng `HttpStatus` và message.
  - `HttpMessageNotReadableException` → `400`.
  - `MethodArgumentTypeMismatchException` (VD: `/api/orders/abc/cancel`) → `400`.
  - `MissingServletRequestParameterException` → `400`.
  - Không bao giờ để lỗi validate đầu vào rơi vào HTTP `500`.

---

## 6. Quy tắc Backend và Frontend

### Backend
- **Phân tầng rõ ràng**: `Controller` chỉ nhận tham số/DTO và gọi `Service`; toàn bộ logic nghiệp vụ và kiểm tra điều kiện nằm ở `Service`; truy vấn dữ liệu nằm ở `Repository`.
- **Ngày hệ thống tập trung**: Đọc `eventtix.today` (từ `EVENTTIX_TODAY` trong `.env`) thông qua một bean/provider tập trung (VD: `SystemDateProvider`) để dễ tiêm vào service và kiểm thử, tuyệt đối không viết cứng `LocalDate.of(2026, 12, 19)` trong code nghiệp vụ.
- **Giao dịch và đồng thời**: Các thao tác thay đổi dữ liệu và kiểm tra sức chứa (`createOrder`, `cancelOrder`) phải chạy trong `@Transactional` và sử dụng khoá bi quan (`PESSIMISTIC_WRITE` trên bản ghi `Event`) trước khi đếm sức chứa và ghi dữ liệu để ngăn race condition giữa hai nhân viên thao tác cùng lúc.
- **Không viết cứng dữ liệu mẫu**: Không hardcode `eventId`, `orderId`, giá vé, sức chứa, hoặc ngày sự kiện cụ thể; mọi tính toán dựa trên dữ liệu thực tế từ MySQL.
- **Bảo toàn cấu trúc DB**: Không sửa bảng/dữ liệu mẫu trong `init.sql` (đặc biệt không sửa `rescheduled` hay `EVENTTIX_TODAY`).

### Frontend
- **Tập trung API**: Mọi `fetch` đặt trong `src/api/ordersApi.js`, dùng chung `parseResponse` để bắt lỗi `{ error }` từ Backend.
- **Không tin cậy hoàn toàn kiểm tra ở Frontend**: Frontend chỉ hỗ trợ UX (ẩn/hiển nút Huỷ phù hợp, xác nhận trước khi huỷ, hiển thị banner thông báo), Backend luôn là nơi xác thực cuối cùng.
- **Đồng bộ state**: Sau khi tạo đơn hoặc huỷ đơn, tải lại danh sách đơn theo bộ lọc hiện hành để đồng bộ dữ liệu thực tế từ Backend.

---

## 7. Quy tắc Git và Commit

- Trước khi code phải kiểm tra `git status` và nhánh hiện tại; không ghi đè thay đổi chưa commit của người dùng.
- Commit theo từng task hoàn thành với tiền tố chuẩn:
  - `docs: ...` – cập nhật/thêm tài liệu.
  - `feat: ...` – thêm tính năng mới.
  - `fix: ...` – sửa lỗi.
  - `test: ...` – bổ sung hoặc cập nhật kiểm thử.
- Không chạy các lệnh phá huỷ (`git reset --hard`, `git clean -fd`) và không tự ý `git push`.

---

## 8. Quy tắc bảo mật

- Kiểm tra `.gitignore` trước mỗi lần commit.
- Tuyệt đối không đưa lên Git: `.env`, mật khẩu DB, API key, secret, `backend/build/`, `backend/.gradle/`, `backend/bin/`, `frontend/node_modules/`, `frontend/dist/`, `.idea/`, tệp `*.log`.
- Không trả stack trace hoặc thông tin cấu hình nhạy cảm trong phản hồi lỗi API.
- Dùng JPA/Parameterized Queries (không nối chuỗi SQL thô với đầu vào người dùng) để tránh SQL Injection.
