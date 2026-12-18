# Mục 2: Đổi lịch khám có tính phí và lưu lịch sử — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Triển khai chức năng đổi lịch khám `BOOKED` (tối đa 2 lần, tính phí 0%/15%/30% làm tròn nghìn đồng, lưu lịch sử vào MySQL) và giao diện Đổi lịch + Xem lịch sử trên React.

**Architecture:** Thêm entity `RescheduleHistory` (bảng `reschedule_history`) và repository `RescheduleHistoryRepository`. Bổ sung `rescheduleAppointment` (transactional) + `getRescheduleHistory` vào `AppointmentService` và `AppointmentController`. Trên React, giữ các nút thao tác trên cùng 1 dòng và đặt form Đổi lịch + bảng Lịch sử ở card/panel riêng bên dưới bảng chính.

**Tech Stack:** Java 17, Spring Boot 3.3.5, Spring Data JPA, MySQL, JUnit 5 + Mockito, React 18, Vite 5.

**Spec:** `docs/specs/2026-12-18-reschedule-history-design.md`

## Global Constraints
- Định dạng lỗi `{ "error": "..." }` với HTTP `400`, `404`, `409`.
- Ngày hệ thống lấy từ `AppointmentService.getToday()` (`CLINICQ_TODAY`); không sửa `.env`.
- Tiền lưu số nguyên VND; làm tròn nghìn đồng (`>= 500` lên, `< 500` bỏ).
- Bác sĩ và `consultationFee` giữ nguyên khi đổi lịch.

## Review Focus
- `newDate` đúng bằng `TODAY` hoặc `TODAY + 15` ngày phải trả `400` (chỉ nhận `TODAY + 1` .. `TODAY + 14`).
- Đổi lịch về đúng ngày và giờ hiện tại (`newDate == oldDate && newStartTime == oldTime`) phải trả `400`.
- Đổi lịch `#10` (`BOOKED`, ngày `2026-12-20 < TODAY`) hoặc `#8` (`rescheduleCount == 2`) phải trả `409`.
- Đổi lịch vào slot của lịch `CANCELLED` (như `#7`) phải thành công; trùng slot `BOOKED`/`CHECKED_IN`/`COMPLETED` của cùng bác sĩ phải trả `409`.
- Tải lại trang vẫn xem được lịch sử đổi lịch từ MySQL qua `GET /api/appointments/{id}/reschedule-history`.

---

### Task 1: MySQL & JPA — Bảng `reschedule_history`, Entity và Repository

**Files:**
- Modify: `database/init.sql:31-33`
- Create: `backend/src/main/java/com/clinicq/model/RescheduleHistory.java`
- Create: `backend/src/main/java/com/clinicq/repository/RescheduleHistoryRepository.java`

**Interfaces:**
- Produces: `RescheduleHistory` (`id`, `appointment` `@JsonIgnore`, `oldDate`, `oldTime`, `newDate`, `newTime`, `fee`, `rescheduledDate`)
- Produces: `RescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(Long appointmentId) -> List<RescheduleHistory>`

- [ ] **Step 1: Thêm `CREATE TABLE reschedule_history` vào `database/init.sql`**
  - Đặt ngay sau bảng `appointments` với FK `appointment_id REFERENCES appointments(id)`.

- [ ] **Step 2: Tạo entity `RescheduleHistory.java` và `RescheduleHistoryRepository.java`**
  - `oldTime`, `newTime` dùng `@JsonFormat(pattern = "HH:mm")`.
  - `appointment` dùng `@ManyToOne(fetch = FetchType.LAZY, optional = false)` + `@JsonIgnore` để tránh vòng lặp/lazy serialization khi trả JSON.

---

### Task 2: Backend — Logic đổi lịch, tính phí & API endpoints

**Files:**
- Create: `backend/src/main/java/com/clinicq/dto/RescheduleRequest.java`
- Create: `backend/src/main/java/com/clinicq/dto/RescheduleResponse.java`
- Modify: `backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `backend/src/main/java/com/clinicq/controller/AppointmentController.java`
- Create: `backend/src/test/java/com/clinicq/service/AppointmentServiceRescheduleTest.java`

**Interfaces:**
- Consumes: `RescheduleHistory`, `RescheduleHistoryRepository`
- Produces: `AppointmentService.rescheduleAppointment(Long id, RescheduleRequest request) -> RescheduleResponse`
- Produces: `AppointmentService.getRescheduleHistory(Long id) -> List<RescheduleHistory>`
- Produces: `POST /api/appointments/{id}/reschedule` -> `{ "appointment": Appointment, "fee": int, "history": List<RescheduleHistory> }`
- Produces: `GET /api/appointments/{id}/reschedule-history` -> `{ "history": List<RescheduleHistory> }`

- [ ] **Step 1: Write failing unit tests in `AppointmentServiceRescheduleTest.java`**
  - `rescheduleFeeCalculationAndRounding`:
    - Báo trước >= 3 ngày → phí `0`.
    - Báo trước 1 ngày (`consultationFee = 230000`) → `15% * 230000 = 34500` → `35000`; `rescheduleCount` tăng, `rescheduleFee` cộng dồn, lưu `RescheduleHistory`.
    - Báo trước 0 ngày (hẹn đúng `TODAY`, `consultationFee = 185000`) → `30% * 185000 = 55500` → `56000`.
  - `rescheduleInvalidNewDateOrTimeThrows400`: `newDate == TODAY`, `newDate == TODAY + 15`, `newStartTime == "12:00"`, hoặc trùng ngày giờ hiện tại → `400`.
  - `rescheduleNotFoundThrows404`: id không tồn tại → `404`.
  - `rescheduleStatusPastMaxCountOrConflictThrows409`: `CHECKED_IN`/`COMPLETED`/`CANCELLED` → `409`; `oldDate < TODAY` → `409`; `rescheduleCount >= 2` → `409`; trùng slot bác sĩ → `409`.
  - `rescheduleIntoCancelledSlotSucceeds`: `hasConflict` trả `false` (chỉ có lịch `CANCELLED`) → thành công.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat test --tests "com.clinicq.service.AppointmentServiceRescheduleTest"`
  - Expected: FAIL (`RescheduleRequest` / `rescheduleAppointment` chưa tồn tại).

- [ ] **Step 3: Implement DTOs, `AppointmentService.rescheduleAppointment` + `getRescheduleHistory`, and `AppointmentController` endpoints**
  - Inject `RescheduleHistoryRepository` vào `AppointmentService` (giữ constructor tương thích hoặc cập nhật test cũ nếu cần — kiểm tra `AppointmentServiceFilterTest` & `AppointmentServiceCheckInTest`!).
  - Tính phí trong helper `calculateRescheduleFee(int consultationFee, LocalDate today, LocalDate oldDate)`.
  - Annotate `rescheduleAppointment` với `@Transactional`.

- [ ] **Step 4: Run full backend test suite**
  - Run: `.\gradlew.bat test --rerun-tasks`
  - Expected: All tests PASS.

---

### Task 3: Frontend — Nút Đổi lịch, Lịch sử (cùng 1 dòng) & Panel hiển thị

**Files:**
- Modify: `frontend/src/api/appointmentsApi.js`
- Modify: `frontend/src/App.jsx`

**Interfaces:**
- Consumes: `POST /api/appointments/{id}/reschedule`, `GET /api/appointments/{id}/reschedule-history`

- [ ] **Step 1: Update `appointmentsApi.js`**
  - Thêm `rescheduleAppointment(id, { newDate, newStartTime })` và `fetchRescheduleHistory(id)`.

- [ ] **Step 2: Update `App.jsx`**
  - Thêm cột `Đổi lịch` hiển thị `{appointment.rescheduleCount}/2 ({money(appointment.rescheduleFee)})`.
  - Cột `Thao tác` dùng `flexWrap: "nowrap", whiteSpace: "nowrap"` để các nút **Check-in** (khi `BOOKED`), **Đổi lịch** (khi `BOOKED`), và **Lịch sử** (mọi dòng) nằm gọn trên **1 dòng**.
  - Đặt panel **Đổi lịch khám** (chọn `newDate` + `newStartTime`, nút `Xác nhận đổi` / `Đóng`) và panel **Lịch sử đổi lịch** (bảng `Lần`, `Ngày giờ cũ`, `Ngày giờ mới`, `Phí`, `Ngày đổi`) ngay bên dưới bảng chính để không làm vỡ bố cục dòng.

- [ ] **Step 3: Verify frontend build**
  - Run: `npm run build` (trong `frontend/`)
  - Expected: Build succeeds with 0 errors.
