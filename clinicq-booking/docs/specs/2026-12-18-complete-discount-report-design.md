# Design Spec —  Hoàn tất khám, mã giảm giá và báo cáo theo bác sĩ

## 1. Mục tiêu & Phạm vi
Triển khai chức năng hoàn tất lượt khám (`CHECKED_IN` → `COMPLETED`) có tính phí dịch vụ và mã giảm giá `HEALTH10`, đồng thời bổ sung báo cáo doanh thu/lượt khám theo bác sĩ trên Backend và Frontend React.

- **Trong phạm vi:**
  - `POST /api/appointments/{id}/complete`
  - `GET /api/reports/doctors?from=YYYY-MM-DD&to=YYYY-MM-DD`
  - Giao diện React: nút **Hoàn tất** + modal popup nhập `serviceFee` và `discountCode`, hiển thị `Tổng thu`, và khu vực **Báo cáo theo bác sĩ**.
- **Ngoài phạm vi:** Không sửa `CLINICQ_TODAY` hay dữ liệu mẫu trong `init.sql`.

## 2. Ràng buộc
- Tuân thủ `docs/AGENTS.md`: định dạng lỗi `{ "error": "..." }` (`400`, `404`, `409`), tiền lưu số nguyên VND, làm tròn nghìn đồng (`>= 500` lên, `< 500` bỏ), ngày hệ thống lấy từ `AppointmentService.getToday()`.

## 3. Quy tắc tự quyết (Check-in trễ quá 15 phút)
- **Câu hỏi:** Đề không quy định trường hợp bệnh nhân đến trễ quá 15 phút so với giờ hẹn khi check-in (VD `#12` hẹn `10:30`, đến `10:50`). Hệ thống xử lý như thế nào?
- **Quyết định:**
  - **Có cho check-in không?** Không — trả về HTTP `409 Conflict` (`"Patient is more than 15 minutes late"`).
  - **Trạng thái lịch:** Giữ nguyên `BOOKED`.
  - **Có tính phí không?** Không phát sinh phí khi check-in bị từ chối.
  - **Lễ tân làm gì tiếp?** Hướng dẫn bệnh nhân sử dụng chức năng **Đổi lịch** sang khung giờ/ngày phù hợp (áp dụng phí đổi lịch theo quy tắc báo trước nếu có), hoặc huỷ lịch nếu bệnh nhân không đợi được.
- **Lý do:** Giữ nguyên `BOOKED` giúp tránh mất slot ngoài ý muốn khi lễ tân nhập nhầm giờ đến, đồng thời giữ tính nhất quán với chức năng đổi lịch của Mục 2.
- **Ca kiểm (Test case):** Lịch `#12` hẹn ngày `TODAY` (`2026-12-23`) lúc `10:30`, gọi `POST /api/appointments/12/check-in` với `{ "arrivalTime": "10:50" }` → trả về `409 Conflict`, `status` vẫn là `BOOKED`, `arrivalTime` vẫn `null`.

## 4. Thiết kế chi tiết

### 4.1. Hoàn tất khám (`POST /api/appointments/{id}/complete`)
- **Request body (`CompleteAppointmentRequest`):** `{ "serviceFee": 150000, "discountCode": "HEALTH10" }` (body có thể bỏ trống hoặc thiếu từng trường).
- **Quy tắc kiểm tra:**
  1. `serviceFee`:
     - Nếu `null` → `0`.
     - Phải là số nguyên `>= 0` (số âm, số thập phân như `12.5`, chuỗi `"abc"`, boolean → `400`).
  2. `discountCode`:
     - Nếu `null` hoặc `""` (chuỗi rỗng) → không giảm (`discountCode = null`, `discountAmount = 0`).
     - Nếu khác `""` → phải khớp chính xác `"HEALTH10"` (phân biệt hoa/thường, không `trim` dấu cách); mọi giá trị khác (VD `"health10"`, `" HEALTH10"`, `"VIP50"`, `"   "`) → `400`.
  3. Tìm lịch theo `id` → không tồn tại `404`.
  4. Trạng thái: chỉ `CHECKED_IN` được hoàn tất; trạng thái khác (`BOOKED`, `COMPLETED`, `CANCELLED`) → `409`.
- **Tính tiền:**
  - Nếu dùng `"HEALTH10"`:
    - `rawDiscount = 0.10 * (consultationFee + serviceFee)`
    - `roundedDiscount = (int) (Math.round(rawDiscount / 1000.0) * 1000)`
    - `discountAmount = Math.min(50000, roundedDiscount)` (phí đổi lịch `rescheduleFee` không được giảm).
  - Ngược lại: `discountAmount = 0`.
  - `totalAmount = consultationFee + rescheduleFee + serviceFee - discountAmount`.
- **Cập nhật & Phản hồi (`200 OK`):**
  - Lưu `serviceFee`, `discountCode` (`"HEALTH10"` hoặc `null`), `discountAmount`, `totalAmount`, `status = COMPLETED`, `completedDate = getToday()`.
  - Trả về `{ "appointment": <Appointment> }`.
  - Sau khi `COMPLETED`, gọi check-in hoặc đổi lịch cho lịch đó đều trả `409` (đã đảm bảo ở Mục 1 & Mục 2).

### 4.2. Báo cáo theo bác sĩ (`GET /api/reports/doctors`)
- **Query params:** `from` (`YYYY-MM-DD`), `to` (`YYYY-MM-DD`).
- **Kiểm tra:** thiếu `from`/`to`, sai định dạng/ngày không tồn tại (`parseStrictDate`), hoặc `from.isAfter(to)` → `400`.
- **Logic:**
  - Lấy toàn bộ bác sĩ theo `id ASC` (`doctorRepository.findAllByOrderByIdAsc()`).
  - Lọc các lịch có `appointmentDate` nằm trong `[from, to]` (gồm hai đầu: `!date.isBefore(from) && !date.isAfter(to)`).
  - Với mỗi bác sĩ, tính:
    - `completedCount`: số lịch `COMPLETED`
    - `cancelledCount`: số lịch `CANCELLED`
    - `revenue`: tổng `totalAmount` của các lịch `COMPLETED`
  - Lịch `BOOKED` và `CHECKED_IN` không tính vào chỉ số nào. Bác sĩ không có lịch trong khoảng vẫn xuất hiện với giá trị `0`. Không xếp hạng.
- **Response `200 OK`:**
  ```json
  {
    "from": "2026-12-01",
    "to": "2026-12-31",
    "doctors": [
      {
        "doctorId": 1,
        "doctorName": "Nguyen Thi Lan",
        "specialty": "GENERAL",
        "completedCount": 0,
        "cancelledCount": 1,
        "revenue": 0
      }
    ]
  }
  ```

### 4.3. Frontend React
- **API (`appointmentsApi.js`):** Thêm `completeAppointment(id, { serviceFee, discountCode })` và `fetchDoctorReport(from, to)`.
- **Giao diện (`App.jsx`):**
  - Bảng lịch khám: hiển thị cột `Tổng thu` (`money(appointment.totalAmount)` cho lịch `COMPLETED`, hoặc `-`).
  - Cột `Thao tác` (cùng 1 dòng): lịch `CHECKED_IN` có thêm nút **Hoàn tất** mở modal popup nền trắng chữ tối (transition `0.2s`), gồm input `Phí dịch vụ (VND)` và `Mã giảm giá` (`HEALTH10`), nút `Huỷ` và `Xác nhận hoàn tất` ở footer.
  - Card **Báo cáo theo bác sĩ** ở cuối trang: chọn `Từ ngày` (`from`), `Đến ngày` (`to`), nút `Xem báo cáo`, hiển thị bảng đủ các bác sĩ (`ID`, `Bác sĩ`, `Chuyên khoa`, `Lượt khám xong`, `Lịch huỷ`, `Doanh thu`).
