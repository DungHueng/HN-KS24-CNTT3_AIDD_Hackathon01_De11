# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 11
- **Họ và tên:** Hoàng Trung Dũng
- **Lớp:** CNTT3
- **Link repository GitHub:** https://github.com/DungHueng/HN-KS24-CNTT3_AIDD_Hackathon01
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17 (Gradle toolchain / JDK 17.0.20.1; runtime OpenJDK 21.0.12.1), Node.js v26.13.1

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về hoàn vé khi sự kiện đổi giờ (mục 4.3):

```text
Các tệp tài liệu (thư mục eventtix-orders/docs/):
- eventtix-orders/docs/project-conventions.md  – Quy ước dự án: công nghệ, cấu trúc thư mục, đặt tên,
  quy tắc API, xử lý lỗi 400/404/409, phân tầng Backend/Frontend, Git, bảo mật.
- eventtix-orders/docs/business-spec.md        – Đặc tả nghiệp vụ:
    + Mục 2  : Ngày hệ thống TODAY (EVENTTIX_TODAY, SystemDateProvider).
    + Mục 4  : Bảng trạng thái PENDING / PAID / CANCELLED và thao tác hợp lệ.
    + Mục 5  : Quy tắc sức chứa (PENDING + PAID giữ chỗ) và khoá đồng thời.
    + Mục 6  : Task 4.1 – phân trang, lọc ticketType, huỷ đơn.
    + Mục 7  : Task 4.2 – thêm vé, công thức phí, bảng order_ticket_addition_history, API.
    + Mục 8  : Task 4.3 – thanh toán TIX10 (8.1), huỷ/hoàn tiền đơn PAID (8.2),
               bổ sung DB (8.3), báo cáo bán vé (8.4).
    + Mục 9  : Các quy tắc tự quyết định khi đề chưa quy định.
    + Mục 10 : Bảng tổng hợp lỗi và mã HTTP.
- eventtix-orders/docs/implementation-plan.md  – Kế hoạch triển khai Task 4.1 (1.1–1.5),
  Task 4.2 (4.2.1–4.2.4) và Task 4.3 (4.3.1–4.3.5), kèm tệp dự kiến sửa và điều kiện hoàn thành.
- eventtix-orders/docs/test-plan.md            – Kế hoạch kiểm thử: Task 4.1 (mục 1–5),
  Task 4.2 (mục 6, nhóm A–H), Task 4.3 (mục 7, nhóm A–E).

QUYẾT ĐỊNH VỀ HOÀN VÉ KHI SỰ KIỆN ĐỔI GIỜ (mục 4.3):
- Tệp   : eventtix-orders/docs/business-spec.md
- Mục   : 8.2 "Quy tắc tự quyết định: Huỷ đơn PAID khi sự kiện đổi giờ (POST /api/orders/{id}/cancel)"
          (liên quan: mục 4 – bảng trạng thái, mục 8.3 – bảng order_refund_history,
           mục 9 quy tắc 13 – chỉ ghi order_refund_history khi huỷ đơn PAID đổi giờ).
- Nội dung quyết định:
    + Cho phép huỷ đơn PAID chỉ khi sự kiện có rescheduled = 1.
    + Chỉ chấp nhận khi eventDate - TODAY >= 3 ngày (đồng bộ ngưỡng huỷ Task 4.1).
    + Hoàn 100% finalAmount (số tiền khách thực trả sau giảm giá), lưu refund_amount,
      refunded_date = TODAY và ghi 1 dòng vào order_refund_history trong cùng transaction.
    + PAID + rescheduled = 0, hoặc còn dưới 3 ngày, hoặc đơn đã CANCELLED -> 409.
    + Đơn bị huỷ chuyển CANCELLED, không còn giữ chỗ (giải phóng sức chứa).
    + Đây là nghiệp vụ ghi nhận hoàn tiền trong hệ thống, không tích hợp cổng thanh toán.
- Ca kiểm thử cho quyết định: business-spec.md mục 8.2 (5 ca) và test-plan.md mục 7 – Nhóm B
  (TC-43-16 .. TC-43-25).
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Phân trang, lọc loại vé, huỷ đơn)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: trang cuối với `size=5`, `page=0`, loại vé sai, huỷ đơn còn dưới 3 ngày, huỷ đơn không tồn tại).

> **Bối cảnh:** Dừng Backend → nạp lại `eventtix-orders/database/init.sql` (`6` sự kiện, `22` đơn mẫu, `EVENTTIX_TODAY=2026-12-19`) → khởi động Backend (`http://localhost:8080`) và kiểm tra `GET /api/health` → `{"today":"2026-12-19","ok":true}`.

```shell
# Kiểm tra phân trang, lọc loại vé, kết hợp status và huỷ đơn trên DB sạch init.sql
curl.exe -s "http://localhost:8080/api/health"
curl.exe -s "http://localhost:8080/api/orders?page=5&size=5"
curl.exe -s "http://localhost:8080/api/orders?page=0&size=5"
curl.exe -s "http://localhost:8080/api/orders?size=51"
curl.exe -s "http://localhost:8080/api/orders?ticketType=GOLD"
curl.exe -s "http://localhost:8080/api/orders?ticketType=vip"
curl.exe -s "http://localhost:8080/api/orders?ticketType=VIP&page=1&size=5"
curl.exe -s "http://localhost:8080/api/orders?status=PENDING&ticketType=STANDARD&page=1&size=5"
curl.exe -s "http://localhost:8080/api/orders?page=10&size=5"
curl.exe -s -X POST http://localhost:8080/api/orders/999/cancel
curl.exe -s -X POST http://localhost:8080/api/orders/5/cancel
curl.exe -s -X POST http://localhost:8080/api/orders/1/cancel
mysql -u root -N -B -e "USE eventtix_db; SELECT id, event_id, ticket_type, quantity, status FROM ticket_orders WHERE id=1;"
# Kiểm thử đồng thời (2 request POST /api/orders song song tranh 1 ghế VIP cuối của Event 5 đang giữ 5/6)
```

```text
HEALTH            -> HTTP 200 {"today":"2026-12-19","ok":true}
GET page=5&size=5 -> HTTP 200 {"orders":[{"id":21,...},{"id":22,...}],"page":5,"size":5,"totalItems":22,"totalPages":5}
GET page=0&size=5 -> HTTP 400 {"error":"page must be at least 1"}
GET size=51       -> HTTP 400 {"error":"size must be between 1 and 50"}
ticketType=GOLD   -> HTTP 400 {"error":"ticketType must be STANDARD or VIP"}
ticketType=vip    -> HTTP 400 {"error":"ticketType must be STANDARD or VIP"}
ticketType=VIP&page=1&size=5 -> HTTP 200 {"orders":[#2,#4,#8,#10,#13],"page":1,"size":5,"totalItems":9,"totalPages":2}
status=PENDING&ticketType=STANDARD&page=1&size=5 -> HTTP 200 {"orders":[#1,#5,#7,#9,#11],"page":1,"size":5,"totalItems":7,"totalPages":2}
GET page=10&size=5 -> HTTP 200 {"orders":[],"page":10,"size":5,"totalItems":22,"totalPages":5}

POST /orders/999/cancel -> HTTP 404 {"error":"Order not found"}
POST /orders/5/cancel   -> HTTP 409 {"error":"Orders can only be cancelled at least 3 days before the event"}   (Event 4: 2026-12-21, < 3 ngày)
POST /orders/1/cancel   -> HTTP 200 {"order":{"id":1,...,"status":"CANCELLED",...}}   (Event 1: 2026-12-22, đúng 3 ngày)
MySQL ticket_orders id=1 -> 1 | 1 | STANDARD | 4 | CANCELLED   (không DELETE bản ghi)
Đồng thời 2 POST /api/orders Event 5 VIP qty=1 (còn 1/6 chỗ) -> statuses=201,409 (không oversell)
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Thêm vé và lịch sử)

Ghi các ca: thêm 1–2 vé, thêm từ 3 vé, vượt sức chứa, vừa đủ sức chứa, thêm vé lần 3, số vé thêm sai, sự kiện diễn ra hôm nay, xem lịch sử.

> **Bối cảnh:** Dừng Backend → nạp lại sạch `init.sql` → khởi động Backend (`http://localhost:8080`) → chạy kiểm thử API + đồng thời + truy vấn MySQL trên dữ liệu sạch `init.sql`.

```shell
# Các lệnh đã chạy (PowerShell Invoke-WebRequest / curl.exe) trên dữ liệu sạch init.sql:
POST /api/orders/7/add-tickets   {}                        # thiếu addedTickets
POST /api/orders/7/add-tickets   {"addedTickets":0}        # = 0
POST /api/orders/7/add-tickets   {"addedTickets":1.5}      # số thập phân
POST /api/orders/7/add-tickets   {"addedTickets":7}        # > 6
POST /api/orders/13/add-tickets  {"addedTickets":1}        # Event 3 diễn ra hôm nay (2026-12-19)
POST /api/orders/11/add-tickets  {"addedTickets":1}        # Event 6 đã qua (2026-12-17)
POST /api/orders/3/add-tickets   {"addedTickets":1}        # đơn PAID
POST /api/orders/9/add-tickets   {"addedTickets":1}        # đơn đã addCount=2
POST /api/orders/8/add-tickets   {"addedTickets":2}        # Event 5 VIP 5/6 -> vượt sức chứa
POST /api/orders/8/add-tickets   {"addedTickets":1}        # Event 5 VIP 5/6 -> vừa đủ 6/6
POST /api/orders/20/add-tickets  {"addedTickets":2}        # thêm 1-2 vé (Event 4 STD giá 200k)
POST /api/orders/7/add-tickets   {"addedTickets":4}        # thêm từ 3 vé (Event 5 STD giá 500k)
POST /api/orders/7/add-tickets   {"addedTickets":2}        # thêm lần 2 trên #7
POST /api/orders/7/add-tickets   {"addedTickets":1}        # thêm lần 3 trên #7
GET  /api/orders/7/ticket-addition-history
GET  /api/orders/999/ticket-addition-history
# Đồng thời: tạo #23 Event 1 VIP qty=3 (tổng #2(2)+#23(3)=5/6), bắn 2 request POST .../add-tickets {"addedTickets":1} song song trên #2 và #23
mysql -u root -N -B -e "USE eventtix_db; SELECT id, order_id, previous_quantity, new_quantity, added_tickets, fee, added_date FROM order_ticket_addition_history ORDER BY id;"
```

```text
ERR_EMPTY_BODY ({})         -> HTTP 400 {"error":"addedTickets must be a whole number from 1 to 6"}
ERR_ZERO (0)                -> HTTP 400 {"error":"addedTickets must be a whole number from 1 to 6"}
ERR_DECIMAL (1.5)           -> HTTP 400 {"error":"addedTickets must be a whole number from 1 to 6"}
ERR_GT6 (7)                 -> HTTP 400 {"error":"addedTickets must be a whole number from 1 to 6"}
ERR_TODAY_13 (2026-12-19)   -> HTTP 409 {"error":"Cannot add tickets on or after the event date"}
ERR_PAST_11 (2026-12-17)    -> HTTP 409 {"error":"Cannot add tickets on or after the event date"}
ERR_PAID_3                  -> HTTP 409 {"error":"Only PENDING orders can add tickets"}
ERR_MAXCOUNT_9 (addCount=2) -> HTTP 409 {"error":"Tickets can be added at most 2 times per order"}

ERR_OVERCAP_8 (VIP 5/6 + 2) -> HTTP 409 {"error":"Not enough VIP seats left for this event"}
EXACT_CAP_8   (VIP 5/6 + 1) -> HTTP 200 {"order":{"id":8,"quantity":4,"ticketAmount":3600000,"addCount":1,"addedFee":1200000,...},"fee":1200000,"history":[{"id":1,"orderId":8,"previousQuantity":3,"newQuantity":4,"addedTickets":1,"fee":1200000,"addedDate":"2026-12-19"}]}
ADD2_20 (thêm 2 vé)         -> HTTP 200 {"order":{"id":20,"quantity":6,"ticketAmount":400000,"addCount":2,"addedFee":800000,...},"fee":400000,"history":[{"id":2,"orderId":20,"previousQuantity":4,"newQuantity":6,"addedTickets":2,"fee":400000,"addedDate":"2026-12-19"}]}
ADD4_7  (thêm 4 vé)         -> HTTP 200 {"order":{"id":7,"quantity":10,"ticketAmount":3000000,"addCount":1,"addedFee":1850000,...},"fee":1850000,"history":[id:3, 6->10, +4, 1850000]}
ADD2_7_2ND (thêm lần 2)     -> HTTP 200 {"order":{"id":7,"quantity":12,"ticketAmount":3000000,"addCount":2,"addedFee":2850000,...},"fee":1000000,"history":[id:3, id:4 (10->12, +2, 1000000)]}
ADD1_7_3RD (thêm lần 3)     -> HTTP 409 {"error":"Tickets can be added at most 2 times per order"}

HIST_7   -> HTTP 200 {"orderId":7,"history":[{"id":3,"orderId":7,"previousQuantity":6,"newQuantity":10,"addedTickets":4,"fee":1850000,"addedDate":"2026-12-19"},{"id":4,"orderId":7,"previousQuantity":10,"newQuantity":12,"addedTickets":2,"fee":1000000,"addedDate":"2026-12-19"}]}
HIST_999 -> HTTP 404 {"error":"Order not found"}
MySQL order_ticket_addition_history:
  1 | order_id=8  | 3 -> 4  | +1 | 1200000 | 2026-12-19
  2 | order_id=20 | 4 -> 6  | +2 | 400000  | 2026-12-19
  3 | order_id=7  | 6 -> 10 | +4 | 1850000 | 2026-12-19
  4 | order_id=7  | 10 -> 12| +2 | 1000000 | 2026-12-19
Đồng thời Event 1 VIP (orderIds 2, 23 tranh 1 ghế cuối): statuses=200,409; MySQL giữ đúng 3+3=6/6 VIP.
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Thanh toán và báo cáo)

Ghi các ca: thanh toán không mã, dùng `TIX10`, giảm chạm mức tối đa, mã sai, `TIX10` cho đơn 1 vé, thanh toán đơn đã huỷ, huỷ đơn của sự kiện đổi giờ (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

> **Bối cảnh:** Dừng Backend → nạp lại sạch `init.sql` → khởi động Backend (`http://localhost:8080`) → chạy kiểm thử API + đồng thời + truy vấn MySQL trên dữ liệu sạch `init.sql`.

```shell
# Báo cáo ban đầu (init.sql) & kiểm tra tham số báo cáo sai
GET  /api/reports/sales?from=2026-12-01&to=2026-12-31
GET  /api/reports/sales?to=2026-12-31
GET  /api/reports/sales?from=2026-12-20&to=2026-12-10
GET  /api/reports/sales?from=2026-02-30&to=2026-12-31
GET  /api/reports/sales?from=2026-01-01&to=2026-01-31
# Thanh toán lỗi & thành công
POST /api/orders/13/pay   {"discountCode":"TIX10"}    # đơn 1 vé
POST /api/orders/2/pay    {"discountCode":"VIP20"}    # mã sai
POST /api/orders/2/pay    {"discountCode":"tix10"}    # sai hoa/thường
POST /api/orders/12/pay   {}                          # đơn CANCELLED
POST /api/orders/3/pay    {}                          # đơn đã PAID
POST /api/orders/11/pay   {}                          # sự kiện đã qua (2026-12-17)
POST /api/orders/999/pay  {}                          # không tồn tại
POST /api/orders/2/pay    {}                          # thanh toán không mã
POST /api/orders/20/pay   {"discountCode":"TIX10"}    # TIX10 (subtotal 800k -> giảm 80k)
POST /api/orders/7/pay    {"discountCode":"TIX10"}    # TIX10 chạm trần (subtotal 3tr -> giảm 150k)
POST /api/orders/13/pay   {}                          # sự kiện diễn ra hôm nay (2026-12-19)
# Đồng thời: bắn 2 request POST /api/orders/19/pay {} song song
# Huỷ đơn PAID sự kiện không đổi giờ vs đổi giờ
POST /api/orders/14/cancel                            # PAID, rescheduled=0
POST /api/orders/3/cancel                             # PAID, rescheduled=1, finalAmount=800k
POST /api/orders/4/pay    {"discountCode":"TIX10"}    # PAID với TIX10: finalAmount=2550000
POST /api/orders/4/cancel                             # huỷ #4 -> hoàn 2550000 (= finalAmount)
# Báo cáo sau thanh toán & huỷ
GET  /api/reports/sales?from=2026-12-19&to=2026-12-19
GET  /api/reports/sales?from=2026-12-01&to=2026-12-31
mysql -u root -N -B -e "USE eventtix_db; SELECT id, order_id, refund_amount, refunded_date, reason FROM order_refund_history ORDER BY id;"
```

```text
REPORT_INIT_DEC -> HTTP 200 {"from":"2026-12-01","to":"2026-12-31","totalPaidOrders":8,"discountedOrders":4,"discountUsageRate":50,"totalRevenue":9385000}
REPORT_NO_FROM  -> HTTP 400 {"error":"from date is required (YYYY-MM-DD)"}
REPORT_FROM_GT_TO -> HTTP 400 {"error":"from date must not be after to date"}
REPORT_FEB30    -> HTTP 400 {"error":"from must be a valid date in YYYY-MM-DD format"}
REPORT_EMPTY_JAN -> HTTP 200 {"from":"2026-01-01","to":"2026-01-31","totalPaidOrders":0,"discountedOrders":0,"discountUsageRate":0,"totalRevenue":0}

PAY_ERR_TIX10_QTY1_13 -> HTTP 400 {"error":"TIX10 requires at least 2 tickets"}
PAY_ERR_BADCODE_2     -> HTTP 400 {"error":"Invalid discount code"}
PAY_ERR_LOWER_2       -> HTTP 400 {"error":"Invalid discount code"}
PAY_ERR_CANCELLED_12  -> HTTP 409 {"error":"Only PENDING orders can be paid"}
PAY_ERR_PAID_3        -> HTTP 409 {"error":"Only PENDING orders can be paid"}
PAY_ERR_PAST_11       -> HTTP 409 {"error":"Cannot pay for a past event"}
PAY_ERR_404           -> HTTP 404 {"error":"Order not found"}

PAY_OK_NOCODE_2 -> HTTP 200 {"order":{"id":2,"status":"PAID",...},"subtotal":1400000,"discountCode":null,"discount":0,"finalAmount":1400000,"paidDate":"2026-12-19"}
PAY_OK_TIX10_20 -> HTTP 200 {"order":{"id":20,"status":"PAID",...},"ticketAmount":400000,"addedFee":400000,"subtotal":800000,"discountCode":"TIX10","discount":80000,"finalAmount":720000,"paidDate":"2026-12-19"}
PAY_OK_CAP_7    -> HTTP 200 {"order":{"id":7,"status":"PAID",...},"subtotal":3000000,"discountCode":"TIX10","discount":150000,"finalAmount":2850000,"paidDate":"2026-12-19"}
PAY_OK_TODAY_13 -> HTTP 200 {"order":{"id":13,"status":"PAID",...},"subtotal":350000,"discount":0,"finalAmount":350000,"paidDate":"2026-12-19"}
Đồng thời 2 POST /orders/19/pay -> statuses=200,409 (chống thanh toán trùng)

CANCEL_PAID_NONRESCHED_14 -> HTTP 409 {"error":"PAID orders can only be cancelled when the event is rescheduled"}
CANCEL_PAID_RESCHED_3     -> HTTP 200 {"order":{"id":3,"status":"CANCELLED","finalAmount":800000,"refundAmount":800000,"refundedDate":"2026-12-19",...}}
PAY_4_TIX10               -> HTTP 200 {"subtotal":2700000,"discount":150000,"finalAmount":2550000,"paidDate":"2026-12-19"}
CANCEL_PAID_RESCHED_4     -> HTTP 200 {"order":{"id":4,"status":"CANCELLED","finalAmount":2550000,"refundAmount":2550000,"refundedDate":"2026-12-19",...}}

REPORT_TODAY_19  -> HTTP 200 {"from":"2026-12-19","to":"2026-12-19","totalPaidOrders":5,"discountedOrders":2,"discountUsageRate":40,"totalRevenue":5620000}
REPORT_DEC_AFTER -> HTTP 200 {"from":"2026-12-01","to":"2026-12-31","totalPaidOrders":12,"discountedOrders":6,"discountUsageRate":50,"totalRevenue":14205000}
MySQL order_refund_history:
  1 | order_id=3 | 800000  | 2026-12-19 | EVENT_RESCHEDULED
  2 | order_id=4 | 2550000 | 2026-12-19 | EVENT_RESCHEDULED
```

> *Lưu ý giao diện:* Đã xác minh biên dịch Frontend (`npm run build`) và gọi qua Vite proxy `:5173`; thao tác click trực tiếp trên Chrome chưa tự động hoá được do Chrome Remote Debugging trên máy chưa bật.

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `TicketOrderService.listOrders`: `int totalPages = (int) Math.ceil(totalItems / size);` | `totalItems / size` là phép chia số nguyên nên phần dư bị cắt **trước** khi `ceil`. Với 22 đơn của `init.sql`, `size=5`: `22/5 = 4` → `totalPages=4` (đúng phải là 5). Trang 5 (đơn #21, #22) vẫn trả được nếu gọi tay, nhưng UI dựa vào `totalPages` sẽ hiển thị "Trang 4/4" và khoá nút "Trang sau" → người dùng không bao giờ thấy đơn #21, #22. Tương tự `size=10` → `totalPages=2` thay vì 3. | Tính bằng công thức nguyên làm tròn lên và xử lý 0 đơn: `long totalPages = totalItems == 0 ? 0L : (totalItems + size - 1) / size;` (hoặc `(int) Math.ceil((double) totalItems / size)`). Đã áp dụng trong `TicketOrderService.listOrders` và kiểm chứng qua `listOrders_computesCeilingTotalPagesAndReturnsLastPartialPage`. |
| 2 | `addTickets`: `int fee = ticketPrice * addedTickets; if (addedTickets > FULL_PRICE_ADDED_TICKETS) { fee -= ticketPrice * ADDED_TICKET_DISCOUNT_PERCENT / 100; }` | Chỉ trừ 15% của **một** vé, trong khi mọi vé từ vé thứ 3 đều phải giảm 15%. Đơn #7 (STANDARD 500.000) thêm 4 vé: agent tính `2.000.000 − 75.000 = 1.925.000`, đúng phải là `2×500.000 + 2×425.000 = 1.850.000` (thu thừa 75.000). Thêm 6 vé: agent `2.925.000`, đúng `2.700.000` (thu thừa 225.000). Sai số đi thẳng vào `added_fee`, `subtotal`, `finalAmount` và doanh thu báo cáo. Ngoài ra `ticketPrice * addedTickets` tính bằng `int`, dễ tràn với giá lớn. | Tính riêng phần đủ giá và phần giảm giá, làm tròn xuống theo từng vé bằng số nguyên trên `long`: `discountedUnitPrice = (int) (((long) ticketPrice * 85L) / 100L); fee = Math.toIntExact((long) Math.min(addedTickets, 2) * ticketPrice + (long) Math.max(addedTickets - 2, 0) * discountedUnitPrice);`. Đã áp dụng trong `calculateAdditionFee` và test với 1/2/3/4 vé và giá 105 VND. |
| 3 | `addTickets` (và `cancelOrder`) đọc đơn bằng `findOrder(orderId)` / `findById(...)` **không khoá**, rồi `countHeldTickets(...)` và `save(...)`; không có `PESSIMISTIC_WRITE` trên `Event`/`TicketOrder`. | `@Transactional` mặc định không chặn race condition và ở MySQL InnoDB `REPEATABLE READ` còn giữ snapshot cũ nếu đọc non-locking trước khi khoá. Event 5 VIP (sức chứa 6, #8 giữ 3, #14 giữ 2 → còn 1 chỗ): hai nhân viên cùng thêm 1 vé (hoặc 1 thêm vé + 1 tạo đơn) đồng thời, cả hai đều đọc `held=5` và cùng ghi → giữ **7/6 chỗ (oversell)**; hoặc hai request cùng đơn cùng đọc `addCount=1` → thêm vượt quá 2 lần. | Dùng `@Transactional(isolation = Isolation.READ_COMMITTED)` kết hợp khoá bi quan theo thứ tự cố định **Event → TicketOrder** (`LockModeType.PESSIMISTIC_WRITE` – `SELECT ... FOR UPDATE`) trước khi kiểm tra trạng thái, `addCount`, đếm giữ chỗ và ghi dữ liệu (`lockOrderWithEvent` trong `TicketOrderService`). |

Ghi chú thêm (phát hiện khác trong `sample-agent.diff`):
- `cancelOrder`: `orderRepository.findById(orderId).get()` → với `POST /api/orders/999/cancel` ném `NoSuchElementException` → HTTP `500` thay vì `404 Order not found`.
- `AddTicketsRequest.addedTickets` kiểu `Integer`: Jackson mặc định ép `1.5` thành `1` → request `{"addedTickets":1.5}` được chấp nhận thay vì `400`. Dự án sửa bằng `JsonNode` + kiểm tra `isIntegralNumber()`.
- Bảng `ticket_additions` không có khoá ngoại/index tới `ticket_orders`, và dùng `GET /api/orders/{id}` thay vì endpoint lịch sử riêng `GET /api/orders/{orderId}/ticket-addition-history`.
- Đọc ngày bằng `@Value("${eventtix.today:2026-12-19}")` + `LocalDate.parse` trực tiếp trong service thay vì `SystemDateProvider` tập trung.

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
> git log --oneline
8e49051 fix: enforce READ_COMMITTED locking on concurrent updates and clean gitignore
4175bdb feat: implement ticket payment and sales reports
4c8de56 task 4.2
84f1a15 feat: add paid ticket addition with history
3becc2e Task 4.1
4c85106 docs: update submission
6785e7a test: add Task 1 unit and controller tests and update test plan counts
02b0691 feat: fix pagination, add ticketType filter, cancel order, and capacity lock
281d421 docs: add project conventions, business spec, implementation plan, and test plan
ed2ec10 first commit

> git diff --stat ed2ec10 HEAD
 .gitignore                                         |   3 +
 eventtix-orders/.gitignore                         |   1 +
 .../com/eventtix/config/SystemDateProvider.java    |  19 +
 .../com/eventtix/controller/ReportController.java  |  25 +
 .../eventtix/controller/TicketOrderController.java |  33 +-
 .../java/com/eventtix/dto/AddTicketsRequest.java   |  15 +
 .../java/com/eventtix/dto/PayOrderRequest.java     |  15 +
 .../java/com/eventtix/dto/SalesReportAggregate.java|   9 +
 .../eventtix/exception/GlobalExceptionHandler.java |  45 ++
 .../com/eventtix/model/OrderRefundHistory.java     |  86 +++
 .../eventtix/model/OrderTicketAdditionHistory.java | 108 ++++
 .../main/java/com/eventtix/model/TicketOrder.java  |   6 +
 .../com/eventtix/repository/EventRepository.java   |   9 +
 .../repository/OrderRefundHistoryRepository.java   |   9 +
 .../OrderTicketAdditionHistoryRepository.java      |   9 +
 .../eventtix/repository/TicketOrderRepository.java |  61 +++
 .../com/eventtix/service/TicketOrderService.java   | 369 +++++++++++--
 .../controller/TicketOrderControllerTest.java      | 197 +++++++
 .../eventtix/service/TicketOrderServiceTest.java   | 551 +++++++++++++++++++
 eventtix-orders/docs/business-spec.md              | 281 ++++++++++
 eventtix-orders/docs/implementation-plan.md        | 219 ++++++++
 eventtix-orders/docs/project-conventions.md        | 155 ++++++
 eventtix-orders/docs/test-plan.md                  | 248 +++++++++
 eventtix-orders/frontend/src/App.jsx               | 581 ++++++++++++++++++++-
 eventtix-orders/frontend/src/api/ordersApi.js      |  41 +-
 eventtix-orders/frontend/src/styles.css            |  77 ++-
 submission.md                                      |  10 +-
 27 files changed, 3122 insertions(+), 60 deletions(-)

> git status   (trước khi commit bản cập nhật submission.md)
On branch main
Changes not staged for commit:
        modified:   submission.md
no changes added to commit (use "git add" and/or "git commit -a")

> cd eventtix-orders\frontend; npm run build
> eventtix-frontend@1.0.0 build
> vite build
vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-GvgQRO7m.css    2.77 kB │ gzip:  0.97 kB
dist/assets/index-IXP7Z3Vd.js   160.38 kB │ gzip: 51.10 kB
✓ built in 327ms

> cd eventtix-orders\backend; .\gradlew.bat test
BUILD SUCCESSFUL in 7s   (TicketOrderServiceTest 19/19, TicketOrderControllerTest 6/6 – 0 failures)
```

**Nhận xét phạm vi:** Không còn tệp nào ngoài phạm vi trong `HEAD`: toàn bộ thay đổi nằm đúng ở `eventtix-orders/backend/src`, `eventtix-orders/frontend/src`, `eventtix-orders/docs`, `.gitignore` và `submission.md`; `database/init.sql` và `sample-agent.diff` được giữ nguyên, `.env`, `node_modules/` và `build/` không đưa lên Git, đồng thời các tệp `.idea/` và `backend/bin/` từng bị theo dõi ở commit trước đã được gỡ khỏi Git index và bổ sung vào `.gitignore`.
