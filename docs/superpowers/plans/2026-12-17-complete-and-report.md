# Kế Hoạch Triển Khai: Hoàn Tất Đơn (Có Mã Ưu Đãi) và Báo Cáo Theo Ngày (Mục 4.3)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Mục tiêu:** Bổ sung API hoàn tất đơn `BOOKED` (hỗ trợ mã ưu đãi `PAW10` giảm `10%` tối đa `100.000` VND cho đơn `>= 2` đêm, tính `finalAmount`, ghi `completedDate = TODAY`), API báo cáo công suất & doanh thu theo ngày `D`, và cập nhật giao diện React để hoàn tất đơn và xem báo cáo ngày.

**Kiến trúc:** Mở rộng `StayService` và `StayController` với `POST /api/stays/{id}/complete` (`@Transactional`), tách `ReportController` cho `GET /api/reports/daily` dùng `countByCheckInDateAndKennelTypeAndStatus` kết hợp `findByStatusAndCompletedDate`, bổ sung xử lý `MissingServletRequestParameterException` ở `GlobalExceptionHandler`, và cập nhật `staysApi.js` + `App.jsx` với panel hoàn tất đơn, 3 cột hoàn tất trên bảng và card báo cáo theo ngày.

**Công nghệ:** Spring Boot 3.3.5 (Java 17, Spring Data JPA, JUnit 5, MockMvc), MySQL 8, React 18 + Vite 5, Node 24 (`node:test`).

**Đặc tả:** [2026-12-17-complete-and-report-design.md](../../specs/2026-12-17-complete-and-report-design.md)

---

## Global Constraints

- Ngày hiện tại của hệ thống là `TODAY = 2026-12-20` (đọc từ `PAWCARE_TODAY` trong `.env`), không sửa giá trị này.
- Giá chuồng: `SMALL` = `200.000` VND/đêm, `LARGE` = `250.000` VND/đêm; sức chứa tối đa `4` đơn `BOOKED` cho mỗi cặp `(kennelType, checkInDate)` (`SMALL` và `LARGE` tính riêng).
- Phản hồi lỗi dạng `{"error": "..."}` với mã `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái hoặc quy tắc).
- Mọi tên tệp, lớp, biến, hàm mới đặt bằng tiếng Anh có nghĩa; không sửa `pawcare-clinic/database/init.sql` và giữ nguyên toàn bộ chức năng mục `4.1`, `4.2`.
- **Môi trường chạy lệnh trên Windows:** Chạy Gradle backend test qua `subst P:` (`P:\pawcare-clinic\backend`) để tránh lỗi `@argfile` với đường dẫn Unicode khi gọi `.\gradlew.bat test`; dùng `npm.cmd` cho lệnh frontend.

## Review Focus

1. **Body rỗng, `{}`, hoặc `loyaltyCode` khoảng trắng vs `"paw10"` chữ thường khi gọi hoàn tất đơn:** Không truyền body, `{}` hoặc `"   "` phải hoàn tất với `discount = 0`, còn `"paw10"` chữ thường hoặc mã sai khác `"PAW10"` phải trả `400` `{"error": "..."}` — kiểm thử ở **Task 1**.
2. **Đơn giá cao giảm chạm trần `100.000` (`#14 Rex`: `1.250.000`), đơn có phí đổi (`#16 Pi`: `400.000 + fee 60.000`), làm tròn `HALF_UP` và chặn huỷ/đổi lịch sau `COMPLETED`:** Phải tính đúng `discount`, `finalAmount`, ghi `completedDate = TODAY` và khi gọi `cancelStay`/`rescheduleStay` sau đó phải trả `409` — kiểm thử ở **Task 1**.
3. **Đơn chưa tới ngày nhận (`#1 Milo`, `checkInDate > TODAY`), đơn `1` đêm (`#13 Coco`) dùng `PAW10`, và đơn `CANCELLED` (`#4 Kiki`) kèm mã sai:** Chưa tới ngày nhận trả `409`, `1` đêm + `PAW10` trả `400`, `CANCELLED` trả `409` — kiểm thử ở **Task 1**.
4. **Báo cáo ngày thiếu/sai `date` (`?date=` rỗng, không truyền `date`, `"2026-02-31"`), ngày 0 doanh thu (`2026-12-26`) và ngày nhiều đơn hoàn tất (`2026-12-19`):** Thiếu/sai `date` trả `400` `{"error": "..."}`; ngày không có đơn hoàn tất trả `0`; doanh thu lọc theo `completedDate` (không nhầm với `checkInDate`) — kiểm thử ở **Task 2**.
5. **Giao diện React đồng bộ báo cáo sau khi hoàn tất/tạo/huỷ/đổi lịch, khoá bấm đúp nút `"Xác nhận hoàn tất"`, và cho phép gửi thiếu ngày ở báo cáo để hiện lỗi `400`:** Không đặt `required` trên ô ngày báo cáo, ngăn stale response ở `fetchDailyReport` bằng `createRequestGate`, và làm mới báo cáo khi dữ liệu đơn đổi — kiểm thử ở **Task 3** & **Task 4**.

---

### Task 1: Cài đặt `CompleteStayRequest` và API `POST /api/stays/{id}/complete`

**Files:**
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/dto/CompleteStayRequest.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/controller/StayController.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceCompleteTest.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerCompleteTest.java`

**Interfaces:**
- Consumes: `StayService.findStayOrThrow`, `StayService.getToday`, `StayRepository.save`, `StayService.cancelStay`, `StayService.rescheduleStay`
- Produces:
  - `CompleteStayRequest.getLoyaltyCode() -> String`
  - `StayService.completeStay(Long id, CompleteStayRequest request) -> Stay`
  - `StayController.completeStay(@PathVariable Long id, @RequestBody(required = false) CompleteStayRequest request) -> ResponseEntity<Map<String, Stay>>`

- [ ] **Bước 1: Viết unit test thất bại trong `StayServiceCompleteTest.java`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceCompleteTest.java` kiểm tra đầy đủ với `TODAY = 2026-12-20`:
- `completeStay_withoutCodeSetsZeroDiscountAndComputesFinalAmount`: gọi với `null`, `{}` và `"   "` trên `#16 Pi` (`totalPrice=400000, totalFee=60000, checkInDate=2026-12-17`) → `status=COMPLETED`, `discount=0`, `finalAmount=460000`, `completedDate=2026-12-20`.
- `completeStay_withPaw10Applies10PercentWithFeeAndCap100000AndHalfUpRounding`:
  - `#3 Lucky` (`checkInDate=2026-12-20 == TODAY`, `2 nights`, `500000`, `fee=0`) với `" PAW10 "` → `discount=50000`, `finalAmount=450000`, `completedDate=2026-12-20`.
  - `#16 Pi` (`400000`, `fee=60000`, `2 nights`) với `"PAW10"` → `discount=40000`, `finalAmount=420000`.
  - `#14 Rex` (`1250000`, `5 nights`) với `"PAW10"` → `discount=100000` (chạm trần `100.000`), `finalAmount=1150000`.
  - Giá lẻ `1005` (`2 nights`) → `discount=101`; `1004` (`2 nights`) → `discount=100`.
- `completeStay_rejectsNonBookedAndFutureCheckInWith409AndBlocksLaterCancelOrReschedule`:
  - `#4 Kiki` (`CANCELLED`, kể cả kèm `"BAD"`) và `#5 Max` (`COMPLETED`) → `409`.
  - `#1 Milo` (`checkInDate=2026-12-25 > TODAY`) → `409`.
  - Sau khi hoàn tất thành công `#3 Lucky`, gọi `cancelStay(3L)` và `rescheduleStay(3L, ...)` đều ném `ApiException` `409`.
- `completeStay_rejectsInvalidCodeLowercaseAndOneNightWith400AndMissingWith404`:
  - `"PAW20"` và `"paw10"` trên `#3 Lucky` → `400`.
  - `#13 Coco` (`1 night`, `BOOKED`, `2026-12-18`) với `"PAW10"` → `400` (nhưng không nhập mã thì `200`, `finalAmount=200000`).
  - `999L` → `404`.

- [ ] **Bước 2: Viết controller test thất bại trong `StayControllerCompleteTest.java`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerCompleteTest.java` (`@WebMvcTest(StayController.class)`):
- `POST /api/stays/14/complete` với `{"loyaltyCode":"PAW10"}` → `200`, `$.stay.status == "COMPLETED"`, `$.stay.discount == 100000`, `$.stay.finalAmount == 1150000`.
- `POST /api/stays/3/complete` **không truyền body** → `200`, gọi `stayService.completeStay(eq(3L), isNull())`.
- `POST /api/stays/13/complete` (`400`), `POST /api/stays/1/complete` (`409`), `POST /api/stays/999/complete` (`404`), `POST /api/stays/abc/complete` (`400`), `POST /api/stays/3/complete` với `{bad` (`400`) → trả đúng mã lỗi + `$.error`.

- [ ] **Bước 3: Chạy test mới để xác nhận FAIL (`RED`)**

```powershell
subst P: "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit"; try { Push-Location "P:\pawcare-clinic\backend"; .\gradlew.bat test --tests "*CompleteTest" 2>&1; Pop-Location } finally { subst P: /D }
```
Kỳ vọng: FAIL (`CompleteStayRequest` và `completeStay` chưa tồn tại).

- [ ] **Bước 4: Tạo `CompleteStayRequest` và cài `completeStay` trong `StayService` & `StayController`**

- Tạo `CompleteStayRequest.java` với `private String loyaltyCode;`, getter/setter.
- Trong `StayService.java`:
  - Thêm hằng số `public static final String LOYALTY_CODE_PAW10 = "PAW10";`, `public static final int MAX_LOYALTY_DISCOUNT = 100_000;`.
  - Cài `@Transactional public Stay completeStay(Long id, CompleteStayRequest request)`:
    - `findStayOrThrow(id)` (`404`).
    - Kiểm tra `status == StayStatus.BOOKED` (`409`) và `!stay.getCheckInDate().isAfter(today)` (`409`).
    - Chuẩn hoá `code = (request == null || request.getLoyaltyCode() == null) ? "" : request.getLoyaltyCode().trim()`.
    - Nếu `!code.isEmpty()`: kiểm tra `"PAW10".equals(code)` (`400` nếu sai), kiểm tra `stay.getNights() >= 2` (`400` nếu `1` đêm), tính `10%` `HALF_UP` và `Math.min(..., MAX_LOYALTY_DISCOUNT)`.
    - Tính `finalAmount = stay.getTotalPrice() + stay.getTotalFee() - discount`, cập nhật `discount`, `finalAmount`, `status = COMPLETED`, `completedDate = today`, trả `stayRepository.save(stay)`.
- Trong `StayController.java`: thêm `@PostMapping("/{id}/complete") public ResponseEntity<Map<String, Stay>> completeStay(@PathVariable Long id, @RequestBody(required = false) CompleteStayRequest request)`.

- [ ] **Bước 5: Chạy toàn bộ test backend để xác nhận PASS (`GREEN`)**

```powershell
subst P: "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit"; try { Push-Location "P:\pawcare-clinic\backend"; .\gradlew.bat test 2>&1; Pop-Location } finally { subst P: /D }
```
Kỳ vọng: PASS toàn bộ.

- [ ] **Bước 6: Commit Task 1**

```powershell
git add pawcare-clinic/backend/src/main/java/com/pawcare/dto/CompleteStayRequest.java pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java pawcare-clinic/backend/src/main/java/com/pawcare/controller/StayController.java pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceCompleteTest.java pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerCompleteTest.java
git commit -m "feat(backend): add stay complete endpoint with PAW10 discount"
```

---

### Task 2: Cài đặt `DailyReportResponse`, `ReportController` và xử lý thiếu tham số (`400`)

**Files:**
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/dto/DailyReportResponse.java`
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/controller/ReportController.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/repository/StayRepository.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/exception/GlobalExceptionHandler.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceReportTest.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/controller/ReportControllerTest.java`

**Interfaces:**
- Consumes: `StayService.parseStrictDate`, `StayRepository.countByCheckInDateAndKennelTypeAndStatus`, `StayRepository.findByStatusAndCompletedDate`
- Produces:
  - `StayRepository.findByStatusAndCompletedDate(StayStatus status, LocalDate completedDate) -> List<Stay>`
  - `DailyReportResponse(LocalDate date, CapacityReport capacity, RevenueReport revenue)` (với nested static classes `CapacityReport`, `KennelCapacityReport`, `RevenueReport`)
  - `StayService.getDailyReport(String rawDate) -> DailyReportResponse`
  - `ReportController.getDailyReport(@RequestParam(required = false) String date) -> ResponseEntity<DailyReportResponse>`
  - `GlobalExceptionHandler.handleMissingRequestParam(MissingServletRequestParameterException ex) -> ResponseEntity<ApiErrorResponse>`

- [ ] **Bước 1: Viết unit test thất bại trong `StayServiceReportTest.java`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceReportTest.java`:
- `getDailyReport_aggregatesCapacityAndRevenueForCompletedDate`: với `date = "2026-12-19"`, stub `smallBooked=1`, `largeBooked=1`, `findByStatusAndCompletedDate(COMPLETED, 2026-12-19)` trả `[#18 Mochi (400000, 60000, 40000, 420000), #19 Bo (250000, 0, 0, 250000)]` → `capacity.small={booked:1, available:3}`, `capacity.large={booked:1, available:3}`, `revenue={completedCount:2, totalPrice:650000, totalFee:60000, totalDiscount:40000, totalFinalAmount:670000}`.
- `getDailyReport_handlesFullCapacityAndZeroRevenue`: với `date = "2026-12-26"`, `smallBooked=4`, `largeBooked=0`, `completedStays=[]` → `small.available=0`, `large.available=4`, toàn bộ trường `revenue = 0`.
- `getDailyReport_rejectsNullBlankBadFormatAndInvalidCalendarDateWith400`: `null`, `""`, `"   "`, `"2026/12/20"`, `"2026-02-31"` → `ApiException` `400`.

- [ ] **Bước 2: Viết controller test thất bại trong `ReportControllerTest.java`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/controller/ReportControllerTest.java` (`@WebMvcTest(ReportController.class)`):
- `GET /api/reports/daily?date=2026-12-19` → `200`, kiểm tra JSON `$.date`, `$.capacity.maxPerType == 4`, `$.capacity.small.booked`, `$.capacity.small.available`, `$.capacity.large.booked`, `$.revenue.completedCount`, `$.revenue.totalPrice`, `$.revenue.totalFee`, `$.revenue.totalDiscount`, `$.revenue.totalFinalAmount`.
- `GET /api/reports/daily` (thiếu `date`), `GET /api/reports/daily?date=` (rỗng), `GET /api/reports/daily?date=2026-02-31` → `400`, `$.error` không rỗng.

- [ ] **Bước 3: Chạy test mới để xác nhận FAIL (`RED`)**

```powershell
subst P: "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit"; try { Push-Location "P:\pawcare-clinic\backend"; .\gradlew.bat test --tests "*Report*Test" 2>&1; Pop-Location } finally { subst P: /D }
```
Kỳ vọng: FAIL (`DailyReportResponse`, `ReportController`, `getDailyReport` chưa tồn tại).

- [ ] **Bước 4: Cài đặt `DailyReportResponse`, `StayRepository`, `StayService.getDailyReport`, `ReportController` và `GlobalExceptionHandler`**

- `StayRepository.java`: thêm `List<Stay> findByStatusAndCompletedDate(StayStatus status, LocalDate completedDate);`.
- `DailyReportResponse.java`: tạo DTO bất biến với `date`, `capacity` (`maxPerType`, `small`, `large`), `revenue` (`completedCount`, `totalPrice`, `totalFee`, `totalDiscount`, `totalFinalAmount`).
- `StayService.java`: thêm `@Transactional(readOnly = true) public DailyReportResponse getDailyReport(String rawDate)` dùng `parseStrictDate(rawDate, "date")` và tổng hợp bằng `long`.
- `ReportController.java`: `@RestController`, `@RequestMapping("/api/reports")`, `@GetMapping("/daily")` nhận `@RequestParam(required = false) String date`.
- `GlobalExceptionHandler.java`: thêm `@ExceptionHandler(MissingServletRequestParameterException.class)` trả `400` `{"error": ex.getParameterName() + " is required"}`.

- [ ] **Bước 5: Chạy toàn bộ test backend để xác nhận PASS (`GREEN`)**

```powershell
subst P: "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit"; try { Push-Location "P:\pawcare-clinic\backend"; .\gradlew.bat test 2>&1; Pop-Location } finally { subst P: /D }
```
Kỳ vọng: PASS toàn bộ.

- [ ] **Bước 6: Commit Task 2**

```powershell
git add pawcare-clinic/backend/src/main/java/com/pawcare/dto/DailyReportResponse.java pawcare-clinic/backend/src/main/java/com/pawcare/controller/ReportController.java pawcare-clinic/backend/src/main/java/com/pawcare/repository/StayRepository.java pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java pawcare-clinic/backend/src/main/java/com/pawcare/exception/GlobalExceptionHandler.java pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceReportTest.java pawcare-clinic/backend/src/test/java/com/pawcare/controller/ReportControllerTest.java
git commit -m "feat(backend): add daily capacity and revenue report endpoint"
```

---

### Task 3: Cập nhật Frontend API Client (`staysApi.js`) và Giao diện React (`App.jsx`, `styles.css`)

**Files:**
- Modify: `pawcare-clinic/frontend/src/api/staysApi.js`
- Modify: `pawcare-clinic/frontend/src/api/staysApi.test.mjs`
- Modify: `pawcare-clinic/frontend/src/App.jsx`
- Modify: `pawcare-clinic/frontend/src/styles.css`

**Interfaces:**
- Consumes: `POST /api/stays/{id}/complete`, `GET /api/reports/daily?date=...`, `createRequestGate` (`src/utils/inFlightLock.js`)
- Produces:
  - `completeStay(id, loyaltyCode = "") -> Promise<{ stay: Stay }>`
  - `fetchDailyReport(date = "") -> Promise<DailyReportResponse>`

- [ ] **Bước 1: Mở rộng test thất bại trong `staysApi.test.mjs`**

Thêm 2 test vào `pawcare-clinic/frontend/src/api/staysApi.test.mjs`:
- `completeStay posts loyaltyCode and surfaces validation/conflict errors`: kiểm tra `POST /api/stays/14/complete` gửi `{"loyaltyCode":"PAW10"}`, và trường hợp lỗi `400` (`PAW10 requires at least 2 nights`).
- `fetchDailyReport requests /api/reports/daily with optional date and surfaces 400`: kiểm tra `fetchDailyReport("2026-12-19")` → `/api/reports/daily?date=2026-12-19`, `fetchDailyReport("")` → `/api/reports/daily`, và lỗi `400`.

- [ ] **Bước 2: Chạy test Node để xác nhận FAIL (`RED`)**

```powershell
Push-Location "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit\pawcare-clinic\frontend"; node --test src/api/staysApi.test.mjs 2>&1; Pop-Location
```
Kỳ vọng: FAIL (`completeStay` và `fetchDailyReport` chưa được export).

- [ ] **Bước 3: Cài `completeStay` và `fetchDailyReport` trong `staysApi.js` và chạy lại test**

- Trong `pawcare-clinic/frontend/src/api/staysApi.js`: thêm `completeStay(id, loyaltyCode = "")` và `fetchDailyReport(date = "")` (dùng `URLSearchParams`).
- Chạy `node --test src/api/staysApi.test.mjs src/utils/inFlightLock.test.mjs` → PASS.

- [ ] **Bước 4: Cập nhật `App.jsx` và `styles.css`**

- Trong `pawcare-clinic/frontend/src/App.jsx`:
  - Bọc bảng danh sách trong `<div className="table-wrap">`, bổ sung 3 cột `Giảm giá`, `Thực thu`, `Ngày hoàn tất`.
  - Ở cột `Thao tác`: với `stay.status === "BOOKED"` thêm nút `"Hoàn tất"` (khoá khi đang hoàn tất/huỷ/đổi lịch dòng đó); khi mở `"Hoàn tất"` thì đóng panel `"Đổi ngày"` (và ngược lại); khi huỷ thành công đơn đang mở panel hoàn tất thì tự đóng panel đó.
  - Panel Hoàn tất đơn: hiển thị thông tin đơn, `<input type="text" placeholder="Mã ưu đãi (không bắt buộc, VD: PAW10)" ... />`, nút `"Xác nhận hoàn tất"` (khoá bằng `isCompletingRef` + `isCompleting`) và `"Đóng"`. Khi thành công hiện banner `Đã hoàn tất đơn #<id> — Giảm: <discount> VND, Thực thu: <finalAmount> VND`, cập nhật `historyPanel` nếu đang mở cùng đơn, gọi `refreshList()` và làm mới báo cáo ngày đang xem.
  - Card Báo cáo theo ngày: khởi tạo `reportDate` theo `healthData.today` ở lần tải đầu tiên và tự tải báo cáo ngày đó; form gồm `<input type="date" value={reportDate} onChange={...} />` (không đặt `required` để gửi được cả ca thiếu ngày `400`) và nút `"Xem báo cáo"`, dùng `createRequestGate()` chống response cũ ghi đè; hiển thị 2 khối Công suất (`SMALL`, `LARGE`, còn trống / `4`) và Doanh thu (`completedCount`, `totalPrice`, `totalFee`, `totalDiscount`, `totalFinalAmount`); tự làm mới báo cáo đang hiển thị sau khi tạo/huỷ/đổi lịch/hoàn tất đơn.
- Trong `pawcare-clinic/frontend/src/styles.css`: thêm `.table-wrap { overflow-x: auto; }` và `.report-grid` / `.report-box` trình bày rõ công suất & doanh thu.

- [ ] **Bước 5: Chạy toàn bộ test và build frontend**

```powershell
Push-Location "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit\pawcare-clinic\frontend"; node --test src/api/staysApi.test.mjs src/utils/inFlightLock.test.mjs; npm.cmd run build; Pop-Location
```
Kỳ vọng: PASS toàn bộ test và `vite build` thành công.

- [ ] **Bước 6: Commit Task 3**

```powershell
git add pawcare-clinic/frontend/src/api/staysApi.js pawcare-clinic/frontend/src/api/staysApi.test.mjs pawcare-clinic/frontend/src/App.jsx pawcare-clinic/frontend/src/styles.css
git commit -m "feat(frontend): add complete stay panel and daily report view"
```

---

### Task 4: Kiểm thử tích hợp thực tế với MySQL (`init.sql`), Backend và React UI

**Files:**
- Kiểm chứng trực tiếp (không sửa tệp): `pawcare-clinic/database/init.sql`, backend `:8080`, frontend `:5173`.

- [ ] **Bước 1: Nạp lại `init.sql` và khởi động Backend + Frontend**

- Dừng backend, chạy `pawcare-clinic/database/init.sql` trên MySQL, bật lại backend (`.\gradlew.bat bootRun`) và frontend (`npm.cmd run dev`).

- [ ] **Bước 2: Kiểm thử các ca API thật (phục vụ mục 4 trong `submission.md`)**

- Hoàn tất có `PAW10`: `POST /api/stays/16/complete` `{"loyaltyCode":"PAW10"}` → `200`, `discount = 40000`, `finalAmount = 420000`, `completedDate = "2026-12-20"`.
- Giảm chạm mức `100.000`: `POST /api/stays/14/complete` `{"loyaltyCode":"PAW10"}` → `200`, `discount = 100000`, `finalAmount = 1150000`.
- Không nhập mã: `POST /api/stays/3/complete` (không body hoặc `{}`) → `200`, `discount = 0`, `finalAmount = 500000`.
- Mã sai hoặc đơn 1 đêm: `POST /api/stays/13/complete` `{"loyaltyCode":"PAW10"}` → `400`; `{"loyaltyCode":"INVALID"}` → `400`.
- Đơn chưa tới ngày nhận chuồng: `POST /api/stays/1/complete` → `409`.
- Đổi/huỷ sau khi hoàn tất: `POST /api/stays/14/cancel` và `POST /api/stays/14/reschedule` → `409`.
- Báo cáo một ngày: `GET /api/reports/daily?date=2026-12-19` → `200` (`small={1,3}`, `large={1,3}`, `revenue={2, 650000, 60000, 40000, 670000}`).
- Báo cáo thiếu/sai ngày: `GET /api/reports/daily` và `GET /api/reports/daily?date=2026-02-31` → `400`.

- [ ] **Bước 3: Kiểm thử giao diện React tại `http://localhost:5173`**

- Hoàn tất đơn trên UI (có và không có `PAW10`), kiểm tra cột `Giảm giá`, `Thực thu`, `Ngày hoàn tất` và số liệu card báo cáo tự cập nhật.
- Chọn ngày trong card báo cáo, xoá trống ngày bấm `"Xem báo cáo"` → hiện banner lỗi `400`.

- [ ] **Bước 4: Kiểm tra tổng thể trước khi hoàn tất**

- Backend: `.\gradlew.bat test` (qua `subst P:`) PASS toàn bộ.
- Frontend: `node --test src/api/staysApi.test.mjs src/utils/inFlightLock.test.mjs` và `npm.cmd run build` PASS.
- Git: `git status` sạch.
