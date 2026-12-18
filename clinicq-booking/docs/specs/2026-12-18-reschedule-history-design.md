# Design Spec — Mục 2: Đổi lịch khám có tính phí và lưu lịch sử

## 1. Mục tiêu & Phạm vi
Cho phép lễ tân đổi ngày/giờ cho lịch khám `BOOKED` (tối đa 2 lần, tính phí theo số ngày báo trước, lưu lịch sử vào MySQL) và xem lịch sử đổi lịch của từng lịch khám trên giao diện React.

- **Trong phạm vi:**
  - Bảng MySQL & Entity `RescheduleHistory` (`reschedule_history`).
  - API `POST /api/appointments/{id}/reschedule` và `GET /api/appointments/{id}/reschedule-history`.
  - Giao diện React: nút **Đổi lịch** (nhập `newDate`, `newStartTime`), nút **Lịch sử**, hiển thị số lần đổi & tổng phí đổi lịch.
- **Ngoài phạm vi:** Hoàn tất khám, mã giảm giá, báo cáo theo bác sĩ (Mục 3); không thay đổi `CLINICQ_TODAY` hay dữ liệu mẫu có sẵn trong `init.sql`.

## 2. Ràng buộc
- Tuân thủ `docs/AGENTS.md`: định dạng lỗi `{ "error": "..." }` (`400`, `404`, `409`), tiền lưu số nguyên VND, làm tròn nghìn đồng (`>= 500` làm tròn lên, `< 500` bỏ), ngày hệ thống lấy từ `AppointmentService.getToday()`.
- Bác sĩ (`doctor`) và phí khám (`consultationFee`) giữ nguyên khi đổi lịch.

## 3. Thiết kế chi tiết

### 3.1. Database (`reschedule_history`)
Thêm bảng trong `database/init.sql` và entity `RescheduleHistory`:
- `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
- `appointment_id` (`BIGINT NOT NULL`, FK → `appointments(id)`)
- `old_date` (`DATE NOT NULL`)
- `old_time` (`TIME NOT NULL`)
- `new_date` (`DATE NOT NULL`)
- `new_time` (`TIME NOT NULL`)
- `fee` (`INT NOT NULL`)
- `rescheduled_date` (`DATE NOT NULL` — lưu giá trị `TODAY`)

### 3.2. Backend API

#### `POST /api/appointments/{id}/reschedule`
- **Request body (`RescheduleRequest`):** `{ "newDate": "YYYY-MM-DD", "newStartTime": "HH:mm" }`
- **Response `200 OK`:**
  ```json
  {
    "appointment": { ... },
    "fee": 35000,
    "history": [ ... ]
  }
  ```
- **Thứ tự kiểm tra:**
  1. `newDate`: đúng `YYYY-MM-DD` và là ngày có thật (`parseStrictDate`), phải thỏa `newDate.isAfter(today)` và `!newDate.isAfter(today.plusDays(14))` (từ `TODAY + 1` đến `TODAY + 14`) → sai trả `400`.
  2. `newStartTime`: khung giờ hợp lệ (`parseSlotTime`: `:00` hoặc `:30`, `08:00-11:30` hoặc `13:30-16:30`) → sai trả `400`.
  3. Tìm lịch theo `id` → không tồn tại trả `404`.
  4. Trạng thái: chỉ `BOOKED` được đổi; `CHECKED_IN`, `COMPLETED`, `CANCELLED` → `409`.
  5. Lịch đã qua: `appointmentDate.isBefore(today)` → `409` (`appointmentDate.equals(today)` vẫn đổi được).
  6. Số lần đổi: `rescheduleCount >= 2` → `409`.
  7. Trùng chính ngày/giờ hiện tại: `newDate.equals(appointmentDate) && newStartTime.equals(startTime)` → `400`.
  8. Trùng khung giờ bác sĩ: `hasConflict(doctorId, newDate, newStartTime)` (với các trạng thái `BOOKED`, `CHECKED_IN`, `COMPLETED`) → `409`.
- **Tính phí đổi lịch (tính riêng mỗi lần, trên `consultationFee`):**
  - `daysNotice = ChronoUnit.DAYS.between(today, oldDate)`
  - `daysNotice >= 3`: `0%`
  - `daysNotice == 1 || daysNotice == 2`: `15%`
  - `daysNotice == 0`: `30%`
  - Làm tròn đến nghìn đồng: `fee = (int) (Math.round((consultationFee * rate / 100.0) / 1000.0) * 1000)`.
- **Cập nhật & Lưu trữ (`@Transactional`):**
  - Tạo bản ghi `RescheduleHistory` (`oldDate`, `oldTime`, `newDate`, `newTime`, `fee`, `rescheduledDate = today`).
  - Cập nhật `appointment`: `appointmentDate = newDate`, `startTime = newStartTime`, `rescheduleCount += 1`, `rescheduleFee += fee`.
  - Trả về `appointment`, `fee` (phí của lần đổi này), và `history` (danh sách `RescheduleHistory` của lịch theo `id ASC`).

#### `GET /api/appointments/{id}/reschedule-history`
- Kiểm tra lịch tồn tại (`404` nếu không thấy).
- Trả về `{ "history": List<RescheduleHistory> }` theo `id ASC`.

### 3.3. Frontend React
- **API (`appointmentsApi.js`):** Thêm `rescheduleAppointment(id, { newDate, newStartTime })` và `fetchRescheduleHistory(id)`.
- **Giao diện (`App.jsx`):**
  - Bảng lịch khám hiển thị thêm thông tin `Đổi lịch` (`rescheduleCount/2` lần, `rescheduleFee`).
  - Cột `Thao tác`: bố trí các nút/ô nhập trên **cùng 1 dòng** (`display: flex; gap: 6px; align-items: center; flex-wrap: nowrap; white-space: nowrap`):
    - Lịch `BOOKED`: ô nhập `HH:mm` + nút **Check-in** (đã có), nút **Đổi lịch** (mở panel/form chọn `newDate` và `newStartTime` ở dưới bảng để không làm vỡ dòng).
    - Mọi lịch: nút **Lịch sử** gọi `fetchRescheduleHistory(id)` hiển thị panel lịch sử đổi lịch (`oldDate oldTime → newDate newTime`, `fee`, `rescheduledDate`), đảm bảo tải lại trang vẫn xem được từ DB.
