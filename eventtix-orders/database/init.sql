-- Reset the whole database (also removes tables you created yourself), then reload sample data.
-- Stop the backend before running this file, start it again afterwards.
DROP DATABASE IF EXISTS eventtix_db;
CREATE DATABASE eventtix_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE eventtix_db;

CREATE TABLE events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  event_date DATE NOT NULL,
  start_time VARCHAR(5) NOT NULL,
  standard_price INT NOT NULL,
  vip_price INT NOT NULL,
  standard_capacity INT NOT NULL,
  vip_capacity INT NOT NULL,
  rescheduled BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE ticket_orders (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  event_id BIGINT NOT NULL,
  customer_name VARCHAR(100) NOT NULL,
  ticket_type VARCHAR(10) NOT NULL,
  quantity INT NOT NULL,
  ticket_amount INT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  add_count INT NOT NULL DEFAULT 0,
  added_fee INT NOT NULL DEFAULT 0,
  discount_code VARCHAR(20) NULL,
  discount INT NOT NULL DEFAULT 0,
  final_amount INT NOT NULL DEFAULT 0,
  paid_date DATE NULL,
  refund_amount INT NOT NULL DEFAULT 0,
  CONSTRAINT fk_orders_event FOREIGN KEY (event_id) REFERENCES events(id)
);

-- Default system date (EVENTTIX_TODAY): 2026-12-19

INSERT INTO events (id, name, event_date, start_time, standard_price, vip_price, standard_capacity, vip_capacity, rescheduled) VALUES
  (1, 'Hanoi Indie Night', '2026-12-22', '19:30', 300000, 700000, 20, 6, FALSE),
  (2, 'Jazz by the Lake', '2026-12-26', '20:00', 400000, 900000, 15, 5, TRUE),
  (3, 'Startup Pitch Day', '2026-12-19', '08:30', 150000, 350000, 30, 8, FALSE),
  (4, 'Comedy Open Mic', '2026-12-21', '19:00', 200000, 450000, 12, 4, FALSE),
  (5, 'Countdown Party 2027', '2026-12-31', '21:00', 500000, 1200000, 25, 6, FALSE),
  (6, 'UX Design Workshop', '2026-12-17', '09:00', 250000, 600000, 20, 5, FALSE);

INSERT INTO ticket_orders (id, event_id, customer_name, ticket_type, quantity, ticket_amount, status, add_count, added_fee, discount_code, discount, final_amount, paid_date, refund_amount) VALUES
  ( 1, 1, 'Nguyen Minh Anh', 'STANDARD', 4, 1200000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  ( 2, 1, 'Tran Quoc Bao', 'VIP', 2, 1400000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  ( 3, 2, 'Le Thu Ha', 'STANDARD', 2, 800000, 'PAID', 0, 0, NULL, 0, 800000, '2026-12-15', 0),
  ( 4, 2, 'Pham Gia Huy', 'VIP', 3, 2700000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  ( 5, 4, 'Do Hai Nam', 'STANDARD', 3, 600000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  ( 6, 3, 'Vo Lan Chi', 'STANDARD', 5, 750000, 'PAID', 0, 0, 'TIX10', 75000, 675000, '2026-12-12', 0),
  ( 7, 5, 'Hoang Duc Anh', 'STANDARD', 6, 3000000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  ( 8, 5, 'Bui Thanh Mai', 'VIP', 3, 3600000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  ( 9, 1, 'Dang Quang Vinh', 'STANDARD', 3, 300000, 'PENDING', 2, 600000, NULL, 0, 0, NULL, 0),
  (10, 4, 'Ngo Bao Chau', 'VIP', 2, 900000, 'PAID', 0, 0, 'TIX10', 90000, 810000, '2026-12-14', 0),
  (11, 6, 'Ly Hoang Yen', 'STANDARD', 3, 750000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  (12, 5, 'Trinh Van Long', 'STANDARD', 4, 2000000, 'CANCELLED', 0, 0, NULL, 0, 0, NULL, 0),
  (13, 3, 'Mai Phuong Thao', 'VIP', 1, 350000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  (14, 5, 'Cao Minh Tri', 'VIP', 2, 2400000, 'PAID', 0, 0, 'TIX10', 150000, 2250000, '2026-12-16', 0),
  (15, 3, 'Phan Ngoc Han', 'VIP', 4, 1400000, 'PAID', 0, 0, NULL, 0, 1400000, '2026-12-18', 0),
  (16, 6, 'Duong Thu Trang', 'STANDARD', 6, 1500000, 'PAID', 0, 0, 'TIX10', 150000, 1350000, '2026-12-11', 0),
  (17, 6, 'Kieu Anh Tuan', 'VIP', 1, 600000, 'PAID', 0, 0, NULL, 0, 600000, '2026-12-09', 0),
  (18, 2, 'Ha Thi Lan', 'VIP', 1, 900000, 'CANCELLED', 0, 0, NULL, 0, 0, NULL, 0),
  (19, 3, 'Lam Quoc Viet', 'STANDARD', 2, 300000, 'PENDING', 0, 0, NULL, 0, 0, NULL, 0),
  (20, 4, 'To Gia Bao', 'STANDARD', 4, 400000, 'PENDING', 1, 400000, NULL, 0, 0, NULL, 0),
  (21, 5, 'Quach Thi Mo', 'STANDARD', 3, 1500000, 'PAID', 0, 0, NULL, 0, 1500000, '2026-12-17', 0),
  (22, 1, 'Ung Van Kiet', 'STANDARD', 2, 600000, 'CANCELLED', 0, 0, NULL, 0, 0, NULL, 0);
