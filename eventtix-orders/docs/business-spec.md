# Đặc tả nghiệp vụ (Business Specification) – EventTix Orders

Tài liệu đặc tả nghiệp vụ nền tảng của hệ thống `eventtix-orders`, phạm vi chi tiết của **Task 4.1** (Sửa lỗi phân trang, lọc loại vé, huỷ đơn vé), **Task 4.2** (Thêm vé vào đơn `PENDING` có tính phí và lưu lịch sử MySQL) và **Task 4.3** (Thanh toán có mã giảm giá `TIX10`, huỷ/hoàn tiền đơn `PAID` sự kiện đổi giờ và báo cáo bán vé).

---

## 1. Tổng quan nghiệp vụ

`eventtix-orders` là hệ thống quản lý đơn đặt vé cho các sự kiện (ca nhạc, hội thảo, sự kiện cộng đồng...). Nhân viên sử dụng hệ thống để xem danh sách sự kiện, tạo đơn đặt vé, tra cứu/lọc/phân trang đơn vé và huỷ đơn vé khi đủ điều kiện.

---

## 2. Ngày hệ thống (`TODAY`)

- Hệ thống vận hành theo ngày chuẩn `TODAY` được cấu hình qua biến môi trường `EVENTTIX_TODAY` trong `eventtix-orders/.env` (giá trị hiện tại: `2026-12-19`).
- Không được thay đổi giá trị trong `.env` và không được viết cứng ngày `2026-12-19` trong mã nghiệp vụ.
- Toàn bộ phép so sánh ngày (kiểm tra sự kiện đã diễn ra, tính số ngày trước sự kiện để huỷ đơn) đều lấy ngày từ bộ cung cấp ngày hệ thống tập trung (đồng bộ với `GET /api/health`).

---

## 3. Sự kiện, loại vé và tiền vé

### 3.1. Sự kiện (`events`)
- Mỗi sự kiện có `id`, `name`, `eventDate` (ngày diễn ra), `startTime`, giá và sức chứa riêng cho từng loại vé, cùng cờ `rescheduled` (`BOOLEAN`).
- `rescheduled = true` (`1` trong MySQL) nghĩa là ban tổ chức đã đổi giờ diễn ra sự kiện sau khi mở bán. Không được tự ý sửa dữ liệu `rescheduled` trong `database/init.sql`.

### 3.2. Loại vé (`TicketType`)
- Có đúng 2 loại vé hợp lệ:
  - `STANDARD`: sử dụng `standardPrice` và `standardCapacity`.
  - `VIP`: sử dụng `vipPrice` và `vipCapacity`.
- Mỗi đơn vé chỉ áp dụng cho một loại vé duy nhất (`STANDARD` hoặc `VIP`).

### 3.3. Tiền vé
- Toàn bộ tiền tệ sử dụng **số nguyên VND** (`int`).
- `quantity`: số lượng vé hiện tại của đơn (khi tạo mới: số nguyên từ `1` đến `6`).
- `ticketAmount`: tiền vé tại thời điểm tạo đơn = `quantity_lúc_tạo * đơn_giá_loại_vé`. **Không được ghi đè `ticketAmount`** khi có nghiệp vụ thêm vé về sau.
- `addedFee`: tổng tiền của các lần thêm vé (mặc định `0` khi tạo mới).
- Tiền vé cuối cùng trước giảm giá (hiển thị cột "Tạm tính"): `ticketAmount + addedFee`.
- Các cột mở rộng đã có sẵn trong bảng `ticket_orders` (`add_count`, `added_fee`, `discount_code`, `discount`, `final_amount`, `paid_date`, `refund_amount`) được giữ nguyên cấu trúc và giá trị mặc định khi tạo đơn mới.

---

## 4. Các trạng thái đơn vé (`OrderStatus`)

Hệ thống có 3 trạng thái đơn vé:

| Trạng thái | Ý nghĩa | Giữ sức chứa | Chuyển trạng thái / Thao tác hợp lệ |
|---|---|---|---|
| `PENDING` | Chờ thanh toán (mặc định khi tạo đơn) | Có | → `CANCELLED` (huỷ đơn nếu `>= 3` ngày); thêm vé (`eventDate > TODAY`, tối đa 2 lần); → `PAID` (thanh toán nếu `eventDate >= TODAY`) |
| `PAID` | Đã thanh toán | Có | Không được thêm vé (`409`), không được thanh toán lại (`409`); → `CANCELLED` (chỉ khi `rescheduled = 1` và `eventDate - TODAY >= 3`, hoàn `100% finalAmount`) |
| `CANCELLED` | Đã huỷ | Không | Trạng thái kết thúc; không được huỷ lại, thêm vé hoặc thanh toán (`409`) |

---

## 5. Quy tắc sức chứa và xử lý đồng thời

- **Số vé đang giữ** của một cặp `(eventId, ticketType)` bằng tổng `quantity` của tất cả các đơn có trạng thái thuộc `{PENDING, PAID}`.
- Đơn `CANCELLED` **không** được tính vào số vé đang giữ; khi đơn `PENDING` bị huỷ thành `CANCELLED`, chỗ được giải phóng ngay lập tức cho các đơn mới.
- Sức chứa `STANDARD` và `VIP` của cùng một sự kiện được tính **độc lập**.
- Tổng số vé đang giữ sau khi tạo mới hoặc cập nhật không được vượt quá `capacityFor(ticketType)`. Nếu vượt quá → trả `409 Conflict`.
- **An toàn đồng thời (Concurrency)**:
  - Khi hai nhân viên tạo đơn cùng lúc (hoặc một người tạo đơn trong khi người khác thao tác trên cùng sự kiện), dịch vụ phải thực thi trong transaction (`@Transactional`) và khoá bi quan bản ghi `Event` (`SELECT ... FOR UPDATE` / `LockModeType.PESSIMISTIC_WRITE`) trước khi đếm số vé đang giữ và lưu đơn.
  - Điều này đảm bảo hai request đồng thời vào cùng sự kiện được tuần tự hoá ở tầng DB, không bao giờ xảy ra vượt sức chứa (oversell).

---

## 6. Đặc tả chi tiết Task 1

### 6.1. Sửa lỗi phân trang (`GET /api/orders`)
- Sắp xếp đơn vé theo thứ tự xác định (`id ASC`) để không trùng lặp và không bỏ sót bản ghi giữa các trang.
- Tham số:
  - `page`: số nguyên bắt đầu từ `1` (mặc định `1` nếu không truyền hoặc rỗng).
  - `size`: số nguyên trong khoảng `1..50` (mặc định `10` nếu không truyền hoặc rỗng).
- Quy tắc kiểm tra:
  - `page` không phải số nguyên hoặc `page < 1` → `400 Bad Request`.
  - `size` không phải số nguyên hoặc `size < 1` hoặc `size > 50` → `400 Bad Request`.
- Quy tắc tính toán:
  - `totalItems`: tổng số đơn thoả mãn bộ lọc.
  - `totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size)` (tránh phép chia nguyên làm mất phần dư).
  - Nếu `page > totalPages` (bao gồm cả khi `totalItems == 0` và `page >= 1`): trả HTTP `200 OK` với `orders: []`, `page` giữ nguyên giá trị yêu cầu, `size`, `totalItems`, `totalPages`.

### 6.2. Lọc theo loại vé (`GET /api/orders`)
- Bổ sung query parameter `ticketType` (tuỳ chọn):
  - Giá trị hợp lệ: `STANDARD` hoặc `VIP` (nếu không truyền hoặc truyền chuỗi rỗng `""` thì lấy tất cả loại vé).
  - Giá trị khác `STANDARD` / `VIP` → `400 Bad Request`.
- Kết hợp đồng thời với `status`, `page`, `size`:
  - Lọc theo `status` (nếu có) và `ticketType` (nếu có) trước khi tính `totalItems`, `totalPages` và cắt trang.
- Giao diện Frontend:
  - Bổ sung `<select>` chọn loại vé gồm: `Tất cả loại vé` (`""`), `STANDARD`, `VIP`.
  - Khi thay đổi `status`, `ticketType` hoặc `size`, đặt lại `page = 1` và gọi lại API.
  - Cập nhật phân trang theo kết quả lọc mới.

### 6.3. Huỷ đơn vé (`POST /api/orders/{id}/cancel`)
- **Điều kiện thành công**:
  - Tìm thấy đơn theo `id` (nếu không thấy → `404 Not Found`).
  - Trạng thái đơn hiện tại phải là `PENDING` (nếu là `PAID` hoặc `CANCELLED` → `409 Conflict`).
  - Khoảng cách ngày từ `TODAY` đến ngày diễn ra sự kiện: `ChronoUnit.DAYS.between(today, event.eventDate) >= 3`.
    - Ví dụ với `TODAY = 2026-12-19`: sự kiện `2026-12-22` (còn 3 ngày) → được huỷ; sự kiện `2026-12-21` (còn 2 ngày), `2026-12-19` (0 ngày), hoặc sự kiện đã qua (`< 0` ngày) → `409 Conflict`.
- **Hành vi cập nhật**:
  - Không xoá bản ghi (`DELETE`) khỏi cơ sở dữ liệu.
  - Cập nhật `status = CANCELLED`, lưu lại vào bảng `ticket_orders`.
  - Trả về HTTP `200 OK` với `{ "order": <đơn sau cập nhật> }`.
- **Giao diện Frontend**:
  - Thêm cột thao tác với nút `Huỷ` cho từng đơn.
  - Chỉ hiển thị nút `Huỷ` đối với đơn đủ điều kiện (`status === "PENDING"` và `eventDate - today >= 3` ngày).
  - Khi bấm `Huỷ`, yêu cầu người dùng xác nhận trước khi gửi request.
  - Hiển thị banner thông báo thành công (`Đã huỷ đơn #<id>`) hoặc thông báo lỗi từ Backend (VD: nếu tab khác đã xử lý đơn trước đó).
  - Tải lại danh sách đơn sau khi huỷ để đồng bộ trạng thái và phân trang.

---

## 7. Đặc tả chi tiết Task 4.2 – Thêm vé có tính phí và lưu lịch sử

### 7.1. Điều kiện cho phép thêm vé
- **Trạng thái đơn**: Chỉ đơn `PENDING` được thêm vé (`404` nếu không thấy đơn; `409` nếu `PAID` hoặc `CANCELLED`).
- **Số vé thêm (`addedTickets`)**: Bắt buộc, phải là số nguyên trong khoảng `1..6` (`400` nếu thiếu, bằng `0`, âm, `> 6`, số thập phân như `1.5`, hoặc chuỗi không hợp lệ). Giới hạn `6` chỉ áp dụng cho số vé thêm trong một lần; tổng `quantity` của đơn sau khi thêm không bị chặn ở mức `6` mà chỉ giới hạn bởi sức chứa còn lại.
- **Ngày sự kiện**: Phải thoả `eventDate > TODAY` (đọc từ `EVENTTIX_TODAY` qua `SystemDateProvider`). Nếu `eventDate <= TODAY` (diễn ra hôm nay hoặc đã qua) → `409 Conflict`.
- **Giới hạn số lần thêm**: Mỗi đơn chỉ được thêm vé tối đa `2` lần dựa trên `addCount` (`0` → lần 1, `1` → lần 2, `>= 2` → `409 Conflict`). Yêu cầu thất bại không làm tăng `addCount`.
- **Sức chứa và đồng thời**:
  - Sử dụng `@Transactional` và khoá bi quan theo đúng thứ tự `Event` (`PESSIMISTIC_WRITE`) → `TicketOrder` (`PESSIMISTIC_WRITE`).
  - `currentHeldTickets` là tổng `quantity` của các đơn `PENDING` và `PAID` cùng `eventId` và `ticketType` (đã bao gồm `quantity` hiện tại của đơn đang thao tác; không tính đơn `CANCELLED`).
  - Điều kiện hợp lệ: `currentHeldTickets + addedTickets <= capacityFor(ticketType)` (cho phép khi bằng đúng sức chứa; vượt quá → `409 Conflict`, rollback toàn bộ, không đổi `quantity`, `addedFee`, `addCount` và không ghi lịch sử).

### 7.2. Quy tắc tính phí thêm vé
- Mỗi lần thêm vé tính phí độc lập dựa trên `ticketPrice = event.priceFor(order.getTicketType())`:
  - `2` vé đầu tiên trong lần thêm: tính `100%` giá vé.
  - Từ vé thứ `3` trở đi trong lần thêm: giảm `15%` giá vé (làm tròn xuống phần nguyên VND cho từng vé giảm).
- Công thức tính bằng số nguyên:
  - `discountedUnitPrice = (int) (((long) ticketPrice * 85L) / 100L)`
  - `fee = Math.min(addedTickets, 2) * ticketPrice + Math.max(addedTickets - 2, 0) * discountedUnitPrice`
- Ví dụ chuẩn hoá: Đơn `STANDARD`, giá `500.000` VND, thêm `4` vé → `2 * 500.000 + 2 * 425.000 = 1.850.000` VND.

### 7.3. Cập nhật đơn và lưu lịch sử MySQL (`order_ticket_addition_history`)
- Khi hợp lệ (trong cùng transaction):
  - `quantity = previousQuantity + addedTickets`
  - `addCount = addCount + 1`
  - `addedFee = addedFee + fee`
  - Giữ nguyên `ticketAmount`, `status`, `ticketType`, `event`.
- Bảng lịch sử `order_ticket_addition_history` (Hibernate `ddl-auto=update` tự tạo lại mỗi khi `init.sql` reset DB):
  - `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
  - `order_id` (`BIGINT NOT NULL`, FK `fk_addition_history_order` → `ticket_orders(id)`, index `idx_addition_history_order_id`)
  - `previous_quantity` (`INT NOT NULL`)
  - `new_quantity` (`INT NOT NULL`)
  - `added_tickets` (`INT NOT NULL`)
  - `fee` (`INT NOT NULL`)
  - `added_date` (`DATE NOT NULL`, lưu giá trị `TODAY`)
- Mỗi lần thêm thành công tạo đúng `1` bản ghi lịch sử; nếu thêm thất bại hoặc lưu lịch sử lỗi thì toàn bộ transaction rollback.

### 7.4. API mới cho Task 4.2
- `POST /api/orders/{orderId}/add-tickets`:
  - Request: `{ "addedTickets": 4 }`
  - Response `200 OK`: `{ "order": <TicketOrder>, "fee": <int>, "history": [<OrderTicketAdditionHistory>...] }` (lịch sử sắp xếp từ cũ đến mới theo `id ASC`).
- `GET /api/orders/{orderId}/ticket-addition-history`:
  - `404` nếu đơn không tồn tại.
  - `200 OK`: `{ "orderId": <orderId>, "history": [...] }` (danh sách rỗng `[]` nếu chưa có lịch sử, sắp xếp từ cũ đến mới theo `id ASC`).

---

## 8. Đặc tả chi tiết Task 4.3 – Thanh toán, Hoàn tiền sự kiện đổi giờ và Báo cáo bán vé

### 8.1. Thanh toán đơn vé (`POST /api/orders/{orderId}/pay`)
- **Điều kiện thực hiện** (trong `@Transactional` và khoá `Event -> TicketOrder` bằng `PESSIMISTIC_WRITE` để chống thanh toán trùng đồng thời):
  - Tìm thấy đơn (`404` nếu không tồn tại).
  - Trạng thái hiện tại phải là `PENDING` (`409 Conflict` nếu `PAID` hoặc `CANCELLED`).
  - Ngày sự kiện phải thoả `eventDate >= TODAY` (`409 Conflict` nếu `eventDate < TODAY`; **được phép** thanh toán khi `eventDate == TODAY`).
- **Tính tiền và mã giảm giá**:
  - Tạm tính: `subtotal = ticketAmount + addedFee` (không tính theo `quantity * price`).
  - Nếu không gửi `discountCode`, hoặc `discountCode` là `null`/rỗng/chỉ gồm khoảng trắng → coi như không nhập mã (`discountCode = null`, `discount = 0`).
  - Nếu có mã: phân biệt chữ hoa/thường tuyệt đối (không tự chuyển hoa, không chấp nhận `tix10` hay `Tix10`).
  - Mã hợp lệ duy nhất là `"TIX10"` và phải kèm điều kiện `quantity >= 2` (số vé hiện tại sau các lần thêm):
    - Mã khác `"TIX10"` → `400 Bad Request`.
    - Mã `"TIX10"` nhưng `quantity < 2` → `400 Bad Request`.
    - Khi hợp lệ: `discount = Math.min((int) (((long) subtotal * 10L) / 100L), 150_000)`.
  - `finalAmount = subtotal - discount` (số nguyên VND, không âm).
- **Cập nhật khi thanh toán thành công**:
  - `discountCode` (`"TIX10"` hoặc `null`), `discount`, `finalAmount`, `status = PAID`, `paidDate = TODAY`.
  - Giữ nguyên `ticketAmount`, `addedFee`, `quantity`, `addCount`.
  - Phản hồi `200 OK`: `{ "order": <TicketOrder>, "ticketAmount": ..., "addedFee": ..., "subtotal": ..., "discountCode": ..., "discount": ..., "finalAmount": ..., "paidDate": ... }`.

### 8.2. Quy tắc tự quyết định: Huỷ đơn `PAID` khi sự kiện đổi giờ (`POST /api/orders/{id}/cancel`)

**Câu hỏi nghiệp vụ:**
Khách đã thanh toán vé của sự kiện bị ban tổ chức đổi giờ có được trả vé hay không? Nếu được, hoàn bao nhiêu và có áp dụng điều kiện thời gian không?

**Quyết định:**
Cho phép huỷ đơn `PAID` nếu `rescheduled = 1`, hoàn `100% finalAmount` và chỉ chấp nhận khi còn ít nhất `3` ngày trước ngày sự kiện (`eventDate - TODAY >= 3`).

**Lý do:**
Sự kiện đổi giờ làm thay đổi điều kiện tham dự ban đầu. Cho phép khách trả vé và nhận lại toàn bộ số tiền thực tế đã thanh toán (`finalAmount`) giúp bảo vệ quyền lợi khách hàng (không hoàn theo `ticketAmount + addedFee` nếu đơn đã dùng mã giảm giá, không tính lại mã giảm giá). Giới hạn tối thiểu `3` ngày giúp có thời gian xử lý nghiệp vụ trước khi sự kiện diễn ra.

**Cập nhật dữ liệu & API huỷ đơn mở rộng (`POST /api/orders/{id}/cancel`)**:
- Không tạo API huỷ trùng lặp; mở rộng `POST /api/orders/{id}/cancel` trong `@Transactional` + khoá `Event -> TicketOrder`:
  - `PENDING`: giữ nguyên quy tắc Task 4.1 (`eventDate - TODAY >= 3` → `status = CANCELLED`, `refundAmount = 0`, `refundedDate = null`).
  - `PAID`:
    - Nếu `event.rescheduled == false` (`0`) → `409 Conflict`.
    - Nếu `eventDate - TODAY < 3` → `409 Conflict`.
    - Nếu hợp lệ → `status = CANCELLED`, `refundAmount = finalAmount`, `refundedDate = TODAY`, lưu thêm 1 bản ghi truy vết vào bảng `order_refund_history` trong cùng transaction.
  - `CANCELLED` → `409 Conflict`.
- Đơn `CANCELLED` lập tức giải phóng sức chứa theo quy tắc giữ chỗ hiện có (`PENDING`, `PAID`).
- Phản hồi `200 OK` gồm `{ "order": <TicketOrder đã cập nhật> }` (có đủ `status = CANCELLED`, `refundAmount`, `refundedDate`).

**Ca kiểm thử bắt buộc cho quyết định này:**
1. Một đơn `PAID` thuộc sự kiện `rescheduled = 1`, còn ít nhất `3` ngày trước ngày diễn ra (VD: đơn `#3`, sự kiện `#2` ngày `2026-12-26`, `TODAY = 2026-12-19`):
   - Gọi `POST /api/orders/3/cancel`.
   - Kết quả mong đợi: HTTP `200`, `status = CANCELLED`, `refundAmount = finalAmount` (`800000`), `refundedDate = 2026-12-19`, ghi nhận 1 dòng vào `order_refund_history` và giải phóng sức chứa.
2. `PAID` + `rescheduled = 0` → `409`.
3. `PAID` + `rescheduled = 1` nhưng còn dưới `3` ngày → `409`.
4. `PAID` + `rescheduled = 1` và còn đúng `3` ngày → thành công (`200`), `refundAmount = finalAmount`, `refundedDate = TODAY`.
5. `CANCELLED` → `409`.

### 8.3. Bổ sung Database cho Task 4.3
- Bảng `ticket_orders`: đã có `discount_code`, `discount`, `final_amount`, `paid_date`, `refund_amount`; bổ sung cột `refunded_date` (`DATE NULL`) thông qua `TicketOrder.refundedDate` (`ddl-auto=update`).
- Bảng mới `order_refund_history` (lưu lịch sử hoàn tiền khi huỷ đơn `PAID` sự kiện đổi giờ, tự tạo qua Hibernate `ddl-auto=update`):
  - `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
  - `order_id` (`BIGINT NOT NULL`, FK `fk_refund_history_order` → `ticket_orders(id)`, index `idx_refund_history_order_id`)
  - `refund_amount` (`INT NOT NULL`)
  - `refunded_date` (`DATE NOT NULL`)
  - `reason` (`VARCHAR(100) NOT NULL`, mặc định `"EVENT_RESCHEDULED"`)

### 8.4. Báo cáo bán vé theo ngày thanh toán (`GET /api/reports/sales?from=YYYY-MM-DD&to=YYYY-MM-DD`)
- **Kiểm tra tham số**:
  - Thiếu/rỗng `from` hoặc `to` → `400 Bad Request`.
  - Sai định dạng `YYYY-MM-DD` hoặc ngày không tồn tại (VD: `2026-02-30`) → `400 Bad Request`.
  - `from > to` → `400 Bad Request`.
- **Phạm vi tổng hợp dữ liệu (truy vấn aggregate tại MySQL)**:
  - Chỉ tính các đơn có `status = PAID` và `paid_date IS NOT NULL` và `from <= paid_date <= to`.
  - Không tính `PENDING`, không tính `CANCELLED` (kể cả đơn `PAID` đã bị huỷ/hoàn tiền).
- **Các chỉ số trả về (`200 OK`)**:
  - `from`, `to`
  - `totalPaidOrders`: tổng số đơn `PAID` trong khoảng ngày.
  - `discountedOrders`: số đơn trong tập trên có `discount > 0`.
  - `discountUsageRate`: nếu `totalPaidOrders == 0` thì `0`, ngược lại `Math.round((discountedOrders * 100.0) / totalPaidOrders)` (làm tròn số nguyên gần nhất, VD `2/3` → `67`, `1/2` → `50`).
  - `totalRevenue`: tổng `finalAmount` của các đơn thoả điều kiện (`0` nếu không có đơn).

---

## 9. Các quy tắc tự quyết định bổ sung khi đề bài chưa quy định

1. **Thiết kế API huỷ đơn**: Dùng `POST /api/orders/{id}/cancel`, trả `200 OK` với payload `{ "order": ... }`. Lý do: nhất quán với các endpoint REST hiện có (`/api/orders`) và đã được `CorsConfig` cho phép (`POST`), đồng thời thể hiện rõ đây là chuyển trạng thái nghiệp vụ chứ không phải xoá tài nguyên (`DELETE`).
2. **Tham số lọc `status` và `ticketType`**: Phân biệt chữ hoa đúng theo tên enum (`STANDARD`, `VIP`, `PENDING`, `PAID`, `CANCELLED`). Truyền chuỗi rỗng `""` tương đương không lọc (lấy tất cả); truyền giá trị sai (kể cả chữ thường như `vip` hay giá trị lạ) trả `400 Bad Request`.
3. **Tham số `page` và `size` dạng chuỗi trong Controller**: Nhận `rawPage` và `rawSize` dưới dạng `String` (không truyền hoặc rỗng → dùng mặc định `1` và `10`), kiểm tra chặt bằng regex số nguyên `^-?\d+$` trước khi ép kiểu. Cách này tránh lỗi `MethodArgumentTypeMismatchException` của Spring với giá trị như `1.5`, `abc` và kiểm soát thông báo lỗi `400` thống nhất. Nếu `page` là số nguyên rất lớn vượt quá `Integer.MAX_VALUE`, vẫn coi là vượt quá `totalPages` và trả `orders: []` (HTTP `200`) hoặc giới hạn an toàn kiểu `long` ở response `page`.
4. **Huỷ đơn của sự kiện có `rescheduled = true` trong Task 1**: Đề bài Task 1 chưa yêu cầu quy tắc hoàn tiền riêng cho sự kiện đổi giờ (thuộc phần thanh toán/hoàn tiền nâng cao sau này). Do đó trong Task 1, huỷ đơn `PENDING` của sự kiện có `rescheduled = true` (VD: đơn #4 của sự kiện #2 ngày `2026-12-26`) vẫn tuân theo đúng quy tắc chuẩn của Task 1 (`PENDING` và `eventDate - TODAY >= 3` → cho phép chuyển sang `CANCELLED`, `refundAmount` giữ `0`).
5. **Khởi tạo `eventId` mặc định ở form Tạo đơn (Frontend)**: Thay vì phụ thuộc cứng vào `eventId = "1"` khi dữ liệu kiểm thử của giảng viên có thể dùng ID khác, nếu danh sách `events` trả về không chứa `form.eventId` hiện tại thì tự động chọn `events[0].id`.
6. **Xác nhận và thông báo khi huỷ đơn trên Frontend**: Dùng hộp thoại xác nhận chuẩn (`window.confirm`) với nội dung ghi rõ mã đơn và tên khách/sự kiện trước khi gọi `POST /api/orders/{id}/cancel`.
7. **Quy định kiểm tra tên khách hàng khi tạo đơn**: `customerName` sau khi `trim()` phải không rỗng và có độ dài `<= 100` ký tự (khớp cột `VARCHAR(100)` trong MySQL, tránh lỗi DB 500 khi nhập quá dài).

8. **Kiểm tra số nguyên nghiêm ngặt cho `addedTickets` trong JSON**: Sử dụng `JsonNode` trong `AddTicketsRequest` để kiểm tra `isNumber() && isIntegralNumber()` thay vì để Jackson mặc định ép số thập phân như `1.5` thành `1`. Mọi giá trị thập phân (`1.5`), chuỗi (`"2"`, `"abc"`), `null` hoặc thiếu trường đều trả `400 Bad Request`.
9. **Thứ tự sắp xếp lịch sử thêm vé**: Sắp xếp theo `id ASC` (đồng bộ thứ tự thời gian tạo tăng dần từ cũ đến mới ngay cả khi nhiều lần thêm diễn ra trong cùng ngày `TODAY`).
10. **Cơ chế tạo bảng lịch sử sau `init.sql`**: Tận dụng JPA Entity `OrderTicketAdditionHistory` kết hợp `spring.jpa.hibernate.ddl-auto=update` có sẵn trong `application.properties` để bảng `order_ticket_addition_history` tự động được tạo lại sau mỗi lần chạy `database/init.sql` mà không làm thay đổi dữ liệu/cấu trúc trong `init.sql`.
11. **Đơn mẫu #9 và #20 trong `init.sql`**: Trong `init.sql`, đơn #9 (`add_count=2`, `added_fee=600000`) và #20 (`add_count=1`, `added_fee=400000`) được nạp sẵn không kèm dòng lịch sử; vì vậy `GET /api/orders/{id}/ticket-addition-history` ban đầu trả `[]`, đơn #9 vẫn bị chặn thêm lần 3 (`409`), và đơn #20 được thêm tiếp 1 lần (`addCount` thành `2`) và ghi nhận lịch sử từ lần thêm mới đó.

12. **Xử lý kiểu dữ liệu `discountCode` trong JSON thanh toán**: Nếu `discountCode` là `null`, không gửi hoặc chỉ chứa khoảng trắng → coi là không nhập mã (`discountCode = null`, `discount = 0`); nếu gửi kiểu không phải chuỗi (VD: số/object/mảng) → trả `400 Bad Request`. Lưu `NULL` vào cột `discount_code` khi không dùng mã để đồng bộ với dữ liệu mẫu `init.sql`.
13. **Lưu vết hoàn tiền `order_refund_history`**: Chỉ ghi bản ghi vào `order_refund_history` khi huỷ đơn `PAID` của sự kiện đổi giờ (`rescheduled = 1`), nhằm tách bạch lịch sử hoàn tiền với huỷ đơn `PENDING` chưa thu tiền.

---

## 10. Bảng tổng hợp các trường hợp lỗi và mã HTTP

| Trường hợp lỗi | Mã HTTP | Phản hồi mẫu |
|---|---|---|
| `page` không phải số nguyên hoặc `page < 1` | `400` | `{"error": "page must be at least 1"}` |
| `size` không phải số nguyên hoặc ngoài `1..50` | `400` | `{"error": "size must be between 1 and 50"}` |
| `status` khác `PENDING`, `PAID`, `CANCELLED` | `400` | `{"error": "Invalid status filter"}` |
| `ticketType` khác `STANDARD`, `VIP` | `400` | `{"error": "ticketType must be STANDARD or VIP"}` |
| `id` trên đường dẫn không phải số nguyên hợp lệ | `400` | `{"error": "Invalid parameter: id"}` |
| Dữ liệu tạo đơn thiếu/sai (`customerName`, `eventId`, `ticketType`, `quantity`, JSON lỗi) | `400` | `{"error": "..."}` |
| Không tìm thấy `Event` hoặc `TicketOrder` theo `id` | `404` | `{"error": "Order not found"}` / `{"error": "Event not found"}` |
| Tạo đơn cho sự kiện đã qua (`eventDate < TODAY`) | `409` | `{"error": "The event is already over"}` |
| Tạo đơn vượt sức chứa loại vé tương ứng | `409` | `{"error": "Not enough STANDARD seats left for this event"}` |
| Huỷ đơn không ở trạng thái `PENDING` (hoặc đã `CANCELLED` / `PAID` không đổi giờ) | `409` | `{"error": "Order is already cancelled"}` / `{"error": "PAID orders can only be cancelled when the event is rescheduled"}` |
| Huỷ đơn khi `eventDate - TODAY < 3` ngày | `409` | `{"error": "Orders can only be cancelled at least 3 days before the event"}` |
| `addedTickets` thiếu, `<= 0`, `> 6`, số thập phân hoặc không phải số nguyên | `400` | `{"error": "addedTickets must be a whole number from 1 to 6"}` |
| Thêm vé cho đơn không ở trạng thái `PENDING` (`PAID` / `CANCELLED`) | `409` | `{"error": "Only PENDING orders can add tickets"}` |
| Thêm vé khi `eventDate <= TODAY` | `409` | `{"error": "Cannot add tickets on or after the event date"}` |
| Thêm vé khi `addCount >= 2` | `409` | `{"error": "Tickets can be added at most 2 times per order"}` |
| Thêm vé vượt sức chứa còn lại của sự kiện & loại vé | `409` | `{"error": "Not enough VIP seats left for this event"}` |
| Thanh toán đơn không ở trạng thái `PENDING` (`PAID`/`CANCELLED`) | `409` | `{"error": "Only PENDING orders can be paid"}` |
| Thanh toán cho sự kiện đã qua (`eventDate < TODAY`) | `409` | `{"error": "Cannot pay for a past event"}` |
| Mã giảm giá khác `"TIX10"` (kể cả `"tix10"`) hoặc dùng `"TIX10"` khi `quantity < 2` | `400` | `{"error": "Invalid discount code"}` / `{"error": "TIX10 requires at least 2 tickets"}` |
| Huỷ đơn `PAID` của sự kiện không đổi giờ (`rescheduled = 0`) | `409` | `{"error": "PAID orders can only be cancelled when the event is rescheduled"}` |
| Báo cáo thiếu `from`/`to`, sai `YYYY-MM-DD`, ngày không tồn tại hoặc `from > to` | `400` | `{"error": "..."}` |
