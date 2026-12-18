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
