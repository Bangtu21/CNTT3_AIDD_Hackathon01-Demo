-- Reset the whole database (also removes tables you created yourself), then reload sample data.
-- Stop the backend before running this file, start it again afterwards.
DROP DATABASE IF EXISTS pawcare_db;
CREATE DATABASE pawcare_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE pawcare_db;

CREATE TABLE stays (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  pet_name VARCHAR(100) NOT NULL,
  owner_name VARCHAR(100) NOT NULL,
  kennel_type VARCHAR(10) NOT NULL,
  check_in_date DATE NOT NULL,
  nights INT NOT NULL,
  total_price INT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'BOOKED',
  reschedule_count INT NOT NULL DEFAULT 0,
  total_fee INT NOT NULL DEFAULT 0,
  discount INT NOT NULL DEFAULT 0,
  final_amount INT NOT NULL DEFAULT 0,
  completed_date DATE NULL
);

-- Default system date (PAWCARE_TODAY): 2026-12-20
INSERT INTO stays (id, pet_name, owner_name, kennel_type, check_in_date, nights, total_price, status, reschedule_count, total_fee, discount, final_amount, completed_date) VALUES
  ( 1, 'Milo',  'Nguyen Minh Anh',  'SMALL', '2026-12-25', 2,  400000, 'BOOKED',    0,     0,     0,       0, NULL),
  ( 2, 'Bong',  'Tran Quoc Bao',    'SMALL', '2026-12-22', 3,  600000, 'BOOKED',    0,     0,     0,       0, NULL),
  ( 3, 'Lucky', 'Le Thu Ha',        'LARGE', '2026-12-20', 2,  500000, 'BOOKED',    0,     0,     0,       0, NULL),
  ( 4, 'Kiki',  'Pham Gia Huy',     'SMALL', '2026-12-28', 1,  200000, 'CANCELLED', 0,     0,     0,       0, NULL),
  ( 5, 'Max',   'Do Hai Nam',       'LARGE', '2026-12-15', 2,  500000, 'COMPLETED', 0,     0,     0,  500000, '2026-12-17'),
  ( 6, 'Su',    'Vo Lan Chi',       'SMALL', '2026-12-26', 1,  200000, 'BOOKED',    0,     0,     0,       0, NULL),
  ( 7, 'Bi',    'Hoang Duc Anh',    'SMALL', '2026-12-26', 1,  200000, 'BOOKED',    0,     0,     0,       0, NULL),
  ( 8, 'Na',    'Bui Thanh Mai',    'SMALL', '2026-12-26', 1,  200000, 'BOOKED',    0,     0,     0,       0, NULL),
  ( 9, 'Xoai',  'Dang Quang Vinh',  'SMALL', '2026-12-26', 1,  200000, 'BOOKED',    0,     0,     0,       0, NULL),
  (10, 'Tom',   'Ngo Bao Chau',     'SMALL', '2026-12-24', 2,  400000, 'BOOKED',    2, 60000,     0,       0, NULL),
  (11, 'Mun',   'Ly Hoang Yen',     'SMALL', '2026-12-23', 1,  200000, 'BOOKED',    0,     0,     0,       0, NULL),
  (12, 'Gau',   'Trinh Van Long',   'LARGE', '2026-12-18', 3,  750000, 'BOOKED',    0,     0,     0,       0, NULL),
  (13, 'Coco',  'Mai Phuong Thao',  'SMALL', '2026-12-18', 1,  200000, 'BOOKED',    0,     0,     0,       0, NULL),
  (14, 'Rex',   'Cao Minh Tri',     'LARGE', '2026-12-16', 5, 1250000, 'BOOKED',    0,     0,     0,       0, NULL),
  (15, 'Lu',    'Phan Ngoc Han',    'SMALL', '2026-12-21', 2,  400000, 'BOOKED',    0,     0,     0,       0, NULL),
  (16, 'Pi',    'Duong Thu Trang',  'SMALL', '2026-12-17', 2,  400000, 'BOOKED',    1, 60000,     0,       0, NULL),
  (17, 'Ben',   'Kieu Anh Tuan',    'SMALL', '2026-12-30', 1,  200000, 'BOOKED',    0,     0,     0,       0, NULL),
  (18, 'Mochi', 'Ha Thi Lan',       'SMALL', '2026-12-17', 2,  400000, 'COMPLETED', 1, 60000, 40000,  420000, '2026-12-19'),
  (19, 'Bo',    'Lam Quoc Viet',    'LARGE', '2026-12-18', 1,  250000, 'COMPLETED', 0,     0,     0,  250000, '2026-12-19'),
  (20, 'Nhim',  'To Gia Bao',       'LARGE', '2026-12-18', 2,  500000, 'BOOKED',    0,     0,     0,       0, NULL),
  (21, 'Kem',   'Vu Hai Dang',      'SMALL', '2026-12-19', 2,  400000, 'BOOKED',    0,     0,     0,       0, NULL),
  (22, 'Sam',   'Chu Bich Ngoc',    'LARGE', '2026-12-19', 2,  500000, 'BOOKED',    0,     0,     0,       0, NULL);
