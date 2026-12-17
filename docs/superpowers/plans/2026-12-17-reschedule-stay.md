# Kế Hoạch Triển Khai: Đổi Ngày Nhận Chuồng Có Tính Phí và Lưu Lịch Sử (Mục 4.2)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Mục tiêu:** Bổ sung tính năng đổi ngày nhận chuồng cho đơn `BOOKED` kèm tính phí theo số ngày báo trước (`0` / `15%` / `30%`), lưu lịch sử vào bảng MySQL `stay_reschedule_history`, cung cấp API đọc lịch sử và giao diện React (nút `"Đổi ngày"`, chỗ xem lịch sử bền vững sau khi tải lại trang).

**Kiến trúc:** Tạo JPA Entity `RescheduleHistory` (`stay_reschedule_history`, tự sinh bởi Hibernate `ddl-auto=update` mà không sửa `init.sql`), bổ sung `rescheduleStay` và `getStayHistory` có `@Transactional` trong `StayService` dùng `BigDecimal` làm tròn `HALF_UP` và DTO `RescheduleHistoryResponse` để tránh lỗi lazy proxy khi `open-in-view=false`, rồi cập nhật `staysApi.js` và `App.jsx` với panel đổi ngày và panel lịch sử.

**Công nghệ:** Spring Boot 3.3.5 (Java 17, Spring Data JPA, JUnit 5, MockMvc), MySQL 8, React 18 + Vite 5, Node 24 (`node:test`).

**Đặc tả:** [2026-12-17-reschedule-stay-design.md](../../specs/2026-12-17-reschedule-stay-design.md)

---

## Global Constraints

- Ngày hiện tại của hệ thống là `TODAY = 2026-12-20` (đọc từ `PAWCARE_TODAY` trong `.env`), không sửa giá trị này.
- Giá chuồng: `SMALL` = `200.000` VND/đêm, `LARGE` = `250.000` VND/đêm; sức chứa tối đa `4` đơn `BOOKED` cho mỗi cặp `(kennelType, checkInDate)` (`SMALL` và `LARGE` tính riêng).
- Lỗi trả về dạng `{"error": "..."}` với mã `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái hoặc quy tắc).
- Mọi tên tệp, lớp, biến, hàm, bảng, cột mới đặt bằng tiếng Anh có nghĩa.
- Không sửa `pawcare-clinic/database/init.sql`; không làm hỏng `GET /api/stays`, `POST /api/stays`, `POST /api/stays/{id}/cancel`.
- **Môi trường chạy lệnh trên Windows:** Chạy Gradle backend test qua `subst P:` (`P:\pawcare-clinic\backend`) để tránh lỗi `@argfile` với đường dẫn Unicode khi gọi `.\gradlew.bat test`; dùng `npm.cmd` cho lệnh frontend.

## Review Focus

1. **Đơn đã đổi đủ 2 lần (`#10 Tom`) hoặc đã qua ngày nhận (`#12 Gau`, `noticeDays < 0`) nhận ngày mới trùng ngày cũ hoặc hợp lệ:** Phải trả `409` (không bị lỗi trùng ngày cũ `400` che mất) — kiểm thử ở **Task 2**.
2. **Ngày mới sai định dạng, ngày lịch không có thật (`"2026-02-31"`), ngày trước `TODAY` (`"2026-12-19"`), bằng ngày nhận hiện tại, hoặc payload `{}`:** Tất cả phải trả `400` `{"error": "..."}` — kiểm thử ở **Task 2**.
3. **Làm tròn phí đến đồng (`HALF_UP`), cộng dồn `totalFee` qua 2 lần đổi trong cùng `TODAY = 2026-12-20` và thứ tự lịch sử:** Phải tính chính xác `0` / `15%` / `30%`, cộng dồn `totalFee`, lưu đủ 2 bản ghi theo thứ tự `id ASC` — kiểm thử ở **Task 2**.
4. **An toàn serialization khi `spring.jpa.open-in-view=false`:** `RescheduleHistoryResponse` chỉ mang `stayId` (`Long`) thay vì tham chiếu proxy `Stay` để không gây `LazyInitializationException` khi serialize JSON — kiểm thử ở **Task 1** & **Task 2**.
5. **Giữ bộ lọc hiện tại, khoá nút khi đang gửi đổi lịch và giữ lịch sử sau `F5` trên React UI:** Tải lại danh sách phải giữ nguyên `statusFilter` + `petNameFilter`, khoá nút `"Xác nhận đổi"` khi đang xử lý, và panel lịch sử tải từ `GET /api/stays/{id}/history` vẫn còn dữ liệu sau khi tải lại trang — kiểm thử ở **Task 3** & **Task 4**.

---

### Task 1: Tạo Entity `RescheduleHistory`, `RescheduleHistoryRepository` và các DTO

**Files:**
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/model/RescheduleHistory.java`
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/repository/RescheduleHistoryRepository.java`
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/dto/RescheduleStayRequest.java`
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/dto/RescheduleHistoryResponse.java`
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/dto/RescheduleStayResponse.java`
- Create: `pawcare-clinic/backend/src/main/java/com/pawcare/dto/StayHistoryResponse.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/dto/RescheduleHistoryResponseTest.java`

**Interfaces:**
- Consumes: `com.pawcare.model.Stay`
- Produces:
  - `RescheduleHistory` (`@Table(name = "stay_reschedule_history")`, các trường `id`, `stay`, `oldCheckInDate`, `newCheckInDate`, `noticeDays`, `fee`, `rescheduledDate`)
  - `RescheduleHistoryRepository.findByStayIdOrderByIdAsc(Long stayId) -> List<RescheduleHistory>`
  - `RescheduleStayRequest.getNewCheckInDate() -> String`
  - `RescheduleHistoryResponse.fromEntity(RescheduleHistory entity) -> RescheduleHistoryResponse`
  - `RescheduleStayResponse(Stay stay, int fee, List<RescheduleHistoryResponse> history)`
  - `StayHistoryResponse(Stay stay, List<RescheduleHistoryResponse> history)`

- [ ] **Bước 1: Viết test thất bại cho `RescheduleHistoryResponse.fromEntity` và cấu trúc DTO**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/dto/RescheduleHistoryResponseTest.java` kiểm tra việc chuyển đổi `RescheduleHistory` sang DTO chỉ trích `stayId` (không giữ proxy `Stay`) và serialize JSON đầy đủ các trường `stay`, `fee`, `history`:

```java
class RescheduleHistoryResponseTest {
  @Test
  void fromEntity_copiesAllFieldsAndFlattensStayId() {
    Stay stay = new Stay();
    stay.setId(15L);

    RescheduleHistory entity = new RescheduleHistory();
    entity.setId(7L);
    entity.setStay(stay);
    entity.setOldCheckInDate(LocalDate.of(2026, 12, 21));
    entity.setNewCheckInDate(LocalDate.of(2026, 12, 25));
    entity.setNoticeDays(1);
    entity.setFee(60000);
    entity.setRescheduledDate(LocalDate.of(2026, 12, 20));

    RescheduleHistoryResponse dto = RescheduleHistoryResponse.fromEntity(entity);
    assertThat(dto.getId()).isEqualTo(7L);
    assertThat(dto.getStayId()).isEqualTo(15L);
    assertThat(dto.getOldCheckInDate()).isEqualTo(LocalDate.of(2026, 12, 21));
    assertThat(dto.getNewCheckInDate()).isEqualTo(LocalDate.of(2026, 12, 25));
    assertThat(dto.getNoticeDays()).isEqualTo(1);
    assertThat(dto.getFee()).isEqualTo(60000);
    assertThat(dto.getRescheduledDate()).isEqualTo(LocalDate.of(2026, 12, 20));
  }
}
```

- [ ] **Bước 2: Chạy test mới để xác nhận FAIL**

Chạy tại gốc repo qua `subst P:`:
```powershell
subst P: "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit"; try { Push-Location "P:\pawcare-clinic\backend"; .\gradlew.bat test --tests "*RescheduleHistoryResponseTest" 2>&1; Pop-Location } finally { subst P: /D }
```
Kỳ vọng: FAIL (lỗi biên dịch do chưa có `RescheduleHistory` và `RescheduleHistoryResponse`).

- [ ] **Bước 3: Tạo Entity, Repository và các DTO**

- `RescheduleHistory.java`: `@Entity`, `@Table(name = "stay_reschedule_history")` với `id` (`IDENTITY`), `stay` (`@ManyToOne(fetch = FetchType.LAZY, optional = false)` + `@JoinColumn(name = "stay_id", nullable = false)`), `oldCheckInDate` (`old_check_in_date`), `newCheckInDate` (`new_check_in_date`), `noticeDays` (`notice_days`), `fee` (`fee`), `rescheduledDate` (`rescheduled_date`).
- `RescheduleHistoryRepository.java`: `extends JpaRepository<RescheduleHistory, Long>` với `List<RescheduleHistory> findByStayIdOrderByIdAsc(Long stayId);`.
- `RescheduleStayRequest.java`: trường `private String newCheckInDate;` cùng getter/setter.
- `RescheduleHistoryResponse.java`: các trường `id`, `stayId`, `oldCheckInDate`, `newCheckInDate`, `noticeDays`, `fee`, `rescheduledDate` và factory method `public static RescheduleHistoryResponse fromEntity(RescheduleHistory entity)`.
- `RescheduleStayResponse.java`: `stay`, `fee`, `history` (constructor + getters).
- `StayHistoryResponse.java`: `stay`, `history` (constructor + getters).

- [ ] **Bước 4: Chạy lại test để xác nhận PASS**

```powershell
subst P: "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit"; try { Push-Location "P:\pawcare-clinic\backend"; .\gradlew.bat test --tests "*RescheduleHistoryResponseTest" 2>&1; Pop-Location } finally { subst P: /D }
```
Kỳ vọng: PASS.

- [ ] **Bước 5: Commit Task 1**

```powershell
git add pawcare-clinic/backend/src/main/java/com/pawcare/model/RescheduleHistory.java pawcare-clinic/backend/src/main/java/com/pawcare/repository/RescheduleHistoryRepository.java pawcare-clinic/backend/src/main/java/com/pawcare/dto/RescheduleStayRequest.java pawcare-clinic/backend/src/main/java/com/pawcare/dto/RescheduleHistoryResponse.java pawcare-clinic/backend/src/main/java/com/pawcare/dto/RescheduleStayResponse.java pawcare-clinic/backend/src/main/java/com/pawcare/dto/StayHistoryResponse.java pawcare-clinic/backend/src/test/java/com/pawcare/dto/RescheduleHistoryResponseTest.java
git commit -m "feat(backend): add RescheduleHistory entity, repository and DTOs"
```

---

### Task 2: Cài đặt nghiệp vụ và API `POST /api/stays/{id}/reschedule` và `GET /api/stays/{id}/history`

**Files:**
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/controller/StayController.java`
- Modify: `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceFilterTest.java` (thêm `@Mock RescheduleHistoryRepository` cho constructor `StayService`)
- Modify: `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceCancelTest.java` (thêm `@Mock RescheduleHistoryRepository` cho constructor `StayService`)
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceRescheduleTest.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerRescheduleTest.java`

**Interfaces:**
- Consumes: `RescheduleHistory`, `RescheduleHistoryRepository`, `RescheduleStayRequest`, `RescheduleHistoryResponse`, `RescheduleStayResponse`, `StayHistoryResponse` (Task 1); `StayRepository`, `StayService.parseStrictDate`, `StayService.getToday`
- Produces:
  - `StayService(StayRepository stayRepository, RescheduleHistoryRepository rescheduleHistoryRepository, @Value("${pawcare.today:2026-12-20}") String configuredToday)`
  - `StayService.rescheduleStay(Long id, RescheduleStayRequest request) -> RescheduleStayResponse`
  - `StayService.getStayHistory(Long id) -> StayHistoryResponse`
  - `StayController.rescheduleStay(@PathVariable Long id, @RequestBody RescheduleStayRequest request) -> ResponseEntity<RescheduleStayResponse>`
  - `StayController.getStayHistory(@PathVariable Long id) -> ResponseEntity<StayHistoryResponse>`

- [ ] **Bước 1: Viết unit test thất bại trong `StayServiceRescheduleTest.java`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceRescheduleTest.java` kiểm tra đầy đủ các quy tắc nghiệp vụ với `TODAY = 2026-12-20`:
- `rescheduleStay_calculatesZeroFeeWhenNoticeDaysAtLeastThree`: đơn `#11 Mun` (`2026-12-23`, `totalPrice=200000`) đổi sang `2026-12-27` → `fee=0`, `rescheduleCount=1`, `totalFee=0`, lưu `RescheduleHistory(noticeDays=3, fee=0, rescheduledDate=2026-12-20)`.
- `rescheduleStay_calculates15PercentRoundedAndAccumulatesAcrossTwoReschedules`: đơn `#15 Lu` (`2026-12-21`, `totalPrice=400000`) đổi lần 1 sang `2026-12-22` (`noticeDays=1`, `fee=60000`), rồi đổi tiếp lần 2 sang `2026-12-25` (`noticeDays=2`, `fee=60000`) → `rescheduleCount=2`, `totalFee=120000`, `history` có 2 dòng theo thứ tự `id ASC`; và đơn giá lẻ (VD `totalPrice=1003`, `15%` → `150`, `30%` → `301`) làm tròn đúng `HALF_UP`.
- `rescheduleStay_calculates30PercentFeeWhenNoticeDaysIsZero`: đơn `#3 Lucky` (`2026-12-20`, `totalPrice=500000`) đổi sang `2026-12-27` → `noticeDays=0`, `fee=150000`, `totalFee=150000`.
- `rescheduleStay_rejectsInvalidDatesWith400`: `null` / `{}` / `"2026-02-31"` / `"2026-12-19"` (trước `TODAY`) / `"2026-12-25"` (trùng ngày hiện tại của đơn) → `ApiException` `400`.
- `rescheduleStay_rejectsNonBookedMaxCountPastDateAndFullCapacityWith409`:
  - `CANCELLED` (`#4 Kiki`, kể cả gửi trùng ngày cũ) hoặc `COMPLETED` (`#5 Max`) → `409`.
  - `rescheduleCount == 2` (`#10 Tom`, kể cả gửi trùng ngày cũ) → `409`.
  - Đã qua ngày nhận (`#12 Gau` `2026-12-18`, `noticeDays=-2`, kể cả gửi trùng ngày cũ) → `409`.
  - Ngày mới đã đủ 4 đơn `BOOKED` cùng `kennelType` (`2026-12-26` `SMALL`) → `409`; nhưng `LARGE` đổi sang `2026-12-26` lại thành công.
- `rescheduleStay_andGetStayHistory_throw404WhenStayMissing`: `id=999L` → `404`.
- `getStayHistory_returnsStayAndOrderedHistory`: trả về đúng `stay` và danh sách `history` theo `id ASC`.

- [ ] **Bước 2: Viết controller test thất bại trong `StayControllerRescheduleTest.java`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerRescheduleTest.java` dùng `@WebMvcTest(StayController.class)` kiểm tra:
- `POST /api/stays/15/reschedule` với `{"newCheckInDate":"2026-12-25"}` → `200`, `$.stay.id == 15`, `$.fee == 60000`, `$.history[0].noticeDays == 1`.
- `POST /api/stays/1/reschedule` với body JSON lỗi hoặc service ném `400`/`404`/`409` và `/api/stays/abc/reschedule` → trả đúng mã lỗi + `$.error`.
- `GET /api/stays/15/history` → `200`, `$.stay.id == 15`, `$.history` là mảng; `999` → `404`; `abc` → `400`.

- [ ] **Bước 3: Chạy test mới để xác nhận FAIL**

```powershell
subst P: "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit"; try { Push-Location "P:\pawcare-clinic\backend"; .\gradlew.bat test --tests "*RescheduleTest" 2>&1; Pop-Location } finally { subst P: /D }
```
Kỳ vọng: FAIL (`rescheduleStay` và `getStayHistory` chưa tồn tại).

- [ ] **Bước 4: Cài đặt `rescheduleStay`, `getStayHistory` và cập nhật các bài test dùng constructor `StayService`**

- Trong `StayService.java`:
  - Thêm hằng số `public static final int MAX_RESCHEDULES = 2;`.
  - Bổ sung `private final RescheduleHistoryRepository rescheduleHistoryRepository;` vào constructor.
  - Thêm helper `calculateRescheduleFee(int totalPrice, long noticeDays)` dùng `BigDecimal` (`RoundingMode.HALF_UP`) cho `0%` (`>= 3`), `15%` (`1..2`), `30%` (`0`).
  - Cài `@Transactional public RescheduleStayResponse rescheduleStay(Long id, RescheduleStayRequest request)` đúng thứ tự: `404` (tồn tại) → `400` (`parseStrictDate` + không trước `getToday()`) → `409` (`BOOKED`, `rescheduleCount < MAX_RESCHEDULES`, `noticeDays >= 0`) → `400` (`!newDate.equals(oldDate)`) → `409` (sức chứa ngày mới `< 4`) → cập nhật `stay` + lưu `RescheduleHistory` (`rescheduledDate = getToday()`) → trả `RescheduleStayResponse`.
  - Cài `@Transactional(readOnly = true) public StayHistoryResponse getStayHistory(Long id)`: tìm `Stay` (`404` nếu thiếu), trả `StayHistoryResponse` với `findByStayIdOrderByIdAsc(id)`.
- Trong `StayController.java`: thêm `@PostMapping("/{id}/reschedule")` và `@GetMapping("/{id}/history")`.
- Cập nhật `StayServiceFilterTest.java` và `StayServiceCancelTest.java` thêm `@Mock private RescheduleHistoryRepository rescheduleHistoryRepository;` vào `new StayService(stayRepository, rescheduleHistoryRepository, "2026-12-20")`.

- [ ] **Bước 5: Chạy toàn bộ test backend để xác nhận PASS**

```powershell
subst P: "d:\Kì_4_môn_AI_Driven_Software_Development\Session09\starter-kit\starter-kit"; try { Push-Location "P:\pawcare-clinic\backend"; .\gradlew.bat test 2>&1; Pop-Location } finally { subst P: /D }
```
Kỳ vọng: PASS (toàn bộ `FilterTest`, `CancelTest`, `RescheduleHistoryResponseTest`, `RescheduleTest`).

- [ ] **Bước 6: Commit Task 2**

```powershell
git add pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java pawcare-clinic/backend/src/main/java/com/pawcare/controller/StayController.java pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceFilterTest.java pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceCancelTest.java pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceRescheduleTest.java pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerRescheduleTest.java
git commit -m "feat(backend): add reschedule stay endpoint with fee and history"
```

---

### Task 3: Cập nhật Frontend API Client (`staysApi.js`) và Giao diện React (`App.jsx`, `styles.css`)

**Files:**
- Modify: `pawcare-clinic/frontend/src/api/staysApi.js`
- Modify: `pawcare-clinic/frontend/src/App.jsx`
- Modify: `pawcare-clinic/frontend/src/styles.css`
- Test: `pawcare-clinic/frontend/src/api/staysApi.test.mjs`

**Interfaces:**
- Consumes: `POST /api/stays/{id}/reschedule`, `GET /api/stays/{id}/history`
- Produces:
  - `rescheduleStay(id, newCheckInDate) -> Promise<{ stay, fee, history }>`
  - `fetchStayHistory(id) -> Promise<{ stay, history }>`

- [ ] **Bước 1: Mở rộng test thất bại trong `staysApi.test.mjs`**

Thêm test cho `rescheduleStay` và `fetchStayHistory` vào `pawcare-clinic/frontend/src/api/staysApi.test.mjs`:

```javascript
test("rescheduleStay posts newCheckInDate and returns stay, fee, history", async () => {
  let calledUrl = "";
  let calledOptions = null;
  globalThis.fetch = async (url, options) => {
    calledUrl = url;
    calledOptions = options;
    return {
      ok: true,
      json: async () => ({
        stay: { id: 15, checkInDate: "2026-12-25", rescheduleCount: 1, totalFee: 60000 },
        fee: 60000,
        history: [{ id: 1, oldCheckInDate: "2026-12-21", newCheckInDate: "2026-12-25", noticeDays: 1, fee: 60000, rescheduledDate: "2026-12-20" }],
      }),
    };
  };
  const res = await rescheduleStay(15, "2026-12-25");
  assert.equal(calledUrl, "/api/stays/15/reschedule");
  assert.equal(calledOptions.method, "POST");
  assert.equal(calledOptions.body, JSON.stringify({ newCheckInDate: "2026-12-25" }));
  assert.equal(res.fee, 60000);
  assert.equal(res.history.length, 1);
});

test("fetchStayHistory requests /api/stays/:id/history and surfaces 404", async () => {
  globalThis.fetch = async (url) => {
    assert.equal(url, "/api/stays/15/history");
    return { ok: true, json: async () => ({ stay: { id: 15 }, history: [] }) };
  };
  const res = await fetchStayHistory(15);
  assert.deepEqual(res.history, []);

  globalThis.fetch = async () => ({
    ok: false,
    status: 404,
    json: async () => ({ error: "Stay not found" }),
  });
  await assert.rejects(() => fetchStayHistory(999), /Stay not found/);
});
```

- [ ] **Bước 2: Chạy test Node để xác nhận FAIL**

Chạy tại `pawcare-clinic/frontend`:
```powershell
node --test src/api/staysApi.test.mjs
```
Kỳ vọng: FAIL (`rescheduleStay` và `fetchStayHistory` chưa được export).

- [ ] **Bước 3: Cài đặt `rescheduleStay` và `fetchStayHistory` trong `staysApi.js` và chạy lại test**

- Trong `pawcare-clinic/frontend/src/api/staysApi.js`: thêm `rescheduleStay(id, newCheckInDate)` và `fetchStayHistory(id)`.
- Chạy `node --test src/api/staysApi.test.mjs src/utils/inFlightLock.test.mjs` → kỳ vọng PASS.

- [ ] **Bước 4: Cập nhật `App.jsx` và `styles.css`**

- Trong `pawcare-clinic/frontend/src/App.jsx`:
  - Thêm state cho đổi ngày (`reschedulingStay`, `rescheduleDate`, `isRescheduling`) và xem lịch sử (`historyPanel`, `loadingHistoryId`).
  - Ở cột `Thao tác`: với dòng `BOOKED` hiển thị `"Đổi ngày"`, `"Huỷ"`, `"Lịch sử"`; với `CANCELLED` / `COMPLETED` hiển thị `"Lịch sử"`.
  - Khi bấm `"Đổi ngày"`: mở card/panel đổi ngày cho `stay`, đặt mặc định `rescheduleDate = stay.checkInDate`, cho chọn ngày mới qua `<input type="date" required />`, bấm `"Xác nhận đổi"` gọi `rescheduleStay` (khoá nút khi `isRescheduling === true`), hiện banner `Đã đổi lịch đơn #<id> sang <newCheckInDate> (phí <fee> VND)`, tải lại danh sách giữ nguyên bộ lọc (`await refreshList()`), đóng form đổi ngày và tự mở/cập nhật `historyPanel` bằng `data.stay` + `data.history` trả về.
  - Khi bấm `"Lịch sử"`: gọi `fetchStayHistory(stay.id)` và hiển thị card/panel lịch sử đổi lịch (bảng gồm: `Lần`, `Ngày cũ`, `Ngày mới`, `Báo trước (ngày)`, `Phí đổi`, `Ngày thực hiện`; nếu `history.length === 0` thì hiện `"Chưa có bản ghi lịch sử đổi lịch nào được lưu trong hệ thống."` và ghi chú nếu `stay.rescheduleCount > 0` từ dữ liệu mẫu).
- Trong `pawcare-clinic/frontend/src/styles.css`: bổ sung style cho `.action-buttons` (căn gọn nút trên bảng) và panel đổi ngày / bảng lịch sử.

- [ ] **Bước 5: Chạy toàn bộ test và build frontend**

Chạy tại `pawcare-clinic/frontend`:
```powershell
node --test src/api/staysApi.test.mjs src/utils/inFlightLock.test.mjs
npm.cmd run build
```
Kỳ vọng: PASS tất cả test và `vite build` thành công.

- [ ] **Bước 6: Commit Task 3**

```powershell
git add pawcare-clinic/frontend/src/api/staysApi.js pawcare-clinic/frontend/src/api/staysApi.test.mjs pawcare-clinic/frontend/src/App.jsx pawcare-clinic/frontend/src/styles.css
git commit -m "feat(frontend): add reschedule form and stay history viewer"
```

---

### Task 4: Kiểm thử tích hợp thực tế với MySQL (`init.sql`), Backend và React UI

**Files:**
- Kiểm chứng trực tiếp (không sửa tệp): `pawcare-clinic/database/init.sql`, backend `:8080`, frontend `:5173`.

- [ ] **Bước 1: Nạp lại `init.sql` và khởi động Backend + Frontend**

- Dừng backend, chạy `pawcare-clinic/database/init.sql` trên MySQL, sau đó bật lại backend (`.\gradlew.bat bootRun`) để Hibernate tạo lại bảng `stay_reschedule_history`, rồi bật frontend (`npm.cmd run dev`).

- [ ] **Bước 2: Kiểm thử các ca API thực tế (phục vụ mục 3 trong `submission.md`)**

- Phí `0`: đổi `#11 Mun` (`2026-12-23`, `SMALL`) sang `2026-12-27` → `200`, `fee = 0`, `noticeDays = 3`.
- Phí `15%`: đổi `#15 Lu` (`2026-12-21`, `SMALL`, `400000`) sang `2026-12-25` → `200`, `fee = 60000`, `noticeDays = 1`.
- Phí `30%`: đổi `#3 Lucky` (`2026-12-20`, `LARGE`, `500000`) sang `2026-12-27` → `200`, `fee = 150000`, `noticeDays = 0`.
- Đổi quá 2 lần: đổi `#10 Tom` (`rescheduleCount = 2`) → `409`.
- Ngày mới đủ chỗ: đổi `#1 Milo` (`SMALL`) sang `2026-12-26` (đã có 4 đơn `SMALL`) → `409`.
- Ngày mới sai: `2026-02-31`, `2026-12-19` (< `TODAY`), trùng ngày nhận hiện tại → `400`.
- Đã qua ngày nhận chuồng: đổi `#12 Gau` (`2026-12-18`) → `409`.
- Xem lịch sử: `GET /api/stays/15/history` → `200`, có đủ bản ghi trong `stay_reschedule_history`.

- [ ] **Bước 3: Kiểm thử giao diện React tại `http://localhost:5173` và tải lại trang**

- Bấm `"Đổi ngày"` trên một đơn `BOOKED`, đổi ngày hợp lệ → kiểm tra banner, số lần đổi, tổng phí đổi và bảng lịch sử hiện ra.
- Nhấn `F5` tải lại trang, bấm `"Lịch sử"` trên đơn vừa đổi → lịch sử vẫn hiển thị đầy đủ từ MySQL.

- [ ] **Bước 4: Kiểm tra tổng thể trước khi hoàn tất**

- Backend: `.\gradlew.bat test` (qua `subst P:`) PASS toàn bộ.
- Frontend: `node --test src/api/staysApi.test.mjs src/utils/inFlightLock.test.mjs` và `npm.cmd run build` PASS.
- Git: `git status` sạch.
