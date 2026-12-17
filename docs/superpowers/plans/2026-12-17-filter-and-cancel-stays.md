# Kế Hoạch Triển Khai: Lọc Theo Tên Thú Cưng và Huỷ Đơn (Mục 4.1)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Mục tiêu:** Bổ sung lọc theo tên thú cưng kết hợp trạng thái và sửa lỗi `status=UNKNOWN` trả `400` trên `GET /api/stays`, thêm API `POST /api/stays/{id}/cancel` (`BOOKED` → `CANCELLED` không xoá dòng MySQL), và cập nhật giao diện React có ô tìm tên cùng nút `"Huỷ"`.

**Kiến trúc:** Xử lý kiểm tra `status` và chuẩn hoá lọc `petName` bằng Java trong `StayService.listStays` trên kết quả `findAllByOrderByIdAsc()` để giữ đúng thứ tự và tránh lỗi wildcard SQL; bổ sung `StayService.cancelStay` có `@Transactional` kèm xử lý `MethodArgumentTypeMismatchException` trong `GlobalExceptionHandler`; cập nhật `staysApi.js` và `App.jsx` để truyền đồng thời bộ lọc và gọi API huỷ đơn.

**Công nghệ:** Spring Boot 3.3.5 (Java 17, JUnit 5, MockMvc), MySQL 8, React 18 + Vite 5, Node 24 (`node:test`).

**Đặc tả:** [2026-12-17-filter-and-cancel-stays-design.md](../../specs/2026-12-17-filter-and-cancel-stays-design.md)

---

## Global Constraints

- Ngày hiện tại của hệ thống là `TODAY = 2026-12-20` (đọc từ `PAWCARE_TODAY` trong `.env`), không sửa giá trị này.
- Giá chuồng: `SMALL` = `200.000` VND/đêm, `LARGE` = `250.000` VND/đêm; sức chứa tối đa `4` đơn `BOOKED` cho mỗi cặp `(kennelType, checkInDate)` (`SMALL` và `LARGE` tính riêng).
- Lỗi trả về dạng `{"error": "..."}` với mã `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái hoặc quy tắc).
- Huỷ đơn không xoá dòng trong MySQL, chỉ đổi `status` thành `CANCELLED` và trả về `200` `{"stay": ...}`.
- Mọi tên tệp, lớp, biến, hàm mới đặt bằng tiếng Anh có nghĩa; không sửa `pawcare-clinic/database/init.sql` và không làm hỏng `GET /api/stays`, `POST /api/stays` hiện có.
- **Lưu ý môi trường kiểm thử cục bộ:** `pawcare-clinic/backend/build.gradle` yêu cầu Java 17 toolchain (cần cài JDK 17 nếu máy chỉ mới có JDK 21 trước khi chạy `.\gradlew.bat test`); thư mục `pawcare-clinic/frontend` cần chạy `npm.cmd ci` trước khi chạy `npm.cmd run build` (trên PowerShell dùng `npm.cmd` để tránh lỗi execution policy với `npm.ps1`).

## Review Focus

1. **`status` chỉ gồm khoảng trắng, sai giá trị hoặc chữ thường (`"   "`, `"UNKNOWN"`, `"booked"`):** Khoảng trắng thuần xem như không lọc (`200`), còn `"UNKNOWN"` hoặc `"booked"` phải trả `400` `{"error": "..."}` thay vì ném `IllegalArgumentException` (`500`) — kiểm thử ở **Task 1**.
2. **`petName` chỉ gồm khoảng trắng hoặc chứa ký tự wildcard SQL (`"   "`, `"%"`, `"_"`):** Chuỗi khoảng trắng xem như không lọc tên, còn `"%"` / `"_"` phải so khớp đúng ký tự nguyên văn chứ không khớp mọi đơn — kiểm thử ở **Task 1**.
3. **`{id}` không phải số hoặc không tồn tại khi huỷ đơn (`/api/stays/abc/cancel`, `/api/stays/999/cancel`):** `{id}` sai kiểu phải trả `400` `{"error": "..."}`, ID không có trong DB phải trả `404` `{"error": "..."}` — kiểm thử ở **Task 2**.
4. **Huỷ đơn hai lần, huỷ đơn `COMPLETED`, và giải phóng sức chứa sau khi huỷ:** Huỷ đơn `CANCELLED`/`COMPLETED` phải trả `409` `{"error": "..."}`; huỷ 1 đơn `BOOKED` trong ngày đã đủ 4/4 chỗ phải cho phép đặt mới thêm 1 đơn `BOOKED` cùng ngày/loại chuồng — kiểm thử ở **Task 2**.
5. **Mất bộ lọc đang chọn hoặc bấm đúp nút `"Huỷ"` trên React UI:** Tạo đơn hoặc huỷ đơn phải giữ nguyên `statusFilter` + `petNameFilter` khi tải lại danh sách, nút `"Huỷ"` phải bị khoá khi đang gửi request, và lỗi API (`409`/`404`) phải hiện lên banner — kiểm thử ở **Task 3** và **Task 4**.

---

### Task 1: Lọc theo `petName` + `status` và sửa lỗi `status` không hợp lệ (`400`)

**Files:**
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/controller/StayController.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceFilterTest.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerFilterTest.java`

**Interfaces:**
- Consumes: `StayRepository.findAllByOrderByIdAsc() -> List<Stay>`, `ApiException(HttpStatus, String)`
- Produces:
  - `StayService.listStays(String statusFilter, String petNameFilter) -> List<Stay>`
  - `StayController.listStays(@RequestParam(required = false) String status, @RequestParam(required = false) String petName) -> Map<String, List<Stay>>`

- [ ] **Bước 1: Viết unit test thất bại cho `StayService.listStays`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceFilterTest.java` dùng Mockito cho `StayRepository`, kiểm thử với các mẫu `Milo (BOOKED, id=1)`, `Mochi (COMPLETED, id=18)`, `100%_Pet (BOOKED, id=23)`:

```java
@ExtendWith(MockitoExtension.class)
class StayServiceFilterTest {
  @Mock private StayRepository stayRepository;
  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, "2026-12-20");
  }

  @Test
  void listStays_trimsAndIgnoresCaseForPetName() {
    // stub findAllByOrderByIdAsc() -> [milo, mochi]
    List<Stay> result = stayService.listStays(null, "  milo  ");
    assertThat(result).extracting(Stay::getId).containsExactly(1L);
  }

  @Test
  void listStays_combinesStatusAndPetNameWithAndSemantics() {
    // stub findAllByOrderByIdAsc() -> [milo, mochi]
    List<Stay> result = stayService.listStays("BOOKED", "m");
    assertThat(result).extracting(Stay::getId).containsExactly(1L);
  }

  @Test
  void listStays_treatsWhitespaceFiltersAsUnfilteredAndMatchesWildcardsLiterally() {
    // stub findAllByOrderByIdAsc() -> [milo, mochi, wildcardPet("100%_Pet")]
    assertThat(stayService.listStays("   ", "   ")).hasSize(3);
    assertThat(stayService.listStays(null, "%_"))
        .extracting(Stay::getPetName).containsExactly("100%_Pet");
  }

  @Test
  void listStays_throwsBadRequestOnInvalidOrLowercaseStatus() {
    assertThatThrownBy(() -> stayService.listStays("UNKNOWN", null))
        .isInstanceOf(ApiException.class)
        .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);
    assertThatThrownBy(() -> stayService.listStays("booked", null))
        .isInstanceOf(ApiException.class)
        .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);
  }
}
```

- [ ] **Bước 2: Viết controller test thất bại cho `GET /api/stays`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerFilterTest.java` với `@WebMvcTest(StayController.class)` và `@MockBean StayService`:

```java
@WebMvcTest(StayController.class)
class StayControllerFilterTest {
  @Autowired private MockMvc mockMvc;
  @MockBean private StayService stayService;

  @Test
  void getStays_passesStatusAndPetNameToService() throws Exception {
    when(stayService.listStays("BOOKED", " milo ")).thenReturn(List.of());
    mockMvc.perform(get("/api/stays").param("status", "BOOKED").param("petName", " milo "))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stays").isArray());
    verify(stayService).listStays("BOOKED", " milo ");
  }

  @Test
  void getStays_returns400JsonErrorWhenStatusInvalid() throws Exception {
    when(stayService.listStays("UNKNOWN", null))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED, or COMPLETED"));
    mockMvc.perform(get("/api/stays").param("status", "UNKNOWN"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("status must be BOOKED, CANCELLED, or COMPLETED"));
  }
}
```

- [ ] **Bước 3: Chạy test mới để xác nhận lỗi biên dịch / thất bại đúng như kỳ vọng**

Chạy tại `pawcare-clinic/backend`:
```powershell
.\gradlew.bat test --tests "*FilterTest"
```
Kỳ vọng: FAIL (do `listStays(String, String)` chưa tồn tại).

- [ ] **Bước 4: Cài đặt `StayService.listStays` và cập nhật `StayController.listStays`**

- Trong `StayService.java`:
  - Cập nhật chữ ký `public List<Stay> listStays(String statusFilter, String petNameFilter)`.
  - Nếu `statusFilter != null && !statusFilter.trim().isEmpty()`: parse `StayStatus.valueOf(statusFilter.trim())`, bắt `IllegalArgumentException` và ném `new ApiException(HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED, or COMPLETED")`.
  - Nếu `petNameFilter != null && !petNameFilter.trim().isEmpty()`: chuẩn hoá `String normalizedName = petNameFilter.trim().toLowerCase(Locale.ROOT)`.
  - Lọc trên `stayRepository.findAllByOrderByIdAsc()` theo `targetStatus` (nếu khác `null`) và `stay.getPetName() != null && stay.getPetName().toLowerCase(Locale.ROOT).contains(normalizedName)` (nếu `normalizedName != null`).
- Trong `StayController.java`:
  - Cập nhật `listStays(@RequestParam(required = false) String status, @RequestParam(required = false) String petName)` gọi `stayService.listStays(status, petName)`.

- [ ] **Bước 5: Chạy lại test để xác nhận PASS**

Chạy tại `pawcare-clinic/backend`:
```powershell
.\gradlew.bat test --tests "*FilterTest"
```
Kỳ vọng: PASS (tất cả test trong `StayServiceFilterTest` và `StayControllerFilterTest` xanh).

- [ ] **Bước 6: Commit Task 1**

```powershell
git add pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java pawcare-clinic/backend/src/main/java/com/pawcare/controller/StayController.java pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceFilterTest.java pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerFilterTest.java
git commit -m "feat(backend): support petName filter and 400 validation for stay status"
```

---

### Task 2: Thêm API huỷ đơn `POST /api/stays/{id}/cancel` và xử lý sai kiểu `{id}` (`400`)

**Files:**
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/controller/StayController.java`
- Modify: `pawcare-clinic/backend/src/main/java/com/pawcare/exception/GlobalExceptionHandler.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceCancelTest.java`
- Test: `pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerCancelTest.java`

**Interfaces:**
- Consumes: `StayRepository.findById(Long) -> Optional<Stay>`, `StayRepository.save(Stay) -> Stay`, `StayService.createStay(CreateStayRequest) -> Stay`
- Produces:
  - `StayService.cancelStay(Long id) -> Stay`
  - `StayController.cancelStay(@PathVariable Long id) -> ResponseEntity<Map<String, Stay>>`
  - `GlobalExceptionHandler.handleTypeMismatch(MethodArgumentTypeMismatchException ex) -> ResponseEntity<ApiErrorResponse>`

- [ ] **Bước 1: Viết unit test thất bại cho `StayService.cancelStay`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceCancelTest.java`:

```java
@ExtendWith(MockitoExtension.class)
class StayServiceCancelTest {
  @Mock private StayRepository stayRepository;
  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, "2026-12-20");
  }

  @Test
  void cancelStay_updatesBookedStayToCancelledWithoutDeletingOrChangingPricing() {
    // stay id=10: BOOKED, totalPrice=400000, rescheduleCount=2, totalFee=60000
    when(stayRepository.findById(10L)).thenReturn(Optional.of(bookedStay));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay result = stayService.cancelStay(10L);

    assertThat(result.getStatus()).isEqualTo(StayStatus.CANCELLED);
    assertThat(result.getTotalPrice()).isEqualTo(400000);
    assertThat(result.getRescheduleCount()).isEqualTo(2);
    assertThat(result.getTotalFee()).isEqualTo(60000);
    verify(stayRepository).save(bookedStay);
    verify(stayRepository, never()).delete(any());
    verify(stayRepository, never()).deleteById(any());
  }

  @Test
  void cancelStay_throwsConflictForCancelledOrCompletedAndNotFoundForMissing() {
    when(stayRepository.findById(4L)).thenReturn(Optional.of(cancelledStay));
    when(stayRepository.findById(5L)).thenReturn(Optional.of(completedStay));
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> stayService.cancelStay(4L))
        .isInstanceOf(ApiException.class).extracting("status").isEqualTo(HttpStatus.CONFLICT);
    assertThatThrownBy(() -> stayService.cancelStay(5L))
        .isInstanceOf(ApiException.class).extracting("status").isEqualTo(HttpStatus.CONFLICT);
    assertThatThrownBy(() -> stayService.cancelStay(999L))
        .isInstanceOf(ApiException.class).extracting("status").isEqualTo(HttpStatus.NOT_FOUND);
  }

  @Test
  void cancelStay_freesKennelCapacityForSubsequentCreateStay() {
    // After cancelling 1 booked stay, countByCheckInDateAndKennelTypeAndStatus returns 3 (< 4)
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        LocalDate.of(2026, 12, 26), KennelType.SMALL, StayStatus.BOOKED)).thenReturn(3L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay created = stayService.createStay(validSmallRequestFor("2026-12-26"));
    assertThat(created.getStatus()).isEqualTo(StayStatus.BOOKED);
  }
}
```

- [ ] **Bước 2: Viết controller test thất bại cho `POST /api/stays/{id}/cancel`**

Tạo `pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerCancelTest.java` kiểm tra `200`, `409`, `404` và `400` khi `{id}` không phải số:

```java
@WebMvcTest(StayController.class)
class StayControllerCancelTest {
  @Autowired private MockMvc mockMvc;
  @MockBean private StayService stayService;

  @Test
  void cancelStay_returns200WithUpdatedStay() throws Exception {
    Stay cancelled = new Stay();
    cancelled.setId(1L);
    cancelled.setStatus(StayStatus.CANCELLED);
    when(stayService.cancelStay(1L)).thenReturn(cancelled);

    mockMvc.perform(post("/api/stays/1/cancel"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.id").value(1))
        .andExpect(jsonPath("$.stay.status").value("CANCELLED"));
  }

  @Test
  void cancelStay_returns409And404And400OnErrors() throws Exception {
    when(stayService.cancelStay(4L))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled"));
    when(stayService.cancelStay(999L))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));

    mockMvc.perform(post("/api/stays/4/cancel"))
        .andExpect(status().isConflict()).andExpect(jsonPath("$.error").isNotEmpty());
    mockMvc.perform(post("/api/stays/999/cancel"))
        .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").isNotEmpty());
    mockMvc.perform(post("/api/stays/abc/cancel"))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").isNotEmpty());
  }
}
```

- [ ] **Bước 3: Chạy test mới để xác nhận FAIL**

Chạy tại `pawcare-clinic/backend`:
```powershell
.\gradlew.bat test --tests "*CancelTest"
```
Kỳ vọng: FAIL (do `cancelStay(Long)` chưa tồn tại).

- [ ] **Bước 4: Cài đặt `cancelStay` và xử lý `MethodArgumentTypeMismatchException`**

- Trong `StayService.java`:
  - Thêm `@Transactional public Stay cancelStay(Long id)`: tìm `stayRepository.findById(id)` (không thấy → `404` `"Stay not found"`), kiểm tra `stay.getStatus() != StayStatus.BOOKED` (`409` `"Only BOOKED stays can be cancelled"`), gán `stay.setStatus(StayStatus.CANCELLED)`, trả về `stayRepository.save(stay)`.
- Trong `StayController.java`:
  - Thêm `@PostMapping("/{id}/cancel") public ResponseEntity<Map<String, Stay>> cancelStay(@PathVariable Long id)` trả `ResponseEntity.ok(Map.of("stay", stayService.cancelStay(id)))`.
- Trong `GlobalExceptionHandler.java`:
  - Thêm `@ExceptionHandler(MethodArgumentTypeMismatchException.class)` trả `HttpStatus.BAD_REQUEST` với `new ApiErrorResponse("Invalid request parameter")`.

- [ ] **Bước 5: Chạy toàn bộ test backend để xác nhận PASS**

Chạy tại `pawcare-clinic/backend`:
```powershell
.\gradlew.bat test
```
Kỳ vọng: PASS (cả `FilterTest` và `CancelTest` đều xanh).

- [ ] **Bước 6: Commit Task 2**

```powershell
git add pawcare-clinic/backend/src/main/java/com/pawcare/service/StayService.java pawcare-clinic/backend/src/main/java/com/pawcare/controller/StayController.java pawcare-clinic/backend/src/main/java/com/pawcare/exception/GlobalExceptionHandler.java pawcare-clinic/backend/src/test/java/com/pawcare/service/StayServiceCancelTest.java pawcare-clinic/backend/src/test/java/com/pawcare/controller/StayControllerCancelTest.java
git commit -m "feat(backend): add stay cancel endpoint and type mismatch 400 handler"
```

---

### Task 3: Cập nhật Frontend API Client (`staysApi.js`) và Giao diện React (`App.jsx`, `styles.css`)

**Files:**
- Modify: `pawcare-clinic/frontend/src/api/staysApi.js`
- Modify: `pawcare-clinic/frontend/src/App.jsx`
- Modify: `pawcare-clinic/frontend/src/styles.css`
- Test: `pawcare-clinic/frontend/src/api/staysApi.test.mjs`

**Interfaces:**
- Consumes: `GET /api/stays?status=...&petName=...`, `POST /api/stays/{id}/cancel`
- Produces:
  - `fetchStays({ status = "", petName = "" } = {}) -> Promise<{ stays: Stay[] }>`
  - `cancelStay(id) -> Promise<{ stay: Stay }>`

- [ ] **Bước 1: Viết test thất bại cho `staysApi.js` bằng `node:test`**

Tạo `pawcare-clinic/frontend/src/api/staysApi.test.mjs`:

```javascript
import test from "node:test";
import assert from "node:assert/strict";
import { cancelStay, fetchStays } from "./staysApi.js";

test("fetchStays builds combined status and petName query params", async () => {
  let calledUrl = "";
  globalThis.fetch = async (url) => {
    calledUrl = url;
    return { ok: true, json: async () => ({ stays: [] }) };
  };
  await fetchStays({ status: "BOOKED", petName: " milo " });
  assert.equal(calledUrl, "/api/stays?status=BOOKED&petName=+milo+");

  await fetchStays({});
  assert.equal(calledUrl, "/api/stays");
});

test("cancelStay posts to /api/stays/:id/cancel and surfaces backend error", async () => {
  let calledMethod = "";
  globalThis.fetch = async (url, options) => {
    calledMethod = options?.method;
    return { ok: true, json: async () => ({ stay: { id: 1, status: "CANCELLED" } }) };
  };
  const okRes = await cancelStay(1);
  assert.equal(calledMethod, "POST");
  assert.equal(okRes.stay.status, "CANCELLED");

  globalThis.fetch = async () => ({
    ok: false,
    status: 409,
    json: async () => ({ error: "Only BOOKED stays can be cancelled" }),
  });
  await assert.rejects(() => cancelStay(4), /Only BOOKED stays can be cancelled/);
});
```

- [ ] **Bước 2: Chạy test Node để xác nhận FAIL**

Chạy tại `pawcare-clinic/frontend`:
```powershell
node --test src/api/staysApi.test.mjs
```
Kỳ vọng: FAIL (do `cancelStay` chưa được export và `fetchStays` chưa hỗ trợ `petName`).

- [ ] **Bước 3: Cài đặt `fetchStays` và `cancelStay` trong `staysApi.js` và chạy lại test**

- Trong `pawcare-clinic/frontend/src/api/staysApi.js`:
  - Cập nhật `export async function fetchStays({ status = "", petName = "" } = {})` dùng `URLSearchParams` (chỉ append `status` khi `status !== ""`, append `petName` khi `petName !== ""`).
  - Thêm `export async function cancelStay(id)` gọi ``fetch(`/api/stays/${id}/cancel`, { method: "POST" })`` qua `parseResponse`.
- Chạy lại `node --test src/api/staysApi.test.mjs` → kỳ vọng PASS.

- [ ] **Bước 4: Cập nhật `App.jsx` và `styles.css`**

- Trong `pawcare-clinic/frontend/src/App.jsx`:
  - Thêm state `petNameFilter` (`""`) và `cancellingId` (`null`).
  - Cập nhật `refreshList(nextStatus = statusFilter, nextPetName = petNameFilter)` gọi `fetchStays({ status: nextStatus, petName: nextPetName })` (giữ nguyên bộ lọc khi tạo đơn và khi huỷ đơn).
  - Đổi `.filter-row` thành `<form className="filter-row" onSubmit={handleFilter}>`, thêm `<input type="text" placeholder="Tìm theo tên thú cưng" value={petNameFilter} onChange={(e) => setPetNameFilter(e.target.value)} />` trước `<select>`, nút `<button type="submit">Lọc</button>`.
  - Thêm cột `<th>Thao tác</th>`; với dòng `stay.status === "BOOKED"`, hiển thị nút `<button type="button" className="secondary" disabled={cancellingId === stay.id} onClick={() => handleCancel(stay.id)}>Huỷ</button>`, các trạng thái khác hiển thị `"—"`.
  - Viết `handleCancel(stayId)`: đặt `cancellingId`, gọi `cancelStay(stayId)`, hiện banner ``{ type: "ok", text: `Đã huỷ đơn #${data.stay.id}` }`` (hoặc `{ type: "err", text: err.message }` khi lỗi), gọi `await refreshList()`, cuối cùng reset `cancellingId` về `null`.
- Trong `pawcare-clinic/frontend/src/styles.css`:
  - Cho `.filter-row` `flex-wrap: wrap; align-items: center;` và bổ sung style nút vô hiệu hoá (`button:disabled { opacity: 0.6; cursor: not-allowed; }`).

- [ ] **Bước 5: Cài dependency frontend (nếu chưa có) và chạy build + test**

Chạy tại `pawcare-clinic/frontend`:
```powershell
if (-not (Test-Path node_modules)) { npm.cmd ci }
node --test src/api/staysApi.test.mjs
npm.cmd run build
```
Kỳ vọng: `staysApi.test.mjs` PASS và `vite build` thành công không có lỗi.

- [ ] **Bước 6: Commit Task 3**

```powershell
git add pawcare-clinic/frontend/src/api/staysApi.js pawcare-clinic/frontend/src/api/staysApi.test.mjs pawcare-clinic/frontend/src/App.jsx pawcare-clinic/frontend/src/styles.css
git commit -m "feat(frontend): add pet name filter input and cancel stay button"
```

---

### Task 4: Kiểm thử tích hợp thực tế với MySQL (`init.sql`), Backend và React UI

**Files:**
- Kiểm chứng trực tiếp (không sửa tệp): `pawcare-clinic/database/init.sql`, backend `:8080`, frontend `:5173`.

- [ ] **Bước 1: Nạp lại CSDL mẫu và khởi động Backend + Frontend**

- Đảm bảo MySQL đang chạy và JDK 17 đã sẵn sàng.
- Dừng backend (nếu đang chạy), nạp lại `pawcare-clinic/database/init.sql` vào MySQL, sau đó bật lại backend (`.\gradlew.bat bootRun` trong `pawcare-clinic/backend`) và bật frontend (`npm.cmd run dev` trong `pawcare-clinic/frontend`).

- [ ] **Bước 2: Chạy kiểm thử API thật (cho bằng chứng mục 2 trong `submission.md`)**

Kiểm tra các ca bắt buộc:
- `GET http://localhost:8080/api/stays?petName=%20milo%20` → `200`, trả về đúng đơn `#1 Milo`.
- `GET http://localhost:8080/api/stays?status=BOOKED&petName=%20m` → `200`, chỉ trả các đơn `BOOKED` chứa chữ `m`/`M` (không gồm `#5 Max`, `#18 Mochi`).
- `GET http://localhost:8080/api/stays?status=UNKNOWN` → `400`, `{"error": "..."}`.
- `POST http://localhost:8080/api/stays/4/cancel` (Kiki `CANCELLED`) → `409`, `{"error": "..."}`.
- `POST http://localhost:8080/api/stays/5/cancel` (Max `COMPLETED`) → `409`, `{"error": "..."}`.
- `POST http://localhost:8080/api/stays/999/cancel` → `404`, `{"error": "..."}`.
- `POST http://localhost:8080/api/stays/abc/cancel` → `400`, `{"error": "..."}`.
- `POST http://localhost:8080/api/stays/1/cancel` (Milo `BOOKED`) → `200`, `stay.status = "CANCELLED"`, xác nhận trong MySQL dòng `id = 1` vẫn tồn tại với `status = 'CANCELLED'`.

- [ ] **Bước 3: Kiểm thử giao diện React tại `http://localhost:5173`**

- Nhập `" milo "` vào ô tên thú cưng, bấm `Lọc` → hiện đúng đơn `Milo`.
- Kết hợp chọn trạng thái `BOOKED` + nhập `"m"` → chỉ hiện các đơn `BOOKED` phù hợp.
- Bấm `Huỷ` ở một đơn `BOOKED` → hiện banner `Đã huỷ đơn #<id>`, trạng thái chuyển `CANCELLED`, nút `Huỷ` biến mất (thay bằng `—`), bộ lọc đang chọn được giữ nguyên.

- [ ] **Bước 4: Chạy kiểm tra cuối cùng trước khi bàn giao**

- Backend: `.\gradlew.bat test` (PASS toàn bộ).
- Frontend: `node --test src/api/staysApi.test.mjs` và `npm.cmd run build` (PASS toàn bộ).
- Git: `git status` sạch (ngoài các tệp đã commit theo kế hoạch).
