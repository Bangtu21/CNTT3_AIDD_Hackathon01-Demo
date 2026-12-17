# Đặc Tả Thiết Kế: Đổi Ngày Nhận Chuồng Có Tính Phí và Lưu Lịch Sử (Mục 4.2)

**Ngày:** 2026-12-17
**Phạm vi:** Tính năng 4.2 — Đổi ngày nhận chuồng cho đơn `BOOKED`, kiểm tra quy tắc ngày mới / số lần đổi / sức chứa / số ngày báo trước, tính phí đổi lịch, lưu lịch sử đổi lịch vào MySQL và cập nhật giao diện React.

---

## 1. Mục đích và Bối cảnh

Sau mục `4.1`, hệ thống PawCare Clinic đã hỗ trợ lọc đơn theo tên thú cưng/trạng thái và huỷ đơn `BOOKED`. Trong bảng `stays` ở `pawcare-clinic/database/init.sql`, hai cột `reschedule_count` và `total_fee` đã được chuẩn bị sẵn nhưng chưa có nghiệp vụ, API, bảng lịch sử hay giao diện để thực hiện đổi ngày nhận chuồng.

Đặc tả này thiết kế đầy đủ tính năng **Đổi ngày nhận chuồng có tính phí và lưu lịch sử**, đảm bảo dữ liệu lịch sử được lưu bền vững trong MySQL và không làm hỏng các chức năng sẵn có (`GET /api/stays`, `POST /api/stays`, `POST /api/stays/{id}/cancel`).

---

## 2. Mục tiêu, Ngoài phạm vi và Nguyên tắc tránh vi phạm

### Mục tiêu (Goals)
- Bổ sung API đổi ngày nhận chuồng cho đơn `BOOKED` kèm kiểm tra toàn bộ điều kiện nghiệp vụ:
  - Trạng thái: chỉ đổi đơn `BOOKED`; `CANCELLED` hoặc `COMPLETED` → `409 Conflict`; không tồn tại → `404 Not Found`; `{id}` không phải số → `400 Bad Request`.
  - Ngày mới (`newCheckInDate`): đúng định dạng `YYYY-MM-DD`, là ngày lịch hợp lệ (ví dụ `2026-02-31` → `400`), khác ngày nhận chuồng hiện tại (`400`), và không trước `TODAY = 2026-12-20` (`400`).
  - Giới hạn số lần đổi: tối đa `2` lần mỗi đơn; đã đổi `>= 2` lần → `409 Conflict`.
  - Sức chứa chuồng tại ngày mới: nếu ngày mới đã có đủ `4` đơn `BOOKED` cùng `kennelType` → `409 Conflict`.
  - Số ngày báo trước (`noticeDays` = số ngày từ `TODAY` đến ngày nhận chuồng cũ):
    - `< 0` (đã qua ngày nhận chuồng cũ) → `409 Conflict`.
    - `>= 3` ngày → phí `0`.
    - `1` hoặc `2` ngày → phí `15%` của `totalPrice` (làm tròn đến đồng).
    - `0` ngày (đổi đúng ngày nhận chuồng) → phí `30%` của `totalPrice` (làm tròn đến đồng).
- Khi đổi thành công (`200 OK`):
  - Cập nhật `checkInDate`, tăng `rescheduleCount` thêm `1`, cộng `fee` vào `totalFee` trong bảng `stays`.
  - Lưu 1 bản ghi lịch sử vào MySQL gồm: ngày cũ, ngày mới, số ngày báo trước, phí, ngày thực hiện (`TODAY`).
  - Trả về JSON gồm `stay` (đơn đã cập nhật), `fee` (phí của lần đổi này) và `history` (danh sách lịch sử đổi lịch của đơn).
- Bổ sung API đọc lịch sử đổi lịch của từng đơn để giữ dữ liệu sau khi tải lại trang.
- Cập nhật giao diện React: có nút `"Đổi ngày"` và chỗ xem lịch sử đổi lịch cho từng đơn; tải lại trang dữ liệu lịch sử vẫn còn từ MySQL.

### Ngoài phạm vi (Non-Goals)
- Chức năng hoàn tất đơn, mã giảm giá `PAW10`, `discount`, `final_amount`, `completed_date`, và báo cáo doanh thu (Mục `4.3`).
- Thay đổi `PAWCARE_TODAY` (`2026-12-20`) trong `.env` hoặc chỉnh sửa dữ liệu mẫu / câu lệnh SQL trong `pawcare-clinic/database/init.sql`.
- Bổ sung dữ liệu lịch sử hồi tố cho các đơn mẫu đã có `reschedule_count > 0` trong `init.sql` (`#10 Tom`, `#16 Pi`, `#18 Mochi`).

### Điều tuyệt đối tránh (Anti-Goals)
- Đổi ngày mà không lưu bản ghi lịch sử trong cùng transaction (dẫn đến lệch giữa `stays.reschedule_count` và bảng lịch sử).
- Dùng giờ đồng hồ thật của máy (`LocalDate.now()`) thay cho `TODAY` (`StayService.getToday()`) khi tính `noticeDays`, kiểm tra ngày quá khứ, hoặc lưu ngày thực hiện.
- Chỉnh sửa file `pawcare-clinic/database/init.sql` (vì khi chấm bài sẽ chạy lại `init.sql` gốc; bảng lịch sử phải tự tạo được qua JPA khi backend khởi động).

---

## 3. Ràng buộc chung của hệ thống

- Ngày hiện tại của hệ thống là `TODAY = 2026-12-20` (đọc từ `PAWCARE_TODAY` trong `.env`), không sửa giá trị này.
- Giá chuồng: `SMALL` = `200.000` VND/đêm, `LARGE` = `250.000` VND/đêm.
- Sức chứa: với mỗi loại chuồng (`SMALL` / `LARGE` tính riêng), số đơn `BOOKED` có cùng ngày nhận chuồng tối đa là `4`.
- Phản hồi lỗi dạng `{"error": "..."}` với mã `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái hoặc quy tắc).
- Mọi tên tệp, lớp, biến, hàm, bảng, cột mới đặt bằng tiếng Anh có nghĩa.
- Khi chạy lại `init.sql`, toàn bộ `pawcare_db` bị xoá (kể cả bảng tự tạo) rồi nạp lại 22 đơn mẫu; sau đó bật lại backend. Cấu hình `spring.jpa.hibernate.ddl-auto=update` trong `application.properties` sẽ tự động tạo lại bảng lịch sử mới khi backend khởi động.

---

## 4. Các phương án đã cân nhắc

### 4.1 Thiết kế bảng lưu lịch sử trong MySQL
1. **Tạo JPA Entity `RescheduleHistory` ánh xạ bảng `stay_reschedule_history` (tự tạo qua Hibernate `ddl-auto=update`)** *(Đề xuất chọn)*
   - **Đánh đổi:** Không có bảng lịch sử ngay sau khi chạy `init.sql` cho tới khi backend khởi động lại (đúng với hướng dẫn đề bài: dừng backend trước khi chạy `init.sql`, chạy xong thì bật lại backend).
   - **Lý do chọn:** Không đụng vào `init.sql`, đồng bộ với cấu hình `spring.jpa.hibernate.ddl-auto=update` đã có sẵn trong `application.properties`, đảm bảo dù `init.sql` xoá toàn bộ CSDL thì lần khởi động lại backend ngay sau đó sẽ tự tạo đủ bảng `stay_reschedule_history` kèm khoá ngoại tới `stays(id)`.
2. **Sửa `init.sql` để thêm `CREATE TABLE` trực tiếp**
   - **Đánh đổi:** Rủi ro sai phạm vi sửa đổi `init.sql` hoặc bị ghi đè nếu hệ thống chấm chạy bản `init.sql` gốc của giảng viên.

### 4.2 Đường dẫn API đổi ngày & xem lịch sử
1. **`POST /api/stays/{id}/reschedule` và `GET /api/stays/{id}/history`** *(Đề xuất chọn)*
   - **Đánh đổi:** Tạo thêm 2 endpoint chuyên biệt cho tài nguyên `stays/{id}`.
   - **Lý do chọn:** Nhất quán hoàn toàn với `POST /api/stays/{id}/cancel` đã có ở mục `4.1`, làm việc trực tiếp với `CorsConfig` (`GET`, `POST`, ...), tách biệt rõ thao tác ghi (đổi ngày) và đọc (xem lịch sử sau khi tải lại trang).
2. **Dùng `PUT` hoặc `PATCH /api/stays/{id}`**
   - **Đánh đổi:** Dễ lẫn với các thao tác khác trên đơn (`cancel`, `complete`) và `PATCH` chưa được mở trong `CorsConfig`.

### 4.3 Thứ tự kiểm tra hợp lệ khi gọi `POST /api/stays/{id}/reschedule`
1. **Tồn tại (`404`) → Định dạng/tính hợp lệ cơ bản của `newCheckInDate` (`400`) → Điều kiện trạng thái/lần đổi/đã qua ngày (`409`) → Trùng ngày nhận hiện tại (`400`) → Đủ sức chứa ngày mới (`409`)** *(Đề xuất chọn)*
   - **Lý do chọn:** Tránh trường hợp kiểm tra `newDate.equals(oldDate)` (`400`) che mất lỗi `409` khi gửi trùng ngày lên một đơn `CANCELLED`/`COMPLETED` hoặc đã hết lượt đổi; đồng thời các lỗi cú pháp ngày (`2026-02-31`, ngày trước `TODAY`, thiếu JSON) vẫn trả đúng `400` ngay sau khi xác nhận đơn tồn tại.
2. **Kiểm tra tất cả `400` trước mọi `409`**
   - **Đánh đổi:** Nếu test gửi ngày giống ngày cũ trên đơn `CANCELLED` (như đơn `#4 Kiki` ngày `2026-12-28`) sẽ nhận `400` thay vì `409`.

### 4.4 Giao diện đổi ngày và xem lịch sử trên React
1. **Mở panel thao tác nội tuyến (inline form/drawer trong card danh sách) cho đơn đang chọn Đổi ngày hoặc Xem lịch sử, kèm bảng lịch sử rõ ràng bên dưới danh sách** *(Đề xuất chọn)*
   - **Đánh đổi:** Dùng panel ngay trong trang thay vì modal overlay phức tạp.
   - **Lý do chọn:** Phù hợp phong cách UI tối giản sẵn có của `App.jsx` và `styles.css`, không thêm thư viện UI ngoài, người dùng vẫn nhìn thấy bảng danh sách đơn đối chiếu cùng lúc khi nhập ngày mới hoặc đọc lịch sử. Nút `"Đổi ngày"` hiện cho đơn `BOOKED`, nút `"Lịch sử"` hiện cho tất cả các đơn để xem được lịch sử ngay cả khi đơn sau đó đã `CANCELLED`/`COMPLETED`.

---

## 5. Thiết kế chi tiết

### 5.1 Cơ sở dữ liệu MySQL & JPA Entity (`RescheduleHistory`)

- **Entity mới:** `com.pawcare.model.RescheduleHistory` (`@Entity`, `@Table(name = "stay_reschedule_history")`).
- **Các cột trong bảng `stay_reschedule_history`:**
  - `id`: `BIGINT AUTO_INCREMENT PRIMARY KEY` (`@Id`, `@GeneratedValue(strategy = GenerationType.IDENTITY)`).
  - `stay_id`: `BIGINT NOT NULL` (`@ManyToOne(fetch = FetchType.LAZY, optional = false)` + `@JoinColumn(name = "stay_id", nullable = false)`).
  - `old_check_in_date`: `DATE NOT NULL` (`LocalDate oldCheckInDate`).
  - `new_check_in_date`: `DATE NOT NULL` (`LocalDate newCheckInDate`).
  - `notice_days`: `INT NOT NULL` (`int noticeDays`).
  - `fee`: `INT NOT NULL` (`int fee`).
  - `rescheduled_date`: `DATE NOT NULL` (`LocalDate rescheduledDate`, gán bằng `StayService.getToday()`).
- **Repository mới:** `com.pawcare.repository.RescheduleHistoryRepository extends JpaRepository<RescheduleHistory, Long>`
  - Phương thức: `List<RescheduleHistory> findByStayIdOrderByIdAsc(Long stayId);`
  - **Lý do sắp xếp `OrderByIdAsc`:** Nếu một đơn đổi lịch 2 lần trong cùng ngày `TODAY = 2026-12-20`, thứ tự tăng dần theo `id` đảm bảo hiển thị đúng trình tự Lần 1 → Lần 2.
- **DTO mới:**
  - `RescheduleStayRequest` (`String newCheckInDate`).
  - `RescheduleHistoryResponse` (`Long id`, `Long stayId`, `LocalDate oldCheckInDate`, `LocalDate newCheckInDate`, `int noticeDays`, `int fee`, `LocalDate rescheduledDate`) — tránh lỗi serialize Hibernate lazy proxy `Stay` (vì `spring.jpa.open-in-view=false` trong `application.properties`).
  - `RescheduleStayResponse` (`Stay stay`, `int fee`, `List<RescheduleHistoryResponse> history`).
  - `StayHistoryResponse` (`Stay stay`, `List<RescheduleHistoryResponse> history`).

### 5.2 Backend API & Nghiệp vụ

#### A. `POST /api/stays/{id}/reschedule`
- **Controller (`StayController.rescheduleStay`):**
  - `@PostMapping("/{id}/reschedule")`
  - Nhận `@PathVariable Long id` và `@RequestBody RescheduleStayRequest request`.
  - Trả về `ResponseEntity.ok(stayService.rescheduleStay(id, request))` (`200 OK`).
  - Lưu ý: nếu body rỗng hoặc JSON lỗi, `GlobalExceptionHandler.handleMalformedJson` đã trả `400`; nếu `{id}` không phải số, `handleTypeMismatch` đã trả `400`.
- **Service (`StayService.rescheduleStay(Long id, RescheduleStayRequest request)`):**
  - Đánh dấu `@Transactional`.
  - **Bước 1 – Tìm đơn:** `stayRepository.findById(id)` → không thấy → `404` `{"error": "Stay not found"}`.
  - **Bước 2 – Kiểm tra dữ liệu `newCheckInDate`:**
    - Nếu `request == null`, gọi `parseStrictDate(null, "newCheckInDate")` → `400`.
    - Dùng `LocalDate newDate = parseStrictDate(request.getNewCheckInDate(), "newCheckInDate")`: kiểm tra đúng regex `^\d{4}-\d{2}-\d{2}$` và `LocalDate.parse` (từ chối `2026-02-31`, `2026-04-31`, sai định dạng → `400`).
    - Kiểm tra `if (newDate.isBefore(getToday()))` → `400` `{"error": "newCheckInDate cannot be in the past"}`.
  - **Bước 3 – Kiểm tra điều kiện đổi lịch trên đơn (`409`):**
    - Nếu `stay.getStatus() != StayStatus.BOOKED` (`CANCELLED` hoặc `COMPLETED`) → `409` `{"error": "Only BOOKED stays can be rescheduled"}`.
    - Nếu `stay.getRescheduleCount() >= 2` (hằng số `MAX_RESCHEDULES = 2`) → `409` `{"error": "Maximum reschedule limit (2) reached"}`.
    - Tính `long noticeDays = ChronoUnit.DAYS.between(getToday(), stay.getCheckInDate());`
    - Nếu `noticeDays < 0` → `409` `{"error": "Cannot reschedule a stay past its check-in date"}`.
  - **Bước 4 – Kiểm tra trùng ngày cũ (`400`):**
    - Nếu `newDate.equals(stay.getCheckInDate())` → `400` `{"error": "newCheckInDate must be different from current checkInDate"}`.
  - **Bước 5 – Kiểm tra sức chứa ngày mới (`409`):**
    - `long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), StayStatus.BOOKED);`
    - Nếu `usedCapacity >= MAX_CAPACITY_PER_TYPE` (`4`) → `409` `{"error": "No available kennels for the new date"}`.
  - **Bước 6 – Tính phí đổi lịch (làm tròn đến đồng):**
    - `noticeDays >= 3` → `fee = 0`.
    - `noticeDays == 1 || noticeDays == 2` → `fee = calculatePercentageFee(stay.getTotalPrice(), 15)` (dùng `BigDecimal` `HALF_UP`: `BigDecimal.valueOf(totalPrice).multiply(BigDecimal.valueOf(15)).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).intValueExact()`).
    - `noticeDays == 0` → `fee = calculatePercentageFee(stay.getTotalPrice(), 30)`.
  - **Bước 7 – Lưu cập nhật & lịch sử:**
    - Lưu lại `LocalDate oldCheckInDate = stay.getCheckInDate();`.
    - Cập nhật `stay`: `stay.setCheckInDate(newDate);`, `stay.setRescheduleCount(stay.getRescheduleCount() + 1);`, `stay.setTotalFee(stay.getTotalFee() + fee);`.
    - `Stay updatedStay = stayRepository.save(stay);`
    - Tạo và lưu `RescheduleHistory` với `stay = updatedStay`, `oldCheckInDate`, `newCheckInDate = newDate`, `noticeDays = (int) noticeDays`, `fee`, `rescheduledDate = getToday()`.
    - Truy vấn `rescheduleHistoryRepository.findByStayIdOrderByIdAsc(updatedStay.getId())` và map sang `List<RescheduleHistoryResponse>`.
    - Trả về `RescheduleStayResponse(updatedStay, fee, history)`.
- **Ví dụ JSON thành công (`200 OK`):**
  ```json
  {
    "stay": {
      "id": 15,
      "petName": "Lu",
      "ownerName": "Phan Ngoc Han",
      "kennelType": "SMALL",
      "checkInDate": "2026-12-25",
      "nights": 2,
      "totalPrice": 400000,
      "status": "BOOKED",
      "rescheduleCount": 1,
      "totalFee": 60000,
      "discount": 0,
      "finalAmount": 0,
      "completedDate": null
    },
    "fee": 60000,
    "history": [
      {
        "id": 1,
        "stayId": 15,
        "oldCheckInDate": "2026-12-21",
        "newCheckInDate": "2026-12-25",
        "noticeDays": 1,
        "fee": 60000,
        "rescheduledDate": "2026-12-20"
      }
    ]
  }
  ```

#### B. `GET /api/stays/{id}/history`
- **Controller (`StayController.getStayHistory`):**
  - `@GetMapping("/{id}/history")`
  - Nhận `@PathVariable Long id`.
  - Trả về `ResponseEntity.ok(stayService.getStayHistory(id))` (`200 OK`).
- **Service (`StayService.getStayHistory(Long id)`):**
  - Tìm `Stay` theo `id` → không thấy → `404` `{"error": "Stay not found"}`.
  - Lấy `rescheduleHistoryRepository.findByStayIdOrderByIdAsc(id)` và map sang `List<RescheduleHistoryResponse>`.
  - Trả về `StayHistoryResponse(stay, history)` (`{"stay": ..., "history": [...]}`).
  - **Lưu ý dữ liệu mẫu `init.sql`:** Các đơn mẫu `#10 Tom` (`rescheduleCount=2, totalFee=60000`), `#16 Pi` (`rescheduleCount=1, totalFee=60000`), `#18 Mochi` (`rescheduleCount=1, totalFee=60000`) chưa có dòng trong `stay_reschedule_history` ngay sau khi nạp `init.sql`, nên API trả `history: []` cho các lần đổi trước đó, còn mọi lần đổi phát sinh qua API đều được lưu và trả đầy đủ.

### 5.3 Giao diện Frontend (React)

#### A. API Client (`pawcare-clinic/frontend/src/api/staysApi.js`)
- Thêm `rescheduleStay(id, newCheckInDate)`:
  - Gọi ``fetch(`/api/stays/${id}/reschedule`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ newCheckInDate }) })`` qua `parseResponse`.
- Thêm `fetchStayHistory(id)`:
  - Gọi ``fetch(`/api/stays/${id}/history`)`` qua `parseResponse`.

#### B. Giao diện (`pawcare-clinic/frontend/src/App.jsx` & `styles.css`)
- **Trong bảng danh sách đơn (cột `Thao tác`):**
  - Với dòng `stay.status === "BOOKED"`: hiển thị nút `"Đổi ngày"` và nút `"Huỷ"`.
  - Với mọi dòng (`BOOKED`, `CANCELLED`, `COMPLETED`): hiển thị nút `"Lịch sử"`.
- **Panel Đổi ngày (mở khi bấm `"Đổi ngày"` ở một đơn):**
  - Hiện tiêu đề thông tin đơn (`#<id> - <petName>`, ngày nhận hiện tại, số lần đã đổi `<rescheduleCount>/2`).
  - Form gồm `<input type="date" value={rescheduleDate} onChange={...} required />`, nút `"Xác nhận đổi"` (khoá tạm trong lúc request đang chạy để tránh bấm đúp), nút `"Đóng"`.
  - Khi gửi thành công:
    - Hiện banner `{ type: "ok", text: ... }` hiển thị ngày mới và phí đổi lần này (`fee.toLocaleString("vi-VN") VND`).
    - Tải lại danh sách đơn (`await refreshList()` giữ nguyên bộ lọc đang chọn).
    - Tự động cập nhật và mở panel lịch sử cho đơn vừa đổi bằng `data.stay` và `data.history` trả về.
  - Khi lỗi (`400`/`404`/`409`): hiện banner `{ type: "err", text: err.message }`.
- **Panel Xem lịch sử (mở khi bấm `"Lịch sử"` hoặc ngay sau khi đổi ngày thành công):**
  - Gọi `fetchStayHistory(stayId)` (và dùng nút `"Đóng"` để ẩn panel).
  - Hiển thị thông tin tóm tắt đơn (`#<id> - <petName>`, `Số lần đổi`, `Tổng phí đổi`) và bảng lịch sử gồm các cột: `Lần`, `Ngày cũ`, `Ngày mới`, `Báo trước (ngày)`, `Phí đổi`, `Ngày thực hiện`.
  - Nếu `history.length === 0`: hiển thị thông báo `"Chưa có bản ghi lịch sử đổi lịch nào được lưu trong hệ thống."` (nếu `stay.rescheduleCount > 0`, hiển thị thêm chú thích nhẹ rằng đơn đã có lượt đổi từ dữ liệu mẫu ban đầu).
  - Khi tải lại trang (`F5`), bấm lại nút `"Lịch sử"` trên đơn vừa đổi sẽ gọi `GET /api/stays/{id}/history` và hiển thị đầy đủ lịch sử từ MySQL.

---

## 6. Các quyết định đã chốt và phần để mở cho bước triển khai

### Các lựa chọn thiết kế đã chốt trong đặc tả (bạn có thể điều chỉnh nếu muốn)
1. **Tên bảng lịch sử & cơ chế tạo bảng:** `stay_reschedule_history` tạo tự động qua JPA Entity (`ddl-auto=update`), không sửa `init.sql`.
2. **Đường dẫn API:** `POST /api/stays/{id}/reschedule` (trả `{"stay", "fee", "history"}`) và `GET /api/stays/{id}/history` (trả `{"stay", "history"}`).
3. **Thứ tự kiểm tra lỗi khi đổi lịch:** `404` (tồn tại) → `400` (định dạng `YYYY-MM-DD`, ngày lịch thật, không trước `TODAY`) → `409` (`BOOKED`, `rescheduleCount < 2`, `noticeDays >= 0`) → `400` (`newCheckInDate != checkInDate`) → `409` (sức chứa ngày mới `< 4`).
4. **Ngày thực hiện lưu trong lịch sử:** Kiểu `DATE` lấy giá trị `TODAY` (`StayService.getToday()`, tức `2026-12-20`) thay vì đồng hồ thật của máy; sắp xếp danh sách lịch sử theo `id ASC`.
5. **Hiển thị nút trên UI:** Đơn `BOOKED` có `"Đổi ngày"`, `"Huỷ"`, `"Lịch sử"`; đơn `CANCELLED`/`COMPLETED` có `"Lịch sử"`.

### Phần để mở cho bước lập kế hoạch & cài đặt (Builder)
- Tên lớp và phương thức test chi tiết (JUnit 5 + MockMvc + H2/integration hoặc Mockito + `node:test`).
- Tinh chỉnh CSS trong `pawcare-clinic/frontend/src/styles.css` cho khoảng cách các nút thao tác, panel đổi ngày và bảng lịch sử.
- Câu chữ cụ thể trong trường `"error"` miễn đảm bảo định dạng `{"error": "..."}` và đúng mã `400`, `404`, `409`.
