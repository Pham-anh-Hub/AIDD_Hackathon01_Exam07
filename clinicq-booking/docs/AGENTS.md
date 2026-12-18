# Quy ước dự án

- **Ngày hiện tại của hệ thống:** Là `TODAY` (đọc từ `CLINICQ_TODAY` trong `.env`). Không sửa giá trị này.
- **Khung giờ khám:** Mỗi lượt khám dài 30 phút. Giờ bắt đầu có phút là `00` hoặc `30`.
  - Buổi sáng: từ `08:00` đến `11:30`.
  - Buổi chiều: từ `13:30` đến `16:30`.
  - Ví dụ không hợp lệ: `12:00`, `13:00`, `09:15`, `17:00`.
- **Trùng khung giờ:** Một bác sĩ không được có hai lịch cùng ngày, cùng giờ bắt đầu.
  - Giữ khung giờ: `BOOKED` (đã đặt), `CHECKED_IN` (đã đến), `COMPLETED` (khám xong).
  - Không giữ khung giờ: `CANCELLED` (đã huỷ).
- **Phí khám (`consultationFee`):** Lấy theo phí khám của bác sĩ tại thời điểm đặt lịch. Tiền được lưu dưới dạng số nguyên VND.
- **Quy tắc làm tròn:** Làm tròn đến nghìn đồng — phần lẻ từ `500` đồng trở lên làm tròn lên, dưới `500` đồng thì bỏ (VD: `34.500` → `35.000`; `32.250` → `32.000`).
- **Định dạng lỗi trả về:** `{ "error": "..." }` kèm mã HTTP tương ứng:
  - `400`: Dữ liệu sai.
  - `404`: Không tìm thấy.
  - `409`: Vi phạm trạng thái hoặc quy tắc.
- **Quy ước đặt tên:** Mọi tên tệp, lớp, biến, hàm, bảng, cột mới phải đặt bằng tiếng Anh có nghĩa.


- **Yêu cầu nghiệp vụ** 
  - Thiết kế đường dẫn API, bảng lịch sử và giao diện. 
  - Làm cả Backend, MySQL và React cho từng mục. Không làm hỏng các chức năng đã có sẵn.