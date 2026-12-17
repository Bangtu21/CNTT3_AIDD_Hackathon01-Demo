# Đặc Tả Thiết Kế: Lọc Theo Tên Thú Cưng và Huỷ Đơn (Mục 4.1)

**Ngày:** 2026-12-17
**Phạm vi:** Tính năng 4.1 — Lọc theo tên thú cưng, chuẩn hoá lỗi trạng thái lọc không hợp lệ (`400`), và huỷ đơn lưu trú (`BOOKED` → `CANCELLED`) trên cả Backend (Spring Boot), MySQL và Frontend (React).

---

## 1. Mục đích và Bối cảnh

Hệ thống PawCare Clinic hiện tại đã hỗ trợ xem danh sách đơn lưu trú (sắp xếp tăng dần theo `id`, lọc theo `status`) và tạo mới đơn `BOOKED` kèm kiểm tra sức chứa chuồng. Tuy nhiên, hệ thống còn 3 hạn chế:

1. Người dùng chưa thể tìm kiếm đơn theo tên thú cưng.
2. Khi truyền giá trị lọc trạng thái không hợp lệ như `GET /api/stays?status=UNKNOWN`, hàm `StayService.listStays` ném ra `IllegalArgumentException` chưa được xử lý, dẫn đến lỗi HTTP `500` thay vì `400`.
3. Chưa có API hoặc nút thao tác trên giao diện để huỷ đơn `BOOKED` mà vẫn giữ nguyên dữ liệu trong MySQL.

Đặc tả này giải quyết 3 vấn đề trên, giữ nguyên các chức năng tạo và xem danh sách hiện có, đồng thời giữ cấu trúc đồng bộ để sẵn sàng cho các tính năng đổi lịch (`4.2`) và hoàn tất đơn (`4.3`).

---

## 2. Mục tiêu, Ngoài phạm vi và Nguyên tắc tránh vi phạm

### Mục tiêu (Goals)
- Hỗ trợ lọc theo tên thú cưng trên `GET /api/stays`: tìm gần đúng (chứa chuỗi con), không phân biệt chữ hoa/thường, tự động bỏ khoảng trắng thừa ở hai đầu (ví dụ `" milo "` tìm thấy `"Milo"`), và kết hợp đồng thời (`AND`) với bộ lọc `status`.
- Trả về mã HTTP `400` cùng JSON `{"error": "..."}` khi `GET /api/stays` nhận `status` không hợp lệ (ví dụ `status=UNKNOWN`).
- Bổ sung API huỷ đơn:
  - Chỉ cho phép huỷ đơn có trạng thái `BOOKED` (trả `200 OK` kèm thông tin đơn đã cập nhật, đổi `status` thành `CANCELLED` trong MySQL, không xoá dòng).
  - Đơn có trạng thái `CANCELLED` hoặc `COMPLETED` → trả `409 Conflict` dạng `{"error": "..."}`.
  - Đơn không tồn tại → trả `404 Not Found` dạng `{"error": "..."}`.
  - Tham số `id` không hợp lệ (không phải số) → trả `400 Bad Request` dạng `{"error": "..."}`.
- Cập nhật giao diện React: thêm ô nhập tên thú cưng dùng chung với ô chọn trạng thái, và thêm nút `"Huỷ"` trên danh sách đơn.

### Ngoài phạm vi (Non-Goals)
- Chức năng đổi lịch, tính phí đổi lịch, và bảng lịch sử đổi lịch (Mục `4.2`).
- Chức năng hoàn tất đơn, mã giảm giá `PAW10`, `final_amount`, `completed_date`, và báo cáo doanh thu (Mục `4.3`).
- Thay đổi giá trị `PAWCARE_TODAY` (`2026-12-20`) hoặc sửa dữ liệu mẫu trong `pawcare-clinic/database/init.sql`.

### Điều tuyệt đối tránh (Anti-Goals)
- Xoá bản ghi trong bảng `stays` khi huỷ đơn.
- Làm hỏng hành vi sẵn có của `GET /api/stays` (sắp xếp tăng dần theo `id`, lọc `status`) và `POST /api/stays` (kiểm tra dữ liệu, tính `totalPrice`, kiểm tra sức chứa tối đa 4 đơn `BOOKED`).
- Để các ngoại lệ đầu vào như `IllegalArgumentException` hoặc `MethodArgumentTypeMismatchException` làm backend trả về HTTP `500`.

---

## 3. Ràng buộc chung của hệ thống

- Ngày hiện tại của hệ thống là `TODAY = 2026-12-20` (đọc từ `PAWCARE_TODAY` trong `.env`), không sửa giá trị này.
- Giá chuồng: `SMALL` = `200.000` VND/đêm, `LARGE` = `250.000` VND/đêm.
- Sức chứa: với mỗi loại chuồng (`SMALL` / `LARGE` tính riêng), tối đa `4` đơn `BOOKED` có cùng `check_in_date`.
- Định dạng lỗi trả về: `{"error": "..."}` với mã `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái hoặc quy tắc nghiệp vụ).
- Mọi tên tệp, lớp, biến, hàm, bảng và cột mới đều đặt bằng tiếng Anh có nghĩa.
- Bảng `stays` giữ nguyên cấu trúc cột hiện có (`id`, `pet_name`, `owner_name`, `kennel_type`, `check_in_date`, `nights`, `total_price`, `status`, `reschedule_count`, `total_fee`, `discount`, `final_amount`, `completed_date`), không cần chỉnh sửa lược đồ MySQL cho mục `4.1`.

---

## 4. Các phương án đã cân nhắc

### 4.1 Thiết kế Endpoint huỷ đơn
1. **`POST /api/stays/{id}/cancel` trả về `200 OK` với `{"stay": <Stay>}`** *(Đề xuất chọn)*
   - **Đánh đổi:** Dùng `POST` thay vì `PATCH` cho thao tác cập nhật một phần trạng thái.
   - **Lý do chọn:** Hoạt động ngay với `CorsConfig` hiện tại (chỉ đang cho phép `GET, POST, PUT, DELETE, OPTIONS`, chưa mở `PATCH`), thể hiện rõ đây là một hành động chuyển trạng thái nghiệp vụ chứ không phải xoá bản ghi, đồng bộ với cấu trúc response `{"stay": ...}` của `POST /api/stays`, và nhất quán nếu các mục sau dùng `POST /api/stays/{id}/reschedule`, `POST /api/stays/{id}/complete`.
2. **`PATCH /api/stays/{id}/cancel`**
   - **Đánh đổi:** Đúng ngữ nghĩa REST cho cập nhật trạng thái hơn, nhưng bắt buộc phải sửa thêm `CorsConfig` để mở `PATCH`.
3. **`DELETE /api/stays/{id}`**
   - **Đánh đổi:** Đường dẫn ngắn hơn, nhưng dễ gây hiểu nhầm rằng sẽ xoá dòng khỏi MySQL, trái với yêu cầu giữ nguyên bản ghi và chỉ đổi `status = 'CANCELLED'`.

### 4.2 Chiến lược lọc (`status` + `petName`)
1. **Kiểm tra `status` và lọc trong `StayService.listStays` trên kết quả `stayRepository.findAllByOrderByIdAsc()`** *(Đề xuất chọn)*
   - **Đánh đổi:** Tải danh sách từ DB trước khi lọc bằng Java thay vì lọc trực tiếp trong câu SQL `WHERE`.
   - **Lý do chọn:** Giữ nguyên `StayRepository.findAllByOrderByIdAsc()`, tránh lỗi ký tự wildcard của `LIKE` trong SQL (`%`, `_`, `\`) và ảnh hưởng collation `utf8mb4_unicode_ci` (so khớp bỏ dấu trong MySQL), đảm bảo so khớp chuỗi con chính xác theo `Locale.ROOT`, đồng thời giúp viết unit test cho `StayService` nhanh và độc lập với MySQL. Ở quy mô phòng khám hiện tại số lượng bản ghi nhỏ; nếu sau này dữ liệu lớn có thể thay bằng query có `ESCAPE` trong `StayRepository` mà không đổi giao diện hàm ở `StayService`.
2. **Truy vấn JPQL `WHERE ... LIKE CONCAT('%', LOWER(:petName), '%')`**
   - **Đánh đổi:** Lọc ngay ở tầng DB, nhưng cần xử lý escape thủ công cho `%`, `_`, `\` và phụ thuộc vào collation của MySQL.

### 4.3 Tên tham số truy vấn theo tên thú cưng
1. **`petName` (`GET /api/stays?status=...&petName=...`)** *(Đề xuất chọn)*
   - **Đánh đổi:** Dài hơn `name` hoặc `q` một chút, nhưng trùng khớp hoàn toàn với tên thuộc tính `petName` trong `Stay` và `CreateStayRequest`.

### 4.4 Hiển thị nút `Huỷ` trên giao diện React
1. **Chỉ hiển thị nút `"Huỷ"` ở các dòng `BOOKED`; hiển thị `"—"` ở dòng `CANCELLED` / `COMPLETED`** *(Đề xuất chọn)*
   - **Đánh đổi:** Người dùng không thể bấm `"Huỷ"` trực tiếp trên UI đối với đơn đã huỷ/hoàn tất (các ca `409` được kiểm chứng qua API/`curl` hoặc khi dữ liệu trên màn hình bị cũ); đổi lại bảng gọn gàng và tránh bấm nhầm. *(Phương án thay thế: vẫn hiển thị nút `"Huỷ"` ở trạng thái `disabled` cho dòng không phải `BOOKED`.)*

---

## 5. Thiết kế chi tiết

### 5.1 Backend API và Nghiệp vụ

#### A. `GET /api/stays`
- **Controller (`StayController.listStays`):**
  - Nhận 2 query parameter tuỳ chọn:
    - `@RequestParam(required = false) String status`
    - `@RequestParam(required = false) String petName`
  - Trả về `Map<String, List<Stay>>` dạng `{"stays": [...]}`.
- **Service (`StayService.listStays(String statusFilter, String petNameFilter)`):**
  - **Chuẩn hoá và kiểm tra `status`:**
    - Nếu `statusFilter != null` và `!statusFilter.trim().isEmpty()`:
      - Parse `statusFilter.trim()` theo enum `StayStatus` (`BOOKED`, `CANCELLED`, `COMPLETED`).
      - **Quy ước chọn:** So khớp đúng chữ hoa (`StayStatus.valueOf(statusFilter.trim())`), nhất quán với `KennelType.valueOf(...)` trong `createStay`. Mọi giá trị sai (như `"UNKNOWN"`, `"booked"`, ...) đều ném `ApiException(HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED, or COMPLETED")`.
    - Nếu `statusFilter == null` hoặc `statusFilter.trim().isEmpty()`: không lọc theo trạng thái.
  - **Chuẩn hoá `petName`:**
    - Nếu `petNameFilter != null`: cắt khoảng trắng đầu/cuối (`String trimmedName = petNameFilter.trim()`).
    - Nếu `!trimmedName.isEmpty()`: chuyển về chữ thường bằng `Locale.ROOT`: `String normalizedName = trimmedName.toLowerCase(Locale.ROOT)`.
    - Ngược lại: không lọc theo tên thú cưng.
  - **Thực thi truy vấn & lọc:**
    - Lấy danh sách nền từ `stayRepository.findAllByOrderByIdAsc()` (giữ đúng thứ tự `id` tăng dần).
    - Lọc kết hợp theo điều kiện `AND`:
      - Nếu có `targetStatus`: `stay.getStatus() == targetStatus`
      - Nếu có `normalizedName`: `stay.getPetName() != null && stay.getPetName().toLowerCase(Locale.ROOT).contains(normalizedName)`
- **Kết quả trả về:**
  - `200 OK`: `{"stays": [ ... ]}` (trả mảng rỗng `[]` nếu không có đơn phù hợp).
  - `400 Bad Request`: `{"error": "status must be BOOKED, CANCELLED, or COMPLETED"}`.

#### B. `POST /api/stays/{id}/cancel`
- **Controller (`StayController.cancelStay`):**
  - `@PostMapping("/{id}/cancel")`
  - Nhận `@PathVariable Long id`.
  - Trả về `ResponseEntity.ok(Map.of("stay", cancelledStay))` (`200 OK`).
- **Service (`StayService.cancelStay(Long id)`):**
  - Đánh dấu `@Transactional`.
  - Tìm đơn theo `stayRepository.findById(id)`:
    - Không thấy → ném `ApiException(HttpStatus.NOT_FOUND, "Stay not found")` (`404`).
  - Kiểm tra trạng thái hiện tại:
    - Nếu `stay.getStatus() != StayStatus.BOOKED` (`CANCELLED` hoặc `COMPLETED`) → ném `ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled")` (`409`).
  - Cập nhật và lưu:
    - `stay.setStatus(StayStatus.CANCELLED);`
    - Trả về `stayRepository.save(stay);`
  - **Tính chất & tác động phụ:**
    - Dòng dữ liệu trong bảng `stays` không bị xoá, chỉ cập nhật cột `status = 'CANCELLED'`.
    - Giữ nguyên toàn bộ các trường khác (`totalPrice`, `rescheduleCount`, `totalFee`, `discount`, `finalAmount`, `completedDate`).
    - Vì `createStay` đếm sức chứa theo `StayStatus.BOOKED`, huỷ một đơn `BOOKED` sẽ tự động giải phóng 1 chỗ cho cặp `(checkInDate, kennelType)` đó.
- **Xử lý ngoại lệ (`GlobalExceptionHandler`):**
  - Giữ nguyên các handler cho `ApiException` và `HttpMessageNotReadableException`.
  - Bổ sung `@ExceptionHandler(MethodArgumentTypeMismatchException.class)` trả về `400 Bad Request` với `ApiErrorResponse("Invalid request parameter")` (tránh trả `500` khi gọi `/api/stays/abc/cancel`).

### 5.2 Cơ sở dữ liệu (MySQL)
- Không thay đổi cấu trúc bảng hoặc dữ liệu mẫu trong `pawcare-clinic/database/init.sql`.
- Thao tác huỷ đơn chỉ thực hiện câu lệnh `UPDATE` cột `status` trên bảng `stays` thông qua JPA.

### 5.3 Giao diện Frontend (React)

#### A. API Client (`pawcare-clinic/frontend/src/api/staysApi.js`)
- Cập nhật `fetchStays({ status = "", petName = "" } = {})`:
  - Dùng `URLSearchParams` để ghép query string:
    - Thêm `status` nếu `status !== ""`.
    - Thêm `petName` nếu `petName !== ""` (giữ nguyên chuỗi người dùng nhập để backend tự thực hiện `.trim()`).
  - Gọi `GET /api/stays` (kèm `?${params}` khi có tham số).
- Thêm `cancelStay(id)`:
  - Gọi ``fetch(`/api/stays/${id}/cancel`, { method: "POST" })`` và xử lý phản hồi qua `parseResponse(...)`.

#### B. Giao diện (`pawcare-clinic/frontend/src/App.jsx` và `styles.css`)
- **State mới:**
  - `petNameFilter` (khởi tạo `""`).
  - `cancellingId` (khởi tạo `null`, dùng để khoá tạm nút `"Huỷ"` của đúng dòng đang gửi API).
- **Thanh lọc (`.filter-row`):**
  - Chuyển `.filter-row` thành `<form className="filter-row" onSubmit={handleFilter}>` để hỗ trợ cả nhấn nút `"Lọc"` lẫn nhấn `Enter` trong ô tìm tên.
  - Thêm ô nhập tên thú cưng:
    - `<input type="text" placeholder="Tìm theo tên thú cưng" value={petNameFilter} onChange={(e) => setPetNameFilter(e.target.value)} />`
  - Giữ nguyên ô `<select>` chọn trạng thái (`""`, `BOOKED`, `CANCELLED`, `COMPLETED`) và nút `<button type="submit">Lọc</button>`.
  - Cập nhật `refreshList(nextStatus = statusFilter, nextPetName = petNameFilter)` để luôn truyền cả `status` và `petName` (kể cả khi tự tải lại sau khi tạo đơn hoặc huỷ đơn).
- **Bảng danh sách đơn:**
  - Thêm cột tiêu đề `<th>Thao tác</th>`.
  - Ở mỗi dòng:
    - Nếu `stay.status === "BOOKED"`: hiển thị `<button type="button" className="secondary" disabled={cancellingId === stay.id} onClick={() => handleCancel(stay.id)}>Huỷ</button>`.
    - Nếu `CANCELLED` hoặc `COMPLETED`: hiển thị `—`.
- **Hàm xử lý huỷ (`handleCancel(stayId)`):**
  - Đặt `cancellingId` thành `stayId`.
  - Gọi `const data = await cancelStay(stayId)`.
  - Thành công: hiện banner ``{ type: "ok", text: `Đã huỷ đơn #${data.stay.id}` }`` rồi gọi `await refreshList()`.
  - Thất bại: hiện banner `{ type: "err", text: err.message }`.
  - Trong `finally`: đặt lại `cancellingId` về `null`.

---

## 6. Các quyết định đã chốt và phần để mở cho bước triển khai

### Các lựa chọn thiết kế đã chốt trong đặc tả (bạn có thể điều chỉnh nếu muốn)
1. **Đường dẫn & phương thức huỷ đơn:** `POST /api/stays/{id}/cancel` trả `{"stay": ...}` (thay thế khả dĩ: `PATCH /api/stays/{id}/cancel` kèm mở `PATCH` trong `CorsConfig`).
2. **Tên tham số lọc theo tên:** `petName` trên `GET /api/stays` (thay thế khả dĩ: `name` hoặc `q`).
3. **Phân biệt hoa/thường cho `status`:** Yêu cầu đúng chữ hoa `BOOKED`, `CANCELLED`, `COMPLETED`; chữ thường hoặc `UNKNOWN` đều trả `400` (thay thế khả dĩ: tự chuyển `.toUpperCase(Locale.ROOT)` trước khi kiểm tra).
4. **Cột thao tác cho đơn `CANCELLED` / `COMPLETED`:** Hiển thị `—` thay cho nút `"Huỷ"` bị vô hiệu hoá (`disabled`).

### Phần để mở cho bước lập kế hoạch & cài đặt (Builder)
- Tên lớp và tên hàm kiểm thử cụ thể trong `backend/src/test/java/com/pawcare/...` (JUnit 5 + Spring MockMvc / unit test).
- Tinh chỉnh CSS trong `pawcare-clinic/frontend/src/styles.css` cho `.filter-row` và nút `"Huỷ"` nếu cần.
- Câu chữ chi tiết trong trường `"error"`, miễn đảm bảo định dạng JSON `{"error": "..."}` và đúng mã HTTP `400`, `404`, `409`.
