# Design Spec — Mục 1: Sửa lỗi tìm tên, lọc chuyên khoa & Check-in

## 1. Mục tiêu & Phạm vi
Khắc phục lỗi tìm kiếm tên bệnh nhân, bổ sung lọc theo chuyên khoa bác sĩ, và triển khai chức năng check-in cho lễ tân trên cả Backend (Spring Boot) và Frontend (React + Vite).

- **Trong phạm vi:**
  - `GET /api/appointments`: sửa lọc `patient`, thêm lọc `specialty`.
  - `POST /api/appointments/{id}/check-in` (hoặc `PATCH`): check-in lịch `BOOKED` trong ngày `TODAY`.
  - Giao diện React: thêm ô chọn chuyên khoa ở thanh lọc, thêm thao tác Check-in (nhập `arrivalTime` dạng `HH:mm`) cho các lịch `BOOKED`.
- **Ngoài phạm vi:** Đổi lịch có tính phí (Mục 2), hoàn tất khám & mã giảm giá & báo cáo (Mục 3), không sửa `CLINICQ_TODAY` hay dữ liệu mẫu gốc trong `init.sql`.

## 2. Ràng buộc
- Tuân thủ `docs/AGENTS.md`: định dạng lỗi `{ "error": "..." }` với HTTP `400` / `404` / `409`; ngày hệ thống lấy từ `AppointmentService.getToday()` (`CLINICQ_TODAY`); không làm hỏng các API/UI hiện có.

## 3. Các hướng tiếp cận đã cân nhắc (cho quy tắc 4.3 — trễ > 15 phút)
- **Hướng A (Đã chọn):** Từ chối check-in với `409 Conflict` và **giữ nguyên trạng thái `BOOKED`**. Tránh mất lịch nếu lễ tân nhập nhầm giờ và giữ khả năng đổi lịch ở Mục 2.
- **Hướng B (Không chọn):** Trả về `409` và tự động chuyển sang `CANCELLED`. Dễ gây mất lịch ngoài ý muốn khi nhập sai giờ.

## 4. Thiết kế chi tiết

### 4.1. Tìm kiếm tên bệnh nhân (`patient`)
- `patientFilter` được `trim()` trước khi kiểm tra.
- Nếu `patientFilter == null` hoặc sau khi `trim()` bị rỗng (`isEmpty()`) → **không lọc**.
- So sánh không phân biệt chữ hoa/thường (`toLowerCase(Locale.ROOT).contains(...)`).
- VD: `"nguyen"`, `" Nguyen"`, `"NGUYEN "` đều khớp `#1` (`Nguyen Van An`), `#8` (`Nguyen Thu Ha`), `#19` (`Nguyen Duc Long`).

### 4.2. Lọc theo chuyên khoa (`specialty`)
- `GET /api/appointments` nhận thêm `@RequestParam(required = false) String specialty`.
- Nếu `specialty` có giá trị (sau khi `trim()` khác rỗng):
  - Parse theo `Specialty.valueOf(specialty.trim())` (chấp nhận `GENERAL`, `PEDIATRICS`, `DERMATOLOGY`).
  - Giá trị không hợp lệ → trả về `400 Bad Request` (`{ "error": "Invalid specialty filter" }`).
- Lọc các lịch có `appointment.getDoctor().getSpecialty() == targetSpecialty`.
- Kết hợp đồng thời (AND) với `status` và `patient`.
- **Frontend:** Thêm `<select>` chuyên khoa (`Tất cả chuyên khoa`, `GENERAL`, `PEDIATRICS`, `DERMATOLOGY`) vào `.filter-row` và truyền `specialty` vào `fetchAppointments`.

### 4.3. Check-in bệnh nhân
- **Endpoint:** `POST /api/appointments/{id}/check-in`
  - Request body: `{ "arrivalTime": "HH:mm" }` (DTO `CheckInRequest`).
  - Response `200 OK`: `{ "appointment": <Appointment> }`.
- **Quy tắc kiểm tra (theo thứ tự hợp lý):**
  1. Validate `arrivalTime`: thiếu hoặc sai định dạng `HH:mm` → `400` (dùng `AppointmentService.parseClockTime(arrivalTime, "arrivalTime")`).
  2. Tìm lịch theo `id`: không tồn tại → `404` (`"Appointment not found"`).
  3. Kiểm tra trạng thái: chỉ cho phép `BOOKED`; trạng thái khác (`CHECKED_IN`, `COMPLETED`, `CANCELLED`) → `409`.
  4. Kiểm tra ngày hẹn: `appointment.getAppointmentDate().equals(getToday())`; khác ngày `TODAY` → `409`.
  5. Kiểm tra giờ đến: hợp lệ nếu `arrivalTime` không muộn hơn `startTime.plusMinutes(15)` (tức `!arrivalTime.isAfter(startTime.plusMinutes(15))`). Đến sớm, đúng giờ, hoặc trễ ≤ 15 phút đều hợp lệ; trễ > 15 phút → `409` (giữ nguyên `BOOKED` theo Hướng A).
  6. Cập nhật `status = CHECKED_IN`, `arrivalTime = parsedArrivalTime`, lưu DB và trả về `appointment`.
- **Frontend:**
  - Trong bảng danh sách lịch, hiển thị thêm cột `Giờ đến` (hoặc hiển thị `arrivalTime` nếu có) và cột `Thao tác`.
  - Với dòng có trạng thái `BOOKED`: cung cấp ô nhập giờ đến (`HH:mm`, hoặc input text/time) và nút `Check-in`; gọi API, cập nhật banner thành công/lỗi và refresh danh sách.

## 5. Phần để builder tự quyết trong lúc lập kế hoạch
- Tên DTO (`CheckInRequest`), tên method trong `AppointmentService` / `AppointmentController`, và chi tiết unit/integration test (JUnit / MockMvc) + build verification.
