# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 07
- **Họ và tên:** Phạm Phương Anh
- **Lớp:** HN-KS24_CNTT1
- **Link repository GitHub:**
- **Hệ điều hành:** (Windows / macOS)
- **Phiên bản Java, Node.js:**

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp bệnh nhân đến trễ quá 15 phút (mục 4.3):

```text
- Quy ước dự án: docs/AGENTS.md
- Đặc tả (Specs):
    - 2026-12-18-search-specialty-checkin-design.md (docs/specs/2026-12-18-search-specialty-checkin-design.md)
    - 2026-12-18-reschedule-history-design.md (docs/specs/2026-12-18-reschedule-history-design.md)
    - 2026-12-18-complete-discount-report-design.md (docs/specs/2026-12-18-complete-discount-report-design.md)
- Kế hoạch (Plans):
    - 2026-12-18-search-specialty-checkin.md (docs/plans/2026-12-18-search-specialty-checkin.md)
    - 2026-12-18-reschedule-history.md (docs/plans/2026-12-18-reschedule-history.md)
    - 2026-12-18-complete-discount-report.md (docs/plans/2026-12-18-complete-discount-report.md)

- Tệp và mục chứa quyết định trường hợp bệnh nhân đến trễ quá 15 phút:
    - Chính: 2026-12-18-complete-discount-report-design.md
    - Ngoài ra có nêu hướng chọn ở 2026-12-18-search-specialty-checkin-design.md
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Tìm tên, lọc chuyên khoa, check-in)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: tìm `nguyen`, tìm có dấu cách, chuyên khoa sai, check-in trễ đúng 15 phút, check-in khác ngày hẹn, giờ đến sai, lịch không tồn tại).

```shell
1. Tìm tên không phân biệt hoa thường:
   GET http://localhost:8080/api/appointments?patient=nguyen

2. Tìm tên có dấu cách đầu/cuối:
   GET http://localhost:8080/api/appointments?patient=%20Nguyen%20

3. Lọc chuyên khoa hợp lệ:
   GET http://localhost:8080/api/appointments?specialty=PEDIATRICS

4. Lọc chuyên khoa sai:
   GET http://localhost:8080/api/appointments?specialty=CARDIOLOGY

5. Check-in trễ đúng 15 phút (#20: 16:00 -> 16:15, ngày TODAY 2026-12-23):
   POST http://localhost:8080/api/appointments/20/check-in
   Body: {"arrivalTime":"16:15"}

6. Check-in khác ngày hẹn (#4: 2026-12-24):
   POST http://localhost:8080/api/appointments/4/check-in
   Body: {"arrivalTime":"09:00"}

7. Check-in giờ đến sai định dạng (#12):
   POST http://localhost:8080/api/appointments/12/check-in
   Body: {"arrivalTime":"25:99"}

8. Check-in lịch không tồn tại (#999):
   POST http://localhost:8080/api/appointments/999/check-in
   Body: {"arrivalTime":"09:00"}
```

```text
1. 200 OK   -> trả về 3 lịch khớp (#1 Nguyen Van An, #8 Nguyen Thu Ha, #19 Nguyen Duc Long).
2. 200 OK   -> trim dấu cách, vẫn trả về đủ 3 lịch (#1, #8, #19).
3. 200 OK   -> trả về 8 lịch của các bác sĩ chuyên khoa PEDIATRICS (#3, #4, #5, #11, #15, #16, #19, #21).
4. 400 Bad Request -> {"error":"Invalid specialty filter"}
5. 200 OK   -> status: CHECKED_IN, arrivalTime: "16:15".
6. 409 Conflict    -> {"error":"Can only check in on the appointment date (TODAY)"}
7. 400 Bad Request -> {"error":"arrivalTime is not a valid time"}
8. 404 Not Found   -> {"error":"Appointment not found"}
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Đổi lịch và lịch sử)

Ghi các ca: báo trước từ 3 ngày, báo trước 1–2 ngày (có làm tròn), đổi đúng ngày hẹn, trùng khung giờ bác sĩ, đổi vào khung giờ của lịch đã huỷ, đổi lần 3, ngày hoặc giờ mới sai, lịch đã qua, xem lịch sử.

```shell
1. Báo trước >= 3 ngày:
   POST http://localhost:8080/api/appointments/5/reschedule
   Body: {"newDate":"2026-12-28","newStartTime":"10:30"}

2. Báo trước 1–2 ngày (có làm tròn):
   POST http://localhost:8080/api/appointments/23/reschedule
   Body: {"newDate":"2026-12-25","newStartTime":"09:00"}

3. Đổi đúng ngày hẹn (TODAY 2026-12-23):
   POST http://localhost:8080/api/appointments/2/reschedule
   Body: {"newDate":"2026-12-29","newStartTime":"09:00"}

4. Trùng khung giờ bác sĩ (#21 -> slot #4 BS #4):
   POST http://localhost:8080/api/appointments/21/reschedule
   Body: {"newDate":"2026-12-28","newStartTime":"11:00"}

5. Đổi vào khung giờ lịch đã huỷ (#6 -> slot #7 CANCELLED BS #5):
   POST http://localhost:8080/api/appointments/6/reschedule
   Body: {"newDate":"2026-12-27","newStartTime":"14:00"}

6. Đổi lần 3 (#8 đã đổi 2 lần):
   POST http://localhost:8080/api/appointments/8/reschedule
   Body: {"newDate":"2026-12-30","newStartTime":"15:00"}

7. Ngày mới / giờ mới sai (#11):
   POST http://localhost:8080/api/appointments/11/reschedule
   Body: {"newDate":"2026-12-23","newStartTime":"08:00"} | {"newDate":"2026-12-30","newStartTime":"12:00"}

8. Lịch đã qua (#10 ngày 2026-12-20):
   POST http://localhost:8080/api/appointments/10/reschedule
   Body: {"newDate":"2026-12-28","newStartTime":"09:00"}

9. Xem lịch sử (#6):
   GET http://localhost:8080/api/appointments/6/reschedule-history
```

```text
1. 200 OK   -> fee: 0, appointmentDate: "2026-12-28", startTime: "10:30" (báo trước >= 3 ngày miễn phí).
2. 200 OK   -> fee: 23000 (150000 * 15% = 22500 làm tròn lên 23000), rescheduleCount: 1, rescheduleFee: 23000.
3. 200 OK   -> fee: 56000 (185000 * 30% = 55500 làm tròn lên 56000), rescheduleFee: 56000 (ghi nhận trong history id=4 của #2).
4. 409 Conflict -> {"error":"Doctor already has an appointment in this slot"}
5. 200 OK   -> cho phép đổi vào slot 2026-12-27 14:00 của lịch #7 đã huỷ (fee: 38000, ghi nhận ở history id=5 của #6).
6. 409 Conflict -> {"error":"Appointment has reached the maximum of 2 reschedules"}
7. 400 Bad Request -> {"error":"newDate must be between tomorrow and 14 days after TODAY"} | {"error":"newStartTime must be a slot at :00 or :30, 08:00-11:30 or 13:30-16:30"}
8. 409 Conflict -> {"error":"Past appointments cannot be rescheduled"}
9. 200 OK   -> {"history":[{"id":5,"oldDate":"2026-12-25","oldTime":"14:00","newDate":"2026-12-27","newTime":"14:00","fee":38000,"rescheduledDate":"2026-12-23"}]}
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Hoàn tất khám và báo cáo)

Ghi các ca: hoàn tất không mã, mã giảm dưới trần, mã chạm trần, phí dịch vụ sai, mã sai, hoàn tất lịch chưa check-in, bệnh nhân đến trễ quá 15 phút (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
1. Hoàn tất không mã (#1):
   POST http://localhost:8080/api/appointments/1/complete
   Body: {"serviceFee":50000}

2. Mã giảm dưới trần (#3):
   POST http://localhost:8080/api/appointments/3/complete
   Body: {"serviceFee":100000,"discountCode":"HEALTH10"}

3. Mã chạm trần (#20):
   POST http://localhost:8080/api/appointments/20/complete
   Body: {"serviceFee":300000,"discountCode":"HEALTH10"}

4. Phí dịch vụ sai (#9):
   POST http://localhost:8080/api/appointments/9/complete
   Body: {"serviceFee":-1000}

5. Mã giảm giá sai (#9):
   POST http://localhost:8080/api/appointments/9/complete
   Body: {"serviceFee":0,"discountCode":"VIP50"}

6. Hoàn tất lịch chưa check-in (#11 BOOKED):
   POST http://localhost:8080/api/appointments/11/complete
   Body: {"serviceFee":0}

7. Bệnh nhân đến trễ quá 15 phút (#12 hẹn 10:30, đến 10:50):
   POST http://localhost:8080/api/appointments/12/check-in
   Body: {"arrivalTime":"10:50"}

8. Báo cáo một khoảng ngày:
   GET http://localhost:8080/api/reports/doctors?from=2026-12-01&to=2026-12-31

9. Báo cáo sai tham số (from > to):
   GET http://localhost:8080/api/reports/doctors?from=2026-12-31&to=2026-12-01
```

```text
1. 200 OK   -> status: COMPLETED, discountAmount: 0, totalAmount: 200000 (150000 + 50000).
2. 200 OK   -> status: COMPLETED, discountCode: "HEALTH10", discountAmount: 30000 (10% * 300000), totalAmount: 270000.
3. 200 OK   -> status: COMPLETED, discountCode: "HEALTH10", discountAmount: 50000 (10% * 620000 = 62000 chạm trần 50000), totalAmount: 570000.
4. 400 Bad Request -> {"error":"serviceFee must be >= 0"}
5. 400 Bad Request -> {"error":"Invalid discountCode"}
6. 409 Conflict    -> {"error":"Only CHECKED_IN appointments can be completed"}
7. 409 Conflict    -> {"error":"Patient is more than 15 minutes late"} (giữ nguyên trạng thái BOOKED, không tính phí).
8. 200 OK   -> trả về đủ 6 bác sĩ theo id tăng dần (VD: BS #1 completedCount=1, cancelledCount=1, revenue=200000; BS #6 completedCount=2, cancelledCount=0, revenue=938000).
9. 400 Bad Request -> {"error":"from must not be after to"}
```

---

## 5. Phản biện mã agent – `sample-agent.diff`

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `if (appointment.getRescheduleCount() > MAX_RESCHEDULE_COUNT)` | Cho phép đổi lịch lần thứ 3 thay vì chặn ở tối đa 2 lần. VD: lịch `#8` (Nguyen Thu Ha) đã có `reschedule_count = 2`, khi đổi lịch tiếp thì `2 > 2` là `false` nên hệ thống vẫn cho đổi thành công (`reschedule_count` lên `3`) thay vì trả `409 Conflict`. | Đổi điều kiện thành `>=`: `if (appointment.getRescheduleCount() >= MAX_RESCHEDULE_COUNT)` |
| 2 | `appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTime(doctorId, newDate, newStartTime)` | Tính cả lịch `CANCELLED` là đang giữ chỗ nên chặn nhầm khi đổi vào khung giờ trống của lịch đã hủy. VD: lịch `#6` (Vu Ngoc Mai, BS `#5`) đổi sang khung `2026-12-27 14:00` của lịch `#7` (Bui Quang Huy, BS `#5`, trạng thái `CANCELLED`) bị báo lỗi `409 Conflict` trùng giờ. | Dùng `hasConflict(doctorId, appointment.getId(), newDate, newStartTime)` (chỉ xét các trạng thái giữ chỗ `BOOKED`, `CHECKED_IN`, `COMPLETED`). |
| 3 | `int fee = appointment.getConsultationFee() * percent / 100 / 1000 * 1000;` | Chia nguyên làm tròn xuống (cắt phần lẻ) thay vì làm tròn nghìn đồng theo quy tắc `>= 500` làm tròn lên. VD: lịch `#4` (Pham Minh Chau, phí `230000`, `2026-12-24`, báo trước 1 ngày = `15%` -> `34500` VND) bị tính thành `34000` VND thay vì `35000` VND (hoặc lịch `#2` đổi cùng ngày `30%` -> `55500` bị tính thành `55000` thay vì `56000`). | Làm tròn đến hàng nghìn: `int fee = (int) Math.round((appointment.getConsultationFee() * percent / 100.0) / 1000.0) * 1000;` (hoặc `(amount + 500) / 1000 * 1000`). |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). 
Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
(Dán kết quả tại đây)
```
