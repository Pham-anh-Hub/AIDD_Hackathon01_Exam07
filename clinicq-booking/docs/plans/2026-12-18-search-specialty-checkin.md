# Mục 1: Sửa lỗi tìm tên, lọc chuyên khoa & Check-in — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sửa lỗi tìm tên bệnh nhân, bổ sung lọc theo chuyên khoa bác sĩ, và thêm chức năng check-in (Hướng A) trên Backend (Spring Boot) và Frontend (React).

**Architecture:** Cập nhật `AppointmentService` và `AppointmentController` để xử lý lọc `patient` + `specialty` ở `GET /api/appointments` và thêm endpoint `POST /api/appointments/{id}/check-in`. Trên Frontend, mở rộng `appointmentsApi.js` và `App.jsx` với dropdown chuyên khoa và thao tác check-in tại từng dòng `BOOKED`.

**Tech Stack:** Java 17, Spring Boot 3.3.5, JUnit 5 + Mockito/MockMvc, React 18, Vite 5.

**Spec:** `docs/specs/2026-12-18-search-specialty-checkin-design.md`

## Global Constraints
- Định dạng lỗi: `{ "error": "..." }` với HTTP `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái/quy tắc).
- Ngày hệ thống lấy từ `AppointmentService.getToday()` (`CLINICQ_TODAY`); không sửa `.env` hay `init.sql`.
- Tên tệp, lớp, biến, hàm mới đặt bằng tiếng Anh có nghĩa; giữ nguyên hành vi các API/UI đã có.

## Review Focus
- `patient="   "` (chỉ có khoảng trắng) không được lọc ra rỗng mà phải trả về toàn bộ danh sách phù hợp các filter khác.
- `specialty` có khoảng trắng hai đầu hoặc sai giá trị (VD `CARDIOLOGY`) phải trả về `400` chứ không `500`.
- `check-in` với body `null`, thiếu `arrivalTime`, hoặc `arrivalTime` sai dạng (`"8:00"`, `"25:00"`) phải trả về `400`.
- `check-in` khi `arrivalTime` trễ đúng 15 phút (`startTime.plusMinutes(15)`) vẫn hợp lệ; trễ 16 phút phải trả `409` và giữ nguyên `BOOKED`.
- `check-in` cho lịch khác ngày `TODAY` hoặc trạng thái `CHECKED_IN`/`COMPLETED`/`CANCELLED` phải trả `409`.

---

### Task 1: Backend — Sửa tìm tên `patient` và thêm lọc `specialty`

**Files:**
- Modify: `backend/src/main/java/com/clinicq/service/AppointmentService.java:85-106`
- Modify: `backend/src/main/java/com/clinicq/controller/AppointmentController.java:21-26`
- Create: `backend/src/test/java/com/clinicq/service/AppointmentServiceFilterTest.java`

**Interfaces:**
- Produces: `AppointmentService.listAppointments(String statusFilter, String patientFilter, String specialtyFilter) -> List<Appointment>`
- Produces: `GET /api/appointments?status=&patient=&specialty=` -> `{ "appointments": List<Appointment> }`

- [ ] **Step 1: Write failing unit tests in `AppointmentServiceFilterTest.java`**
  - `patientFilterCaseInsensitiveAndTrimmed`: `"  NGUYEN "` khớp `"Nguyen Van An"`, `"Nguyen Thu Ha"`.
  - `patientFilterBlankIgnored`: `"   "` không lọc (trả về đủ danh sách).
  - `specialtyFilterValidAndCombined`: lọc `DERMATOLOGY` kết hợp `status="BOOKED"` và `patient="nguyen"`.
  - `specialtyFilterInvalidThrows400`: `"CARDIOLOGY"` ném `ApiException` với `HttpStatus.BAD_REQUEST`.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat test --tests "com.clinicq.service.AppointmentServiceFilterTest"` (trong `backend/`)
  - Expected: FAIL (signature `listAppointments` mới nhận 2 tham số).

- [ ] **Step 3: Implement `listAppointments(String statusFilter, String patientFilter, String specialtyFilter)` & update `AppointmentController`**
  - Trong `AppointmentService`:
    - Parse `specialtyFilter` (nếu non-null và `!specialtyFilter.trim().isEmpty()`) bằng `Specialty.valueOf(specialtyFilter.trim())`; sai → `ApiException(HttpStatus.BAD_REQUEST, "Invalid specialty filter")`.
    - `trimmedPatient = patientFilter == null ? "" : patientFilter.trim()`; nếu `!trimmedPatient.isEmpty()`, lọc `a.getPatientName().toLowerCase(Locale.ROOT).contains(trimmedPatient.toLowerCase(Locale.ROOT))`.
    - Lọc `specialty` trên `a.getDoctor().getSpecialty() == targetSpecialty`.
  - Trong `AppointmentController.listAppointments`: thêm `@RequestParam(required = false) String specialty` và truyền vào `appointmentService.listAppointments(status, patient, specialty)`.

- [ ] **Step 4: Run tests to verify pass**
  - Run: `.\gradlew.bat test --tests "com.clinicq.service.AppointmentServiceFilterTest"`
  - Expected: PASS.

---

### Task 2: Backend — Endpoint Check-in (`POST /api/appointments/{id}/check-in`)

**Files:**
- Create: `backend/src/main/java/com/clinicq/dto/CheckInRequest.java`
- Modify: `backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `backend/src/main/java/com/clinicq/controller/AppointmentController.java`
- Create: `backend/src/test/java/com/clinicq/service/AppointmentServiceCheckInTest.java`

**Interfaces:**
- Produces: `CheckInRequest` (`String arrivalTime` getter/setter)
- Produces: `AppointmentService.checkInAppointment(Long id, CheckInRequest request) -> Appointment`
- Produces: `POST /api/appointments/{id}/check-in` -> `200 OK { "appointment": Appointment }`

- [ ] **Step 1: Write failing unit tests in `AppointmentServiceCheckInTest.java`**
  - `checkInSuccessEarlyOrOnTimeOr15MinLate`: hẹn `08:00` đến `07:55` → `CHECKED_IN`; hẹn `09:00` đến `09:15` → `CHECKED_IN`, lưu `arrivalTime`.
  - `checkInMissingOrInvalidTimeThrows400`: `request == null`, `arrivalTime == "8:00"`, `"25:00"` → `400`.
  - `checkInNotFoundThrows404`: id không tồn tại → `404`.
  - `checkInWrongStatusThrows409`: `CHECKED_IN`, `COMPLETED`, `CANCELLED` → `409`.
  - `checkInWrongDateThrows409`: `appointmentDate != getToday()` → `409`.
  - `checkInMoreThan15MinLateThrows409AndKeepsBooked`: hẹn `09:00` đến `09:16` → `409` và `appointment.getStatus()` vẫn là `BOOKED`, không gọi save.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat test --tests "com.clinicq.service.AppointmentServiceCheckInTest"`
  - Expected: FAIL (`CheckInRequest` / `checkInAppointment` chưa tồn tại).

- [ ] **Step 3: Implement `CheckInRequest`, `AppointmentService.checkInAppointment`, and `AppointmentController.checkIn`**
  - `CheckInRequest`: field `private String arrivalTime;` + getter/setter.
  - `AppointmentService.checkInAppointment(Long id, CheckInRequest request)`:
    1. `LocalTime arrivalTime = parseClockTime(request != null ? request.getArrivalTime() : null, "arrivalTime");`
    2. `Appointment appointment = appointmentRepository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment not found"));`
    3. Nếu `appointment.getStatus() != AppointmentStatus.BOOKED` → `409`.
    4. Nếu `!appointment.getAppointmentDate().equals(getToday())` → `409`.
    5. Nếu `arrivalTime.isAfter(appointment.getStartTime().plusMinutes(15))` → `409`.
    6. Set `status = AppointmentStatus.CHECKED_IN`, `arrivalTime`, `save(appointment)`.
  - `AppointmentController`: `@PostMapping("/{id}/check-in")` trả `Map.of("appointment", appointmentService.checkInAppointment(id, request))`.

- [ ] **Step 4: Run full backend test suite**
  - Run: `.\gradlew.bat test`
  - Expected: All tests PASS.

---

### Task 3: Frontend — Dropdown chuyên khoa & Thao tác Check-in

**Files:**
- Modify: `frontend/src/api/appointmentsApi.js:17-33`
- Modify: `frontend/src/App.jsx:30-143`

**Interfaces:**
- Consumes: `GET /api/appointments?status=&patient=&specialty=`
- Consumes: `POST /api/appointments/{id}/check-in` body `{ arrivalTime }`

- [ ] **Step 1: Update `appointmentsApi.js`**
  - `fetchAppointments({ status = "", patient = "", specialty = "" } = {})`: thêm `if (specialty) params.set("specialty", specialty);`.
  - Thêm `checkInAppointment(id, arrivalTime)` gọi `POST /api/appointments/${id}/check-in` với `{ arrivalTime }`.

- [ ] **Step 2: Update `App.jsx`**
  - Thêm `specialty: ""` vào `filters` state; thêm `<select>` chuyên khoa (`Tất cả chuyên khoa`, `GENERAL`, `PEDIATRICS`, `DERMATOLOGY`) vào `.filter-row` gọi `changeFilter("specialty", e.target.value)`.
  - Thêm state `checkInTimes` (`{ [appointmentId]: "HH:mm" }`), mặc định rỗng hoặc `appointment.startTime` khi người dùng nhập.
  - Thêm cột `Giờ đến` (hiển thị `appointment.arrivalTime || "-"`) và cột `Thao tác`: với dòng `BOOKED`, render `<input placeholder="HH:mm" ... />` + nút `Check-in` gọi `checkInAppointment(appointment.id, time)`, cập nhật `banner` và gọi `refreshList()`.

- [ ] **Step 3: Verify frontend build**
  - Run: `npm run build` (trong `frontend/`)
  - Expected: Build succeeds with 0 errors.
