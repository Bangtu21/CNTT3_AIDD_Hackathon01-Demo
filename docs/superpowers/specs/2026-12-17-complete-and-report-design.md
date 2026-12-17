# Đặc Tả Thiết Kế: Hoàn Tất Đơn (Có Mã Ưu Đãi) và Báo Cáo Theo Ngày (Mục 4.3)

**Ngày:** 2026-12-17
**Phạm vi:** Tính năng 4.3 — Hoàn tất đơn `BOOKED` (áp dụng mã ưu đãi `PAW10` không bắt buộc, tính `discount`, `finalAmount`, ghi `completedDate = TODAY`), báo cáo công suất và doanh thu theo ngày `D`, cùng giao diện React hoàn tất đơn và xem báo cáo.

---

## 1. Mục đích và Bối cảnh

Hệ thống PawCare Clinic hiện đã hoàn thiện các tính năng lọc theo tên/trạng thái, huỷ đơn (`4.1`) và đổi ngày nhận chuồng kèm lịch sử (`4.2`). Trong bảng `stays` ở `pawcare-clinic/database/init.sql`, ba cột `discount`, `final_amount` và `completed_date` đã được tạo sẵn (kèm dữ liệu mẫu đã hoàn tất `#5 Max`, `#18 Mochi`, `#19 Bo`) nhưng chưa có API hoàn tất đơn, chưa có logic mã ưu đãi `PAW10`, và chưa có API/giao diện báo cáo theo ngày.

Đặc tả này bổ sung trọn vẹn tính năng **Hoàn tất đơn** và **Báo cáo theo ngày**, giữ nguyên toàn bộ chức năng sẵn có (`GET /api/stays`, `POST /api/stays`, `POST /api/stays/{id}/cancel`, `POST /api/stays/{id}/reschedule`, `GET /api/stays/{id}/history`).

---

## 2. Mục tiêu, Ngoài phạm vi và Nguyên tắc tránh vi phạm

### Mục tiêu (Goals)
- Bổ sung API hoàn tất đơn cho đơn `BOOKED`:
  - Chỉ hoàn tất đơn đang `BOOKED`; `CANCELLED` hoặc `COMPLETED` → `409 Conflict`; không tồn tại → `404 Not Found`; `{id}` không phải số → `400 Bad Request`.
  - Chỉ hoàn tất đơn đã tới ngày nhận chuồng (`checkInDate <= TODAY`); chưa tới (`checkInDate > TODAY`) → `409 Conflict`.
  - Tham số `loyaltyCode` không bắt buộc: không gửi hoặc rỗng/khoảng trắng → `discount = 0`.
  - Mã `PAW10` áp dụng cho đơn có `nights >= 2`: giảm `10%` của `totalPrice`, làm tròn đến đồng (`HALF_UP`), tối đa `100.000` VND.
  - Mã khác `PAW10`, hoặc dùng `PAW10` cho đơn `1` đêm (`nights < 2`) → `400 Bad Request`.
  - Tính `finalAmount = totalPrice + totalFee - discount`.
  - Lưu `discount`, `finalAmount`, đổi `status = COMPLETED`, ghi `completedDate = TODAY` (`2026-12-20`) và trả `200 OK` kèm đơn đã cập nhật.
  - Sau khi đơn chuyển `COMPLETED`, mọi yêu cầu huỷ hoặc đổi lịch đơn đó → `409 Conflict`.
- Bổ sung API báo cáo theo ngày `D`:
  - Thiếu ngày hoặc ngày sai định dạng / không hợp lệ (ví dụ `2026-02-31`) → `400 Bad Request`.
  - Công suất: số đơn `BOOKED` có `checkInDate == D`, tách riêng `SMALL` và `LARGE`, kèm số chỗ còn trống trên sức chứa `4` chỗ mỗi loại.
  - Doanh thu: tổng hợp các đơn `COMPLETED` có `completedDate == D` gồm: số đơn, tổng `totalPrice`, tổng `totalFee`, tổng `discount`, tổng `finalAmount`.
- Cập nhật giao diện React:
  - Có thao tác hoàn tất đơn (nhập mã ưu đãi tuỳ chọn) và hiển thị thông tin hoàn tất (`Giảm giá`, `Thực thu`, `Ngày hoàn tất`).
  - Có khu vực xem báo cáo công suất & doanh thu theo ngày trên giao diện.

### Ngoài phạm vi (Non-Goals)
- Thêm các mã ưu đãi khác ngoài `PAW10` hoặc bảng quản lý mã khuyến mãi trong MySQL.
- Báo cáo theo khoảng nhiều ngày hoặc xuất file CSV/Excel.
- Thay đổi `PAWCARE_TODAY` (`2026-12-20`) hoặc sửa `pawcare-clinic/database/init.sql`.

### Điều tuyệt đối tránh (Anti-Goals)
- Dùng `LocalDate.now()` của máy thay vì `StayService.getToday()` (`PAWCARE_TODAY`) khi kiểm tra điều kiện ngày nhận chuồng hoặc ghi `completedDate`.
- Cho phép áp `PAW10` lên đơn `1` đêm hoặc vượt quá mức trần `100.000` VND.
- Để báo cáo doanh thu lọc theo `checkInDate` thay vì `completedDate` (theo đề bài: doanh thu tính các đơn `COMPLETED` có ngày hoàn tất `= D`).
- Thiếu xử lý `MissingServletRequestParameterException` hoặc bỏ `{"error": "..."}` khi thiếu tham số `date` ở API báo cáo.

---

## 3. Ràng buộc chung của hệ thống

- Ngày hiện tại của hệ thống là `TODAY = 2026-12-20` (đọc từ `PAWCARE_TODAY` trong `.env`), không sửa giá trị này.
- Giá chuồng: `SMALL` = `200.000` VND/đêm, `LARGE` = `250.000` VND/đêm.
- Sức chứa tối đa: `4` đơn `BOOKED` có cùng ngày nhận chuồng cho mỗi loại chuồng (`SMALL` và `LARGE` tính riêng).
- Định dạng phản hồi lỗi: `{"error": "..."}` với mã `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái hoặc quy tắc nghiệp vụ).
- Mọi tên tệp, lớp, biến, hàm, bảng, cột mới đặt bằng tiếng Anh có nghĩa.
- Bảng `stays` đã có đủ các cột `discount`, `final_amount`, `completed_date`; không cần thay đổi lược đồ MySQL.

---

## 4. Các phương án đã cân nhắc

### 4.1 Đường dẫn API hoàn tất đơn & báo cáo theo ngày
1. **`POST /api/stays/{id}/complete` và `GET /api/reports/daily?date=YYYY-MM-DD`** *(Đề xuất chọn)*
   - **Đánh đổi:** Tạo thêm `ReportController` riêng cho `/api/reports` thay vì nhét chung vào `StayController`.
   - **Lý do chọn:** `POST /api/stays/{id}/complete` đồng bộ hoàn toàn với `/cancel` và `/reschedule` trong `StayController`; `GET /api/reports/daily` tách rõ nhóm nghiệp vụ báo cáo theo REST resource (`/api/reports/daily`), hoạt động sẵn với `CorsConfig` (`/api/**`).
2. **Đặt báo cáo trong `GET /api/stays/report?date=...`**
   - **Đánh đổi:** Có thể gộp chung controller nhưng dễ lẫn với tài nguyên danh sách đơn `/api/stays`.

### 4.2 Chuẩn hoá mã ưu đãi `loyaltyCode` và xử lý body rỗng
1. **Cho phép `@RequestBody(required = false) CompleteStayRequest request`, trim khoảng trắng 2 đầu, so khớp chính xác `"PAW10"`** *(Đề xuất chọn)*
   - **Đánh đổi:** Mã chữ thường như `"paw10"` sẽ bị xem là mã sai (`400`) thay vì tự đổi hoa.
   - **Lý do chọn:** Người dùng/công cụ test có thể gọi `POST /api/stays/{id}/complete` không truyền body hoặc truyền `{}` / `{"loyaltyCode": ""}` đều hoạt động (`discount = 0`), khoảng trắng vô tình gõ hai đầu (`" PAW10 "`) được làm sạch, còn mã khác `"PAW10"` (như `"PAW20"`, `"INVALID"`, `"paw10"`) trả `400` đúng quy tắc.
2. **Tự chuyển `.toUpperCase(Locale.ROOT)` trước khi kiểm tra `"PAW10"`**
   - **Đánh đổi:** Chấp nhận `"paw10"`, nhưng nếu một ca kiểm thử coi mã sai chữ hoa/thường là `400` thì sẽ không khớp.

### 4.3 Thứ tự kiểm tra lỗi ở `POST /api/stays/{id}/complete`
1. **Tìm đơn (`404`) → Trạng thái `BOOKED` & đã tới ngày nhận `checkInDate <= TODAY` (`409`) → Hợp lệ `loyaltyCode` & điều kiện `nights >= 2` (`400`)** *(Đề xuất chọn)*
   - **Lý do chọn:** Nếu đơn đã `CANCELLED`/`COMPLETED` hoặc chưa tới ngày nhận chuồng thì luôn trả `409` dứt khoát trước khi xét mã ưu đãi; riêng lỗi cú pháp JSON hỏng (`{bad`) vẫn được `GlobalExceptionHandler` chặn trước ở mức `400`.
2. **Kiểm tra `loyaltyCode` (`400`) trước trạng thái/ngày (`409`)**
   - **Đánh đổi:** Không kiểm tra được điều kiện `nights >= 2` của `PAW10` trước khi tải `Stay`, dẫn đến tách lẻ hai chỗ kiểm tra `400`.

### 4.4 Hiển thị UI cho hoàn tất đơn và báo cáo ngày
1. **Bảng đơn hiển thị thêm `Giảm giá`, `Thực thu`, `Ngày hoàn tất` (bọc scroll ngang `.table-wrap`); panel Hoàn tất đơn mở chung vùng thao tác (đóng lẫn nhau với panel Đổi ngày); Card Báo cáo ngày riêng bên dưới có mặc định ngày `TODAY` và tự cập nhật khi hoàn tất/huỷ/tạo/đổi lịch** *(Đề xuất chọn)*
   - **Lý do chọn:** Phù hợp bố cục từng card hiện có của `App.jsx`, người dùng thấy ngay số tiền `discount`, `finalAmount`, `completedDate` trên bảng sau khi hoàn tất và theo dõi công suất/doanh thu ngay trên trang.

---

## 5. Thiết kế chi tiết

### 5.1 Backend API & Nghiệp vụ

#### A. `POST /api/stays/{id}/complete`
- **DTO Request (`com.pawcare.dto.CompleteStayRequest`):**
  - Trường `private String loyaltyCode;` kèm getter/setter.
- **Controller (`StayController.completeStay`):**
  - `@PostMapping("/{id}/complete")`
  - Nhận `@PathVariable Long id` và `@RequestBody(required = false) CompleteStayRequest request`.
  - Trả về `ResponseEntity.ok(Map.of("stay", stayService.completeStay(id, request)))` (`200 OK`).
- **Service (`StayService.completeStay(Long id, CompleteStayRequest request)`):**
  - Đánh dấu `@Transactional`.
  - **Hằng số mới:** `public static final String LOYALTY_CODE_PAW10 = "PAW10";`, `public static final int MAX_LOYALTY_DISCOUNT = 100_000;`.
  - **Bước 1 – Tìm đơn:** `Stay stay = findStayOrThrow(id);` (không thấy → `404` `{"error": "Stay not found"}`).
  - **Bước 2 – Kiểm tra điều kiện trạng thái & ngày nhận (`409`):**
    - Nếu `stay.getStatus() != StayStatus.BOOKED` → `409` `{"error": "Only BOOKED stays can be completed"}`.
    - `LocalDate today = getToday();`
    - Nếu `stay.getCheckInDate().isAfter(today)` → `409` `{"error": "Cannot complete a stay before its check-in date"}`.
  - **Bước 3 – Kiểm tra mã ưu đãi & tính giảm giá (`400`):**
    - `String code = (request == null || request.getLoyaltyCode() == null) ? "" : request.getLoyaltyCode().trim();`
    - Nếu `code.isEmpty()` → `discount = 0`.
    - Ngược lại:
      - Nếu `!LOYALTY_CODE_PAW10.equals(code)` → `400` `{"error": "Invalid loyalty code"}`.
      - Nếu `stay.getNights() < 2` → `400` `{"error": "PAW10 requires at least 2 nights"}`.
      - Tính giảm `10%` làm tròn đến đồng:
        `int rawDiscount = BigDecimal.valueOf(stay.getTotalPrice()).multiply(BigDecimal.valueOf(10)).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).intValueExact();`
        `discount = Math.min(rawDiscount, MAX_LOYALTY_DISCOUNT);`
  - **Bước 4 – Tính thực thu & lưu:**
    - `int finalAmount = stay.getTotalPrice() + stay.getTotalFee() - discount;`
    - Cập nhật `stay.setDiscount(discount);`, `stay.setFinalAmount(finalAmount);`, `stay.setStatus(StayStatus.COMPLETED);`, `stay.setCompletedDate(today);`.
    - Trả về `stayRepository.save(stay);`.
- **Hệ quả sau hoàn tất:**
  - Khi đơn đã ở trạng thái `COMPLETED`, các hàm `cancelStay` và `rescheduleStay` đều kiểm tra `stay.getStatus() != StayStatus.BOOKED` và trả `409`.
- **Ví dụ JSON thành công (`200 OK`, đơn `#14 Rex` dùng `PAW10` giảm chạm trần `100.000`):**
  ```json
  {
    "stay": {
      "id": 14,
      "petName": "Rex",
      "ownerName": "Cao Minh Tri",
      "kennelType": "LARGE",
      "checkInDate": "2026-12-16",
      "nights": 5,
      "totalPrice": 1250000,
      "status": "COMPLETED",
      "rescheduleCount": 0,
      "totalFee": 0,
      "discount": 100000,
      "finalAmount": 1150000,
      "completedDate": "2026-12-20"
    }
  }
  ```

#### B. `GET /api/reports/daily?date=YYYY-MM-DD`
- **Repository (`StayRepository`):**
  - Thêm `List<Stay> findByStatusAndCompletedDate(StayStatus status, LocalDate completedDate);`.
- **DTOs (`com.pawcare.dto.DailyReportResponse` cùng các lớp con/DTO phụ):**
  - `DailyReportResponse`: `LocalDate date`, `CapacityReport capacity`, `RevenueReport revenue`.
  - `CapacityReport`: `int maxPerType` (`4`), `KennelCapacityReport small`, `KennelCapacityReport large`.
  - `KennelCapacityReport`: `int booked`, `int available`.
  - `RevenueReport`: `int completedCount`, `long totalPrice`, `long totalFee`, `long totalDiscount`, `long totalFinalAmount`.
- **Exception Handling (`GlobalExceptionHandler`):**
  - Bổ sung `@ExceptionHandler(MissingServletRequestParameterException.class)` trả `400 Bad Request` với `ApiErrorResponse` để đảm bảo mọi thiếu sót tham số bắt buộc luôn dùng đúng dạng `{"error": "..."}`.
- **Controller (`com.pawcare.controller.ReportController`):**
  - `@RestController`, `@RequestMapping("/api/reports")`
  - `@GetMapping("/daily")` nhận `@RequestParam(required = false) String date` → gọi `stayService.getDailyReport(date)`.
- **Service (`StayService.getDailyReport(String rawDate)`):**
  - `@Transactional(readOnly = true)`
  - `LocalDate reportDate = parseStrictDate(rawDate, "date");` (thiếu `date`, rỗng, sai định dạng, hoặc ngày không tồn tại như `2026-02-31` → `400` `{"error": "..."}`).
  - **Công suất ngày `reportDate`:**
    - `int smallBooked = (int) stayRepository.countByCheckInDateAndKennelTypeAndStatus(reportDate, KennelType.SMALL, StayStatus.BOOKED);`
    - `int largeBooked = (int) stayRepository.countByCheckInDateAndKennelTypeAndStatus(reportDate, KennelType.LARGE, StayStatus.BOOKED);`
    - `smallAvailable = Math.max(0, MAX_CAPACITY_PER_TYPE - smallBooked);`
    - `largeAvailable = Math.max(0, MAX_CAPACITY_PER_TYPE - largeBooked);`
  - **Doanh thu ngày `reportDate`:**
    - `List<Stay> completedStays = stayRepository.findByStatusAndCompletedDate(StayStatus.COMPLETED, reportDate);`
    - Cộng tổng từ `completedStays`: `completedCount = completedStays.size()`, `totalPrice`, `totalFee`, `totalDiscount`, `totalFinalAmount` (khi không có đơn nào đều trả `0`).
- **Ví dụ JSON thành công (`200 OK`, với `date=2026-12-19` trên dữ liệu mẫu `init.sql`):**
  ```json
  {
    "date": "2026-12-19",
    "capacity": {
      "maxPerType": 4,
      "small": { "booked": 1, "available": 3 },
      "large": { "booked": 1, "available": 3 }
    },
    "revenue": {
      "completedCount": 2,
      "totalPrice": 650000,
      "totalFee": 60000,
      "totalDiscount": 40000,
      "totalFinalAmount": 670000
    }
  }
  ```

### 5.2 Cơ sở dữ liệu (MySQL)
- Không thay đổi `pawcare-clinic/database/init.sql` và không cần thêm bảng mới.
- Bảng `stays` đã có sẵn các cột `discount`, `final_amount`, `completed_date`.

### 5.3 Giao diện Frontend (React)

#### A. API Client (`pawcare-clinic/frontend/src/api/staysApi.js`)
- Thêm `completeStay(id, loyaltyCode = "")`:
  - Nếu `loyaltyCode` có giá trị (hoặc luôn gửi `{ loyaltyCode }`): gọi ``fetch(`/api/stays/${id}/complete`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ loyaltyCode }) })`` qua `parseResponse`.
- Thêm `fetchDailyReport(date)`:
  - Xây query `URLSearchParams`: nếu `date` khác `""` thì append `date`, gọi `/api/reports/daily` (kèm `?${params}` nếu có) qua `parseResponse`.

#### B. Giao diện (`pawcare-clinic/frontend/src/App.jsx` & `styles.css`)
- **Bảng danh sách đơn (bọc trong `.table-wrap` có `overflow-x: auto`):**
  - Bổ sung 3 cột sau `Số lần đổi`: `Giảm giá`, `Thực thu`, `Ngày hoàn tất`.
  - Hiển thị `(stay.discount || 0).toLocaleString("vi-VN")`, `stay.status === "COMPLETED" ? stay.finalAmount.toLocaleString("vi-VN") : "—"`, `stay.completedDate || "—"`.
  - Ở cột `Thao tác`: với dòng `BOOKED` thêm nút `"Hoàn tất"` (khoá khi `isCompleting || cancellingIds.has(stay.id)` hoặc dùng khóa theo tác vụ đang chạy); khi huỷ thành công một đơn đang mở form hoàn tất thì tự đóng form hoàn tất đó.
- **Panel Hoàn tất đơn (mở khi bấm `"Hoàn tất"` ở một dòng `BOOKED`, đóng panel Đổi ngày nếu đang mở):**
  - Hiển thị thông tin đơn (`#<id> - <petName>`, ngày nhận, số đêm, tổng tiền phòng, tổng phí đổi).
  - Form gồm `<input type="text" placeholder="Mã ưu đãi (không bắt buộc, VD: PAW10)" value={loyaltyCode} onChange={...} />`, nút `"Xác nhận hoàn tất"` (khoá trong lúc submit), nút `"Đóng"`.
  - Khi thành công: hiện banner `{ type: "ok", text: ... }` kèm giảm giá & thực thu, đóng panel, cập nhật `historyPanel` nếu đang xem đúng đơn đó, tải lại danh sách đơn (giữ nguyên bộ lọc) và làm mới báo cáo nếu `reportDate` đang có dữ liệu.
  - Khi lỗi (`400`/`404`/`409`): hiện banner `{ type: "err", text: err.message }`.
- **Card Báo cáo theo ngày (`Báo cáo công suất và doanh thu theo ngày`):**
  - Khởi tạo `reportDate` theo `healthData.today` (`2026-12-20`) ngay lần tải đầu tiên và gọi `fetchDailyReport(healthData.today)` để hiển thị ngay báo cáo ngày hệ thống; người dùng có thể đổi ngày trong `<input type="date" />` và bấm `"Xem báo cáo"` (cho phép nhập/xoá ngày để kiểm tra ca báo cáo thiếu ngày `400` nếu không ép `required` hoặc giữ ô chọn ngày sạch).
  - **Quyết định UI ô ngày báo cáo:** Không đặt `required` trên `<input type="date" />` của báo cáo để khi người dùng xoá trống ngày và bấm `"Xem báo cáo"`, giao diện vẫn gửi request và hiển thị thông báo lỗi từ server (`400`) đúng như yêu cầu test thiếu ngày.
  - Hiển thị rõ 2 khối trong card báo cáo:
    - **Công suất ngày `<report.date>`:** bảng/dòng `SMALL` (`Booked: X`, `Còn trống: Y / 4`) và `LARGE` (`Booked: X`, `Còn trống: Y / 4`).
    - **Doanh thu ngày `<report.date>`:** số đơn hoàn tất, tổng `totalPrice`, tổng `totalFee`, tổng `discount`, tổng `finalAmount` (định dạng `vi-VN` + `VND`).
  - Mỗi khi tạo đơn, huỷ đơn, đổi ngày hoặc hoàn tất đơn thành công, nếu đang hiển thị báo cáo cho một ngày hợp lệ thì tự tải lại báo cáo ngày đó để số liệu luôn khớp với DB.

---

## 6. Các quyết định đã chốt và phần để mở cho bước triển khai

### Các lựa chọn thiết kế đã chốt trong đặc tả (bạn có thể điều chỉnh nếu muốn)
1. **Đường dẫn API:** `POST /api/stays/{id}/complete` (`{"stay": ...}`) và `GET /api/reports/daily?date=YYYY-MM-DD` (trong `ReportController`).
2. **Xử lý `loyaltyCode`:** Không bắt buộc (`null` / rỗng / khoảng trắng → `discount = 0`); sau `.trim()`, so khớp đúng chữ hoa `"PAW10"` (chữ thường `"paw10"` hoặc mã khác → `400`).
3. **Thứ tự kiểm tra lỗi ở `completeStay`:** `404` (tồn tại) → `409` (`BOOKED` và `checkInDate <= TODAY`) → `400` (`loyaltyCode` hợp lệ `"PAW10"` và `nights >= 2`).
4. **Cấu trúc JSON báo cáo ngày:** Dùng các trường `date`, `capacity: { maxPerType, small: { booked, available }, large: { booked, available } }`, `revenue: { completedCount, totalPrice, totalFee, totalDiscount, totalFinalAmount }`.
5. **Giao diện ô ngày báo cáo:** Cho phép gửi khi để trống ngày (không gắn `required`) để thấy được phản hồi lỗi `400` khi thiếu ngày trực tiếp trên UI.

### Phần để mở cho bước lập kế hoạch & cài đặt (Builder)
- Tên lớp và phương thức test chi tiết (JUnit 5 + MockMvc / Mockito + `node:test`).
- Tinh chỉnh CSS trong `pawcare-clinic/frontend/src/styles.css` cho `.table-wrap` và thẻ lưới thống kê báo cáo (`.report-grid`).
- Câu chữ chi tiết trong trường `"error"` miễn tuân thủ định dạng `{"error": "..."}` và đúng mã HTTP `400`, `404`, `409`.
