# Kế hoạch kiểm thử (Test Plan) – EventTix Orders (Task 1)

Tài liệu quy định các kịch bản kiểm thử API, giao diện Frontend và dữ liệu MySQL sau khi nạp lại `database/init.sql` (với `EVENTTIX_TODAY=2026-12-19`, 6 sự kiện, 22 đơn mẫu).

---

## Quy trình chuẩn bị trước khi kiểm thử thực tế

1. Dừng Backend đang chạy (nếu có).
2. Nạp lại database sạch:
   ```powershell
   Get-Content eventtix-orders\database\init.sql -Raw | mysql -u root -p123456
   ```
3. Khởi động Backend từ `eventtix-orders/backend/` (`.\gradlew.bat bootRun`), xác nhận `GET /api/health` trả `{"ok": true, "today": "2026-12-19"}`.
4. Khởi động Frontend từ `eventtix-orders/frontend/` (`npm run dev`), truy cập `http://localhost:5173`.

---

## 1. Kiểm thử API – Ca thành công (Happy Path)

| Mã TC | Chức năng | Đầu vào / Request | Kết quả mong đợi |
|---|---|---|---|
| TC-API-01 | Phân trang trang cuối có lẻ | `GET /api/orders?page=5&size=5` | HTTP `200`; `page=5`, `size=5`, `totalItems=22`, `totalPages=5`; `orders` có 2 phần tử (`id=21`, `id=22`). |
| TC-API-02 | Phân trang size mặc định | `GET /api/orders?page=3&size=10` | HTTP `200`; `totalItems=22`, `totalPages=3`; `orders` có 2 phần tử (`id=21`, `id=22`). |
| TC-API-03 | Phân trang không trùng/sót | Gọi lần lượt `page=1..5` với `size=5` | Tổng hợp đủ 22 `id` duy nhất từ `1` đến `22`, tăng dần không trùng và không sót. |
| TC-API-04 | Lọc theo `ticketType` | `GET /api/orders?ticketType=VIP&page=1&size=5` | HTTP `200`; mọi phần tử trong `orders` có `ticketType="VIP"`; `totalItems` và `totalPages` tính đúng trên tập đơn VIP (9 đơn → `totalPages=2`). |
| TC-API-05 | Kết hợp `status` + `ticketType` | `GET /api/orders?status=PENDING&ticketType=STANDARD&page=1&size=5` | HTTP `200`; mọi phần tử có `status="PENDING"` và `ticketType="STANDARD"`; `totalItems=7`, `totalPages=2`. |
| TC-API-06 | Huỷ đơn hợp lệ (>= 3 ngày) | `POST /api/orders/1/cancel` (Event 1 ngày `2026-12-22`, `TODAY=2026-12-19`, chênh 3 ngày, `PENDING`) | HTTP `200`; `order.id=1`, `order.status="CANCELLED"`. |
| TC-API-07 | Giải phóng chỗ sau khi huỷ | Sau TC-API-06 (Event 1 `STANDARD` từ 7/20 xuống 3/20), tạo đơn mới cho Event 1 `STANDARD` 4 vé và kiểm tra sức chứa tối đa | Tạo đơn thành công (`201 Created`) với các đơn lấp đầy sức chứa mà trước đó sẽ bị thiếu chỗ. |
| TC-API-08 | Tạo đơn và xem sự kiện hiện có | `GET /api/events` và `POST /api/orders` hợp lệ cho Event 5 `VIP` (đang giữ 5/6) với `quantity=1` | `GET /api/events` trả 6 sự kiện; `POST /api/orders` trả `201 Created`, `ticketAmount=1200000`, `status="PENDING"`. |

---

## 2. Kiểm thử API – Ca thất bại (Error Cases)

| Mã TC | Chức năng | Đầu vào / Request | Kết quả mong đợi |
|---|---|---|---|
| TC-ERR-01 | `page < 1` (`page=0`) | `GET /api/orders?page=0&size=5` | HTTP `400`; JSON `{"error": "..."}`. |
| TC-ERR-02 | `page` âm (`page=-2`) | `GET /api/orders?page=-2` | HTTP `400`; JSON `{"error": "..."}`. |
| TC-ERR-03 | `page` không phải số nguyên | `GET /api/orders?page=abc` và `?page=1.5` | HTTP `400`; JSON `{"error": "..."}`. |
| TC-ERR-04 | `size` nhỏ hơn 1 (`size=0`) | `GET /api/orders?size=0` | HTTP `400`; JSON `{"error": "..."}`. |
| TC-ERR-05 | `size` lớn hơn 50 (`size=51`) | `GET /api/orders?size=51` | HTTP `400`; JSON `{"error": "..."}`. |
| TC-ERR-06 | `size` không phải số nguyên | `GET /api/orders?size=ten` | HTTP `400`; JSON `{"error": "..."}`. |
| TC-ERR-07 | `ticketType` không hợp lệ | `GET /api/orders?ticketType=GOLD` và `?ticketType=vip` | HTTP `400`; JSON `{"error": "ticketType must be STANDARD or VIP"}`. |
| TC-ERR-08 | `status` không hợp lệ | `GET /api/orders?status=DONE` | HTTP `400`; JSON `{"error": "Invalid status filter"}`. |
| TC-ERR-09 | Huỷ đơn không tồn tại | `POST /api/orders/999/cancel` | HTTP `404`; JSON `{"error": "Order not found"}`. |
| TC-ERR-10 | Huỷ đơn `id` sai định dạng | `POST /api/orders/abc/cancel` | HTTP `400`; JSON `{"error": "..."}`. |
| TC-ERR-11 | Huỷ đơn đã `PAID` | `POST /api/orders/3/cancel` (đơn #3 `PAID`) | HTTP `409`; JSON `{"error": "Only PENDING orders can be cancelled"}`. |
| TC-ERR-12 | Huỷ đơn đã `CANCELLED` | `POST /api/orders/12/cancel` (đơn #12 `CANCELLED`) | HTTP `409`; JSON `{"error": "Only PENDING orders can be cancelled"}`. |
| TC-ERR-13 | Huỷ đơn còn dưới 3 ngày | `POST /api/orders/5/cancel` (Event 4 ngày `2026-12-21`, chênh 2 ngày) | HTTP `409`; JSON `{"error": "..."}`. |
| TC-ERR-14 | Huỷ đơn sự kiện diễn ra hôm nay | `POST /api/orders/13/cancel` (Event 3 ngày `2026-12-19`, chênh 0 ngày) | HTTP `409`; JSON `{"error": "..."}`. |
| TC-ERR-15 | Huỷ đơn sự kiện đã qua | `POST /api/orders/11/cancel` (Event 6 ngày `2026-12-17`, chênh -2 ngày) | HTTP `409`; JSON `{"error": "..."}`. |
| TC-ERR-16 | Tạo đơn vượt sức chứa | `POST /api/orders` Event 1 `VIP` `quantity=5` (đang giữ 2/6, còn 4) | HTTP `409`; JSON `{"error": "Not enough VIP seats left for this event"}`. |

---

## 3. Kiểm thử trường hợp biên & Đồng thời (Edge Cases & Concurrency)

| Mã TC | Tình huống biên | Đầu vào / Thao tác | Kết quả mong đợi |
|---|---|---|---|
| TC-EDGE-01 | `page > totalPages` | `GET /api/orders?page=10&size=5` (khi `totalPages=5`) | HTTP `200`; `orders: []`, `page=10`, `totalItems=22`, `totalPages=5`. |
| TC-EDGE-02 | Bộ lọc cho 0 kết quả | `GET /api/orders?status=CANCELLED&ticketType=VIP&page=1&size=10` (chỉ có đơn #18) vs `status=CANCELLED` với tổ hợp rỗng (sau khi huỷ/hoặc dùng DB trống 0 đơn) hoặc lọc `page=2` khi chỉ có 1 đơn | Nếu `totalItems=0`: `totalPages=0`, `orders=[]`, HTTP `200`. Nếu `totalItems=1`, `page=2`: `totalPages=1`, `orders=[]`, HTTP `200`. |
| TC-EDGE-03 | Biên `size=1` và `size=50` | `GET /api/orders?page=1&size=1` và `?page=1&size=50` | Cả hai trả HTTP `200`; `size=1` → `totalPages=22`; `size=50` → `totalPages=1`, `orders` đủ 22 phần tử. |
| TC-EDGE-04 | Biên huỷ đúng 3 ngày vs 2 ngày | Event 1 (`2026-12-22`, đúng 3 ngày) vs Event 4 (`2026-12-21`, 2 ngày) | Đúng 3 ngày (`#1`) → `200 CANCELLED`; 2 ngày (`#5`) → `409 Conflict`. |
| TC-EDGE-05 | Số trang cực lớn | `GET /api/orders?page=9999999999&size=10` | Không tràn số/không `500`, trả HTTP `200` với `orders: []`. |
| TC-CONC-01 | Hai nhân viên tạo đơn đồng thời cho chỗ cuối | Event 5 `VIP` (sức chứa 6, đang giữ 5, còn 1 chỗ): gửi 2 request `POST /api/orders` song song cùng `quantity=1` | Đúng 1 request trả `201 Created`, 1 request trả `409 Conflict`; tổng `quantity` giữ chỗ không bao giờ vượt 6. |

---

## 4. Kiểm thử giao diện Frontend (React `http://localhost:5173`)

| Mã TC | Kịch bản thao tác trên trình duyệt | Kết quả mong đợi |
|---|---|---|
| TC-UI-01 | Tải trang lần đầu | Hiển thị `Ngày hệ thống: 2026-12-19`, bảng đơn trang `1/3 · 22 đơn`, nút `Trang trước` bị disable. |
| TC-UI-02 | Chọn `Số đơn mỗi trang = 5` và bấm `Trang sau` tới trang 5 | Hiển thị `Trang 5/5 · 22 đơn`, bảng hiển thị 2 đơn #21 và #22, nút `Trang sau` bị disable. |
| TC-UI-03 | Chọn lọc `Loại vé = VIP` | Danh sách tải lại chỉ gồm đơn VIP, quay về trang 1, phân trang hiển thị `Trang 1/1 · 9 đơn` (khi `size=10`). |
| TC-UI-04 | Kết hợp `Trạng thái = Chờ thanh toán` + `Loại vé = STANDARD` + `size = 5` | Hiển thị `Trang 1/2 · 7 đơn`; sang trang 2 hiển thị 2 đơn cuối cùng (#19, #20) của tập lọc. |
| TC-UI-05 | Kiểm tra hiển thị nút `Huỷ` | Đơn #1 (`PENDING`, `2026-12-22`) có nút `Huỷ`; đơn #3 (`PAID`), #12 (`CANCELLED`), #5 (`PENDING`, `2026-12-21`), #13 (`PENDING`, `2026-12-19`) **không** hiển thị nút `Huỷ`. |
| TC-UI-06 | Xác nhận và huỷ đơn #1 | Bấm `Huỷ` ở đơn #1 → hiện hộp thoại xác nhận; bấm Hủy bỏ (Cancel) → không đổi trạng thái; bấm lại và Đồng ý (OK) → hiện banner xanh `Đã huỷ đơn #1`, trạng thái đơn #1 đổi thành `Đã huỷ`, nút `Huỷ` biến mất. |
| TC-UI-07 | Tạo đơn mới từ form | Chọn sự kiện còn chỗ, nhập tên khách, chọn loại vé & số vé, bấm `Tạo đơn` → hiện banner xanh `Đã tạo đơn #<id>`, bảng tự cập nhật đơn mới. |

---

## 5. Kiểm thử dữ liệu MySQL

Sau khi thực hiện các ca tạo đơn và huỷ đơn, truy vấn trực tiếp MySQL để đối chiếu:

1. **Không xoá bản ghi khi huỷ**:
   ```sql
   SELECT id, event_id, ticket_type, quantity, status FROM ticket_orders WHERE id IN (1, 2, 5, 12);
   ```
   - Xác nhận bản ghi `id=1` vẫn tồn tại trong `ticket_orders`, `status = 'CANCELLED'`, các cột `quantity`, `ticket_amount`, `added_fee` không bị sửa sai.
2. **Sức chứa tính đúng và không vượt giới hạn**:
   ```sql
   SELECT e.id, e.name, o.ticket_type,
          SUM(CASE WHEN o.status IN ('PENDING', 'PAID') THEN o.quantity ELSE 0 END) AS held_qty,
          CASE WHEN o.ticket_type = 'VIP' THEN e.vip_capacity ELSE e.standard_capacity END AS max_cap
   FROM events e
   JOIN ticket_orders o ON e.id = o.event_id
   GROUP BY e.id, e.name, o.ticket_type, e.vip_capacity, e.standard_capacity;
   ```
   - Mọi dòng đều thoả mãn `held_qty <= max_cap`.
   - Sau khi chạy test đồng thời TC-CONC-01 cho Event 5 `VIP`, `held_qty` đúng bằng `6` (`<= 6`).
3. **Không sửa `events.rescheduled`**:
   ```sql
   SELECT id, name, rescheduled FROM events ORDER BY id;
   ```
   - Giá trị `rescheduled` khớp hoàn toàn với `database/init.sql`.

---

## 6. Kế hoạch kiểm thử Task 4.2 – Thêm vé có tính phí và lưu lịch sử (45 Test Cases: Nhóm A–H)

### Nhóm A – Kiểm tra trạng thái đơn
| Mã TC | Kịch bản | Đầu vào | Kết quả mong đợi |
|---|---|---|---|
| TC-42-01 | Thêm vé vào đơn `PENDING` đủ điều kiện | `POST /api/orders/7/add-tickets` `{"addedTickets": 4}` (Event 5 `2026-12-31`, `addCount=0`, STANDARD held 9/25) | HTTP `200`, `order.quantity=10`, `addCount=1`, `fee=1850000`, `addedFee=1850000`. |
| TC-42-02 | Thêm vé vào đơn `PAID` | `POST /api/orders/3/add-tickets` `{"addedTickets": 1}` | HTTP `409`, `{"error": "..."}`. |
| TC-42-03 | Thêm vé vào đơn `CANCELLED` | `POST /api/orders/12/add-tickets` `{"addedTickets": 1}` | HTTP `409`, `{"error": "..."}`. |
| TC-42-04 | Thêm vé vào đơn không tồn tại | `POST /api/orders/999/add-tickets` `{"addedTickets": 1}` | HTTP `404`, `{"error": "Order not found"}`. |

### Nhóm B – Kiểm tra tham số `addedTickets`
| Mã TC | Kịch bản | Đầu vào | Kết quả mong đợi |
|---|---|---|---|
| TC-42-05 | Thiếu `addedTickets` | `{}` hoặc body rỗng | HTTP `400`. |
| TC-42-06 | `addedTickets = 0` | `{"addedTickets": 0}` | HTTP `400`. |
| TC-42-07 | `addedTickets = -1` | `{"addedTickets": -1}` | HTTP `400`. |
| TC-42-08 | `addedTickets = 7` | `{"addedTickets": 7}` | HTTP `400`. |
| TC-42-09 | Biên dưới `addedTickets = 1` | `{"addedTickets": 1}` trên đơn `PENDING` hợp lệ | HTTP `200`. |
| TC-42-10 | Biên trên `addedTickets = 6` | `{"addedTickets": 6}` trên đơn `PENDING` đủ sức chứa (VD: đơn #7: `6 + 6 = 12 <= 25`) | HTTP `200`, `newQuantity=12` (không bị chặn ở 6). |
| TC-42-11 | Số thập phân / chuỗi | `{"addedTickets": 1.5}`, `{"addedTickets": "abc"}` | HTTP `400` (không tự làm tròn `1.5` thành `1`). |

### Nhóm C – Kiểm tra ngày sự kiện (`TODAY = 2026-12-19`)
| Mã TC | Kịch bản | Đầu vào | Kết quả mong đợi |
|---|---|---|---|
| TC-42-12 | Sự kiện diễn ra hôm nay (`eventDate = TODAY`) | `POST /api/orders/13/add-tickets` `{"addedTickets": 1}` (Event 3 ngày `2026-12-19`) | HTTP `409`. |
| TC-42-13 | Sự kiện đã qua (`eventDate < TODAY`) | `POST /api/orders/11/add-tickets` `{"addedTickets": 1}` (Event 6 ngày `2026-12-17`) | HTTP `409`. |
| TC-42-14 | Sự kiện tương lai (`eventDate > TODAY`) | `POST /api/orders/5/add-tickets` `{"addedTickets": 1}` (Event 4 ngày `2026-12-21`) | HTTP `200`. |

### Nhóm D – Kiểm tra giới hạn số lần thêm (`addCount <= 2`)
| Mã TC | Kịch bản | Đầu vào | Kết quả mong đợi |
|---|---|---|---|
| TC-42-15 | Đơn chưa thêm lần nào (`addCount = 0`) | Đơn #7 thêm lần 1 (`addedTickets=2`) | HTTP `200`, `addCount=1`. |
| TC-42-16 | Đơn đã thêm 1 lần (`addCount = 1`) | Đơn #7 thêm tiếp lần 2 (`addedTickets=1`) hoặc đơn #20 (`addCount=1`) | HTTP `200`, `addCount=2`. |
| TC-42-17 | Đơn đã thêm 2 lần (`addCount = 2`) | Đơn #9 (`addCount=2`) hoặc đơn #7 sau 2 lần thêm | HTTP `409`. |
| TC-42-18 | Lần thêm thất bại không tăng `addCount` | Gọi thêm vé thất bại (vượt sức chứa / sai input) trên đơn `addCount=0` | `addCount` giữ nguyên `0`. |

### Nhóm E – Kiểm tra sức chứa & Độc lập loại vé
| Mã TC | Kịch bản | Đầu vào | Kết quả mong đợi |
|---|---|---|---|
| TC-42-19 | Thêm vé khi còn dư sức chứa | Event 5 `STANDARD` giữ `9/25`, đơn #7 thêm `4` | HTTP `200`, tổng giữ `13/25`. |
| TC-42-20 | Thêm vé chạm đúng sức chứa tối đa | Event 5 `VIP` (cap `6`, #8 giữ `3`, #14 giữ `2`, tổng `5`): `#8` thêm `1` | HTTP `200`, `quantity=4`, tổng giữ `6/6`. |
| TC-42-21 | Thêm vé vượt sức chứa | Trên dữ liệu sạch Event 5 `VIP` giữ `5/6`: `#8` thêm `2` | HTTP `409`. |
| TC-42-22..25 | Bảo toàn trạng thái khi `409` vượt sức chứa | Sau TC-42-21 trên `#8` | `quantity` vẫn `3`, `addedFee` vẫn `0`, `addCount` vẫn `0`, không có dòng lịch sử mới. |
| TC-42-26 | `STANDARD` và `VIP` độc lập | Event 5 `VIP` đầy `6/6`, đơn #7 (`STANDARD`) của Event 5 thêm `2` | HTTP `200` (`STANDARD` không bị ảnh hưởng bởi `VIP` đầy). |
| TC-42-27 | Đơn `CANCELLED` không giữ chỗ | Event 5 `STANDARD` có đơn #12 `CANCELLED` (4 vé), Event 2 `VIP` có đơn #18 `CANCELLED` (1 vé) → tổng giữ Event 2 `VIP` là `3/5` (đơn #4), thêm `2` vào #4 | HTTP `200` (tổng giữ `5/5`, không tính #18 `CANCELLED`). |

### Nhóm F – Kiểm tra tính phí & Làm tròn
| Mã TC | Kịch bản | Đầu vào | Kết quả mong đợi |
|---|---|---|---|
| TC-42-28 | Thêm `1` vé | `ticketPrice=500000`, `addedTickets=1` | `fee = 500000`. |
| TC-42-29 | Thêm `2` vé | `ticketPrice=500000`, `addedTickets=2` | `fee = 1000000`. |
| TC-42-30 | Thêm `3` vé | `ticketPrice=500000`, `addedTickets=3` | `fee = 2*500000 + 425000 = 1425000`. |
| TC-42-31 | Thêm `4` vé | `ticketPrice=500000`, `addedTickets=4` | `fee = 2*500000 + 2*425000 = 1850000`. |
| TC-42-32 | Áp dụng cho cả `STANDARD` và `VIP` | Đơn `VIP` giá `900000` (#4) thêm `2` → `1800000`; đơn `VIP` giá `450000` (#10 không hợp lệ vì PAID; test unit với `VIP` `350000` thêm `3` → `700000 + 297500 = 997500`) | Khớp công thức theo `priceFor(ticketType)`. |
| TC-42-33 | Làm tròn khi giá không chia hết cho `100` | Unit test giá `105` VND, `addedTickets=4` (`floor(105 * 0.85) = floor(89.25) = 89`) | `fee = 2*105 + 2*89 = 388` VND. |

### Nhóm G – Kiểm tra lịch sử trong MySQL & Giao diện
| Mã TC | Kịch bản | Kết quả mong đợi |
|---|---|---|
| TC-42-34..39 | Thêm vé thành công lần 1 trên #7 (`6` → `10`, `+4`, `fee=1850000`, `TODAY=2026-12-19`) | Tạo đúng `1` dòng trong `order_ticket_addition_history` với `order_id=7, previous_quantity=6, new_quantity=10, added_tickets=4, fee=1850000, added_date='2026-12-19'`. |
| TC-42-40 | Thêm lần 2 trên #7 (`10` → `12`, `+2`, `fee=1000000`) | Tạo bản ghi thứ `2`; `GET /api/orders/7/ticket-addition-history` trả 2 bản ghi theo thứ tự cũ → mới (`id ASC`). |
| TC-42-41 | Thêm thất bại (`400`/`409`) | Số dòng trong `order_ticket_addition_history` không tăng. |
| TC-42-42 | Tải lại trang / đóng mở lại lịch sử | Lịch sử hiển thị đầy đủ lấy từ MySQL qua API (không mất sau reload `F5`). |

### Nhóm H – Kiểm tra Transaction & Đồng thời
| Mã TC | Kịch bản | Kết quả mong đợi |
|---|---|---|
| TC-42-43 | Lỗi khi lưu `order_ticket_addition_history` (test rollback) | `ticket_orders` rollback hoàn toàn: `quantity`, `add_count`, `added_fee` không bị cập nhật dở dang. |
| TC-42-44 | Hai request thêm vé song song tranh chỗ cuối | Event 5 `VIP` (giữ `5/6`), gửi 2 request song song thêm `1` vé (hoặc 1 tạo đơn + 1 thêm vé) → đúng `1` thành công `200/201`, `1` thất bại `409`, tổng giữ `<= 6`. |
| TC-42-45 | Đối chiếu toàn vẹn MySQL | `SUM(added_tickets)` & `SUM(fee)` trong lịch sử (với các đơn khởi tạo `add_count=0`) khớp với chênh lệch `quantity`, `add_count`, `added_fee` trên `ticket_orders`. |

---

## 7. Kế hoạch kiểm thử Task 4.3 – Thanh toán, Hoàn tiền & Báo cáo bán vé (56 Test Cases: Nhóm A–E)

### Nhóm A – Thanh toán (`POST /api/orders/{orderId}/pay`)
| Mã TC | Kịch bản | Đầu vào / Điều kiện | Kết quả mong đợi |
|---|---|---|---|
| TC-43-01 | `PENDING`, không có mã | Đơn `#2` (`PENDING`, Event 1 `2026-12-22`), `{}` | HTTP `200`, `status=PAID`, `discount=0`, `finalAmount=1400000`, `paidDate=2026-12-19`. |
| TC-43-02 | `PENDING`, mã `TIX10`, `quantity >= 2` | Đơn `#20` (`ticketAmount=400000`, `addedFee=400000`, `subtotal=800000`, `qty=4`), `{"discountCode":"TIX10"}` | HTTP `200`, `discount=80000`, `finalAmount=720000`, `discountCode="TIX10"`, `paidDate=2026-12-19`. |
| TC-43-03 | `PENDING`, `TIX10`, `quantity = 1` | Đơn tạo mới `qty=1` (hoặc `#13` Event 3 `2026-12-19` `qty=1`), `{"discountCode":"TIX10"}` | HTTP `400`. |
| TC-43-04 | `PENDING`, mã khác `TIX10` | `{"discountCode":"VIP20"}` | HTTP `400`. |
| TC-43-05 | `PENDING`, mã `tix10` / `Tix10` (sai hoa thường) | `{"discountCode":"tix10"}` và `{"discountCode":"Tix10"}` | HTTP `400`. |
| TC-43-06 | Đơn `PAID` thanh toán lần hai | `POST /api/orders/3/pay` `{}` | HTTP `409`. |
| TC-43-07 | Đơn `CANCELLED` thanh toán | `POST /api/orders/12/pay` `{}` | HTTP `409`. |
| TC-43-08 | Đơn không tồn tại | `POST /api/orders/999/pay` `{}` | HTTP `404`. |
| TC-43-09 | `eventDate < TODAY` | `POST /api/orders/11/pay` (Event 6 `2026-12-17`) `{}` | HTTP `409`. |
| TC-43-10 | `eventDate = TODAY` | `POST /api/orders/13/pay` (Event 3 `2026-12-19`) `{}` | HTTP `200`, `status=PAID`, `paidDate=2026-12-19`. |
| TC-43-11 | `discountCode` rỗng / khoảng trắng | `{"discountCode":""}` và `{"discountCode":"   "}` | HTTP `200`, `discount=0`, `discountCode=null`. |
| TC-43-12 | Không gửi `discountCode` / body rỗng | `{}` hoặc không gửi field | HTTP `200`, `discount=0`, `discountCode=null`. |
| TC-43-13 | Trần giảm giá tối đa `150.000` | Đơn `#7` (`subtotal=3000000`, `qty=6`), `{"discountCode":"TIX10"}` | HTTP `200`, `discount=150000`, `finalAmount=2850000`. |
| TC-43-14 | Kiểm tra `finalAmount` sau thêm vé | Đơn có `ticketAmount + addedFee` bất kỳ + mã `TIX10` | `finalAmount = (ticketAmount + addedFee) - discount`. |
| TC-43-15 | Kiểm tra `paid_date = TODAY` | Đơn hợp lệ bất kỳ | `paidDate = 2026-12-19` khớp `.env`. |

### Nhóm B – Huỷ đơn và Hoàn tiền (`POST /api/orders/{id}/cancel`)
| Mã TC | Kịch bản | Đầu vào / Điều kiện | Kết quả mong đợi |
|---|---|---|---|
| TC-43-16 | `PENDING` đủ điều kiện (`>= 3` ngày) | `POST /api/orders/1/cancel` (Event 1 `2026-12-22`) | HTTP `200`, `status=CANCELLED`, `refundAmount=0`, `refundedDate=null`. |
| TC-43-17 | `PAID`, `rescheduled = 0` | `POST /api/orders/14/cancel` (Event 5 `2026-12-31`, `rescheduled=0`) | HTTP `409`. |
| TC-43-18 | `PAID`, `rescheduled = 1`, `>= 3` ngày (và biên đúng 3 ngày) | `POST /api/orders/3/cancel` (Event 2 `2026-12-26`, `rescheduled=1`, `finalAmount=800000`); unit test biên đúng 3 ngày (`2026-12-22`) | HTTP `200`, `status=CANCELLED`, `refundAmount=finalAmount`, `refundedDate=2026-12-19`. |
| TC-43-19 | `PAID`, `rescheduled = 1`, dưới 3 ngày | Unit test `eventDate = 2026-12-21` (`TODAY=2026-12-19`), `PAID`, `rescheduled=1` | HTTP `409`. |
| TC-43-20 | `PAID`, `rescheduled = 1`, đã qua ngày sự kiện | Unit test `eventDate = 2026-12-18`, `PAID`, `rescheduled=1` | HTTP `409`. |
| TC-43-21 | `CANCELLED` huỷ lại | `POST /api/orders/12/cancel` | HTTP `409`. |
| TC-43-22 | `refundAmount = finalAmount` (đơn có `TIX10`) | Tạo/thanh toán đơn Event 2 (`rescheduled=1`) với `TIX10` rồi huỷ | `refundAmount` bằng đúng `finalAmount` (không phải `subtotal`). |
| TC-43-23 | `refunded_date = TODAY` | Kiểm tra DB và API sau TC-43-18 / TC-43-22 | `refunded_date = '2026-12-19'`. |
| TC-43-24 | Đơn `PAID` đã huỷ không còn giữ chỗ | Sau khi huỷ `#3` (Event 2 `STANDARD`, 2 vé), kiểm tra sức chứa giải phóng | `held_qty` giảm 2 vé, tạo đơn mới lấp đầy sức chứa thành công. |
| TC-43-25 | Lịch sử hoàn tiền `order_refund_history` | Truy vấn MySQL sau TC-43-18 | Có đúng 1 bản ghi `order_id=3`, `refund_amount=800000`, `refunded_date='2026-12-19'`. |

### Nhóm C – Báo cáo bán vé (`GET /api/reports/sales`)
| Mã TC | Kịch bản | Đầu vào | Kết quả mong đợi |
|---|---|---|---|
| TC-43-26 | Khoảng ngày hợp lệ (`init.sql` 2026-12-01..2026-12-31) | `from=2026-12-01&to=2026-12-31` | HTTP `200`, `totalPaidOrders=8`, `discountedOrders=4`, `discountUsageRate=50`, `totalRevenue=9385000`. |
| TC-43-27 | Thiếu `from` | `?to=2026-12-31` | HTTP `400`. |
| TC-43-28 | Thiếu `to` | `?from=2026-12-01` | HTTP `400`. |
| TC-43-29 | `from > to` | `?from=2026-12-20&to=2026-12-10` | HTTP `400`. |
| TC-43-30 | Ngày sai định dạng | `?from=19-12-2026&to=2026-12-31` | HTTP `400`. |
| TC-43-31 | Ngày không tồn tại | `?from=2026-02-30&to=2026-12-31` | HTTP `400`. |
| TC-43-32..35 | Chỉ tính `PAID` trong `[from, to]` | Lọc `?from=2026-12-15&to=2026-12-18` (gồm #3, #14, #15, #21); sau khi huỷ `#3` thì `#3` không còn tính | Không tính `PENDING`, không tính `CANCELLED`, không lấy đơn ngoài khoảng. |
| TC-43-36..38 | Làm tròn `discountUsageRate` (2/3 → 67%) | Thanh toán thêm đơn để có 2/3 dùng mã trong khoảng ngày (hoặc unit test `2/3`) | `discountUsageRate = 67`. |
| TC-43-39 | Không có đơn trong khoảng ngày | `?from=2026-01-01&to=2026-01-31` | HTTP `200`, `totalPaidOrders=0`, `discountedOrders=0`, `discountUsageRate=0`, `totalRevenue=0`. |
| TC-43-40 | `totalRevenue` bằng tổng `finalAmount` | Đối chiếu tổng `finalAmount` trong MySQL | Khớp chính xác `totalRevenue`. |

### Nhóm D – Frontend (`http://localhost:5173`)
| Mã TC | Kịch bản | Kết quả mong đợi |
|---|---|---|
| TC-43-41..45 | Mở modal thanh toán, nhập `TIX10` / không mã, hiển thị kết quả hoặc lỗi | Chỉ đơn `PENDING` có nút `Thanh toán`; hiển thị đúng `ticketAmount`, `addedFee`, `subtotal`, dự kiến giảm giá & `finalAmount`; cập nhật trạng thái/số tiền khi thành công; giữ nguyên `PENDING` nếu API lỗi. |
| TC-43-46..47 | Huỷ đơn `PAID` thuộc sự kiện đổi giờ (`rescheduled=1`) | Chỉ hiện nút `Huỷ` cho `PAID` khi `rescheduled=1` và `>= 3` ngày; xác nhận → hiển thị `refundAmount` & `refundedDate`, đổi trạng thái `Đã huỷ`. |
| TC-43-48..50 | Khu vực Báo cáo bán vé (`from`, `to`, `Xem báo cáo`) | Chặn ngày rỗng / `from > to`, hiển thị loading khi gọi API, hiển thị lỗi API nếu có, hiển thị 4 chỉ số từ `/api/reports/sales`. |

### Nhóm E – Toàn vẹn dữ liệu & Đồng thời
| Mã TC | Kịch bản | Kết quả mong đợi |
|---|---|---|
| TC-43-51 | Thanh toán thất bại (`400`/`409`) | Trạng thái giữ nguyên `PENDING`, `paid_date = NULL`, `final_amount = 0`. |
| TC-43-52 | Hai request thanh toán đồng thời cùng 1 đơn | Gửi 2 request `POST /api/orders/2/pay` song song → đúng `1` request `200` và `1` request `409`. |
| TC-43-53 | Huỷ đơn `PAID` thất bại (`409`) | `refund_amount` giữ `0`, `refunded_date` giữ `NULL`, không ghi `order_refund_history`. |
| TC-43-54 | Không làm thay đổi dữ liệu lịch sử thêm vé Task 4.2 | Dữ liệu trong `order_ticket_addition_history` giữ nguyên sau thanh toán/huỷ/báo cáo. |
| TC-43-55..56 | Báo cáo không đếm trùng; reset `init.sql` khởi động lại hoạt động bình thường | Hibernate tự tạo lại `refunded_date`, `order_ticket_addition_history`, `order_refund_history` sau khi chạy `init.sql`. |
