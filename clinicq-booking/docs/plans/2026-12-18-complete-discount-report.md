# Mục 3: Hoàn tất khám, mã giảm giá & Báo cáo theo bác sĩ — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Triển khai hoàn tất lịch khám `CHECKED_IN` (phí dịch vụ + mã giảm giá `HEALTH10`), báo cáo theo bác sĩ theo khoảng ngày `[from, to]`, và giao diện React tương ứng.

**Architecture:** Thêm `CompleteAppointmentRequest`, `DoctorReportItem`, `DoctorReportResponse` và `ReportController`. Bổ sung `completeAppointment` và `getDoctorReport` vào `AppointmentService` (và `POST /api/appointments/{id}/complete` vào `AppointmentController`). Trên React, thêm modal Hoàn tất (nền trắng, transition `0.2s`), cột `Tổng thu`, và card Báo cáo theo bác sĩ.

**Tech Stack:** Java 17, Spring Boot 3.3.5, Spring Data JPA, JUnit 5 + Mockito, React 18, Vite 5.

**Spec:** `docs/specs/2026-12-18-complete-discount-report-design.md`

## Global Constraints
- Định dạng lỗi `{ "error": "..." }` với HTTP `400`, `404`, `409`.
- Ngày hệ thống lấy từ `AppointmentService.getToday()` (`CLINICQ_TODAY`); không sửa `.env` hay `init.sql`.
- Tiền lưu số nguyên VND; làm tròn nghìn đồng (`>= 500` lên, `< 500` bỏ).
- `discountCode` phân biệt hoa/thường và không `trim` dấu cách; chỉ chấp nhận `null`, `""`, hoặc chính xác `"HEALTH10"`.

## Review Focus
- `serviceFee` là số thập phân (`12.5`), chuỗi (`"abc"`), hoặc số âm (`-1000`) phải trả `400`.
- `discountCode` là `"health10"`, `" HEALTH10"`, `"HEALTH10 "`, hoặc `"   "` phải trả `400`.
- `rescheduleFee` không được tính vào phần giảm giá 10%, nhưng vẫn cộng vào `totalAmount`.
- Sau khi `COMPLETED`, gọi check-in hoặc đổi lịch cho lịch đó phải trả `409`.
- Báo cáo theo bác sĩ khi `from == to` vẫn tính đúng ngày đó; bác sĩ không có lịch nào vẫn xuất hiện với `0, 0, 0` theo `id ASC`; `BOOKED` và `CHECKED_IN` không tính vào bất kỳ cột nào.

---

### Task 1: Backend — Hoàn tất khám (`POST /api/appointments/{id}/complete`) & Ca kiểm check-in `#12`

**Files:**
- Create: `backend/src/main/java/com/clinicq/dto/CompleteAppointmentRequest.java`
- Modify: `backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `backend/src/main/java/com/clinicq/controller/AppointmentController.java`
- Modify: `backend/src/test/java/com/clinicq/service/AppointmentServiceCheckInTest.java` (thêm ca kiểm `#12` `10:30` đến `10:50` theo Spec)
- Create: `backend/src/test/java/com/clinicq/service/AppointmentServiceCompleteTest.java`

**Interfaces:**
- Produces: `CompleteAppointmentRequest` (`Object serviceFee`, `String discountCode`)
- Produces: `AppointmentService.completeAppointment(Long id, CompleteAppointmentRequest request) -> Appointment`
- Produces: `POST /api/appointments/{id}/complete` -> `{ "appointment": Appointment }`

- [ ] **Step 1: Write failing unit tests in `AppointmentServiceCompleteTest.java` (+ ca `#12` trong `AppointmentServiceCheckInTest.java`)**
  - `completeWithDiscountRoundingAndCap`:
    - `#9`: `consultationFee=185000`, `serviceFee=150000`, `"HEALTH10"` → `discountAmount=34000`, `totalAmount=301000`, `status=COMPLETED`, `completedDate=TODAY`.
    - `#3`: `consultationFee=200000`, `serviceFee=400000`, `"HEALTH10"` → `discountAmount=50000` (trần), `totalAmount=550000`.
    - Có `rescheduleFee=35000`, `consultationFee=230000`, `serviceFee=0`, `"HEALTH10"` → `discountAmount=23000` (không giảm trên `rescheduleFee`), `totalAmount=242000`.
  - `completeWithoutDiscountOrServiceFee`: `request == null` hoặc `serviceFee == null, discountCode == ""` → `serviceFee=0`, `discountCode=null`, `discountAmount=0`.
  - `completeInvalidServiceFeeOrDiscountCodeThrows400`: `serviceFee=-1`, `serviceFee=12.5`, `serviceFee="abc"`, `discountCode="health10"`, `" HEALTH10"`, `"VIP50"`, `"   "` → `400`.
  - `completeNotFoundThrows404`: id không tồn tại → `404`.
  - `completeNonCheckedInThrows409`: `BOOKED`, `COMPLETED`, `CANCELLED` → `409`.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat test --tests "com.clinicq.service.AppointmentServiceCompleteTest"`
  - Expected: FAIL (`CompleteAppointmentRequest` / `completeAppointment` chưa tồn tại).

- [ ] **Step 3: Implement `CompleteAppointmentRequest`, `AppointmentService.completeAppointment`, and `AppointmentController.completeAppointment`**
  - Validate `serviceFee` qua helper `parseNonNegativeInt(Object rawValue, String fieldName)` (chỉ nhận `null` → `0`, hoặc `Integer`/`Long` trong `[0, Integer.MAX_VALUE]`; `Double`/`Float`/`BigDecimal`/`String`/`Boolean` → `400`).
  - Validate `discountCode`: `null` hoặc `""` → `null`; khác `"HEALTH10"` → `400`.
  - Kiểm tra `404` và `status == CHECKED_IN` (`409`).
  - Tính `discountAmount`, `totalAmount`, cập nhật `status = COMPLETED`, `completedDate = getToday()`, lưu và trả về.

- [ ] **Step 4: Run tests to verify pass**
  - Run: `.\gradlew.bat test --tests "com.clinicq.service.AppointmentServiceCompleteTest" --tests "com.clinicq.service.AppointmentServiceCheckInTest"`
  - Expected: PASS.

---

### Task 2: Backend — Báo cáo theo bác sĩ (`GET /api/reports/doctors`)

**Files:**
- Create: `backend/src/main/java/com/clinicq/dto/DoctorReportItem.java`
- Create: `backend/src/main/java/com/clinicq/dto/DoctorReportResponse.java`
- Create: `backend/src/main/java/com/clinicq/controller/ReportController.java`
- Modify: `backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Create: `backend/src/test/java/com/clinicq/service/AppointmentServiceReportTest.java`

**Interfaces:**
- Produces: `DoctorReportItem` (`doctorId`, `doctorName`, `specialty`, `completedCount`, `cancelledCount`, `revenue`)
- Produces: `DoctorReportResponse` (`from`, `to`, `doctors`)
- Produces: `AppointmentService.getDoctorReport(String rawFrom, String rawTo) -> DoctorReportResponse`
- Produces: `GET /api/reports/doctors?from=&to=` -> `DoctorReportResponse`

- [ ] **Step 1: Write failing unit tests in `AppointmentServiceReportTest.java`**
  - `reportIncludesAllDoctorsInIdOrderAndExcludesBookedCheckedIn`:
    - Có đủ bác sĩ theo `id ASC`, bác sĩ không có lịch trong khoảng có `0, 0, 0`.
    - Lịch `COMPLETED` tăng `completedCount` và cộng `totalAmount` vào `revenue`.
    - Lịch `CANCELLED` tăng `cancelledCount`.
    - Lịch `BOOKED` và `CHECKED_IN` không tính vào chỉ số nào.
    - Biên `from` và `to` được tính gồm hai đầu (`from == appointmentDate` và `to == appointmentDate`).
  - `reportInvalidOrMissingDatesThrow400`: thiếu `from`/`to`, sai định dạng, hoặc `from > to` → `400`.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat test --tests "com.clinicq.service.AppointmentServiceReportTest"`
  - Expected: FAIL (`DoctorReportResponse` / `getDoctorReport` chưa tồn tại).

- [ ] **Step 3: Implement DTOs, `AppointmentService.getDoctorReport`, and `ReportController`**
  - Dùng `parseStrictDate(rawFrom, "from")` và `parseStrictDate(rawTo, "to")`; nếu `from.isAfter(to)` → `400`.
  - Lấy `doctorRepository.findAllByOrderByIdAsc()` và `appointmentRepository.findAllByOrderByIdAsc()`, nhóm theo `doctorId` với lịch có `!appointmentDate.isBefore(from) && !appointmentDate.isAfter(to)`.

- [ ] **Step 4: Run full backend test suite**
  - Run: `.\gradlew.bat test --rerun-tasks`
  - Expected: All tests PASS.

---

### Task 3: Frontend — Modal Hoàn tất, cột Tổng thu & Báo cáo theo bác sĩ

**Files:**
- Modify: `frontend/src/api/appointmentsApi.js`
- Modify: `frontend/src/App.jsx`

**Interfaces:**
- Consumes: `POST /api/appointments/{id}/complete`, `GET /api/reports/doctors?from=&to=`

- [ ] **Step 1: Update `appointmentsApi.js`**
  - Thêm `completeAppointment(id, { serviceFee, discountCode })` và `fetchDoctorReport(from, to)`.

- [ ] **Step 2: Update `App.jsx`**
  - Thêm cột `Tổng thu` (`appointment.status === "COMPLETED" ? money(appointment.totalAmount) : "-"`) trong bảng chính.
  - Ở cột `Thao tác` (cùng 1 dòng): lịch `CHECKED_IN` hiển thị nút **Hoàn tất** mở modal popup `.modal-backdrop.fast` + `.modal-dialog.light` (nền trắng, transition `0.2s`, `modal-row-between` cho `Phí dịch vụ` và `Mã giảm giá`, `modal-footer` cho `Huỷ` và `Xác nhận hoàn tất`).
  - Thêm card **Báo cáo theo bác sĩ** ở dưới cùng: input `Từ ngày` (`from`), `Đến ngày` (`to`), nút `Xem báo cáo`, và bảng hiển thị `ID`, `Bác sĩ`, `Chuyên khoa`, `Lượt khám xong`, `Lịch huỷ`, `Doanh thu`.

- [ ] **Step 3: Verify frontend build**
  - Run: `npm run build` (trong `frontend/`)
  - Expected: Build succeeds with 0 errors.
