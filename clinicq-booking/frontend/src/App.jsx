import { useEffect, useState } from "react";
import {
  checkInAppointment,
  completeAppointment,
  createAppointment,
  fetchAppointments,
  fetchDoctorReport,
  fetchDoctors,
  fetchHealth,
  fetchRescheduleHistory,
  rescheduleAppointment,
} from "./api/appointmentsApi";

const SLOT_TIMES = [
  "08:00", "08:30", "09:00", "09:30", "10:00", "10:30", "11:00", "11:30",
  "13:30", "14:00", "14:30", "15:00", "15:30", "16:00", "16:30",
];

const INITIAL_FORM = {
  doctorId: "1",
  patientName: "",
  appointmentDate: "2026-12-28",
  startTime: "08:00",
};

const STATUS_LABELS = {
  BOOKED: "Đã đặt",
  CHECKED_IN: "Đã đến",
  COMPLETED: "Khám xong",
  CANCELLED: "Đã huỷ",
};

const SPECIALTIES = ["GENERAL", "PEDIATRICS", "DERMATOLOGY"];

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [doctors, setDoctors] = useState([]);
  const [appointments, setAppointments] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", patient: "", specialty: "" });
  const [checkInTarget, setCheckInTarget] = useState(null);
  const [checkInOpen, setCheckInOpen] = useState(false);
  const [checkInTime, setCheckInTime] = useState("");
  const [checkInError, setCheckInError] = useState("");
  const [rescheduleTarget, setRescheduleTarget] = useState(null);
  const [rescheduleOpen, setRescheduleOpen] = useState(false);
  const [rescheduleForm, setRescheduleForm] = useState({ newDate: "", newStartTime: "08:00" });
  const [rescheduleError, setRescheduleError] = useState("");
  const [historyPanel, setHistoryPanel] = useState(null);
  const [historyOpen, setHistoryOpen] = useState(false);
  const [completeTarget, setCompleteTarget] = useState(null);
  const [completeOpen, setCompleteOpen] = useState(false);
  const [completeForm, setCompleteForm] = useState({ serviceFee: "", discountCode: "" });
  const [completeError, setCompleteError] = useState("");
  const [reportRange, setReportRange] = useState({ from: "2026-12-01", to: "2026-12-31" });
  const [doctorReport, setDoctorReport] = useState(null);
  const [banner, setBanner] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, listData] = await Promise.all([fetchHealth(), fetchAppointments(nextFilters)]);
      setToday(healthData.today);
      setAppointments(listData.appointments);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchDoctors()
      .then((data) => setDoctors(data.doctors))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createAppointment({ ...form, doctorId: Number(form.doctorId) });
      setBanner({ type: "ok", text: `Đã đặt lịch #${data.appointment.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openReschedule(appointment) {
    setRescheduleTarget(appointment);
    setRescheduleForm({
      newDate: appointment.appointmentDate || "",
      newStartTime: appointment.startTime || "08:00",
    });
    setRescheduleOpen(true);
  }

  async function handleReschedule(event) {
    event.preventDefault();
    if (!rescheduleTarget) return;
    try {
      const data = await rescheduleAppointment(rescheduleTarget.id, rescheduleForm);
      setBanner({
        type: "ok",
        text: `Đã đổi lịch #${data.appointment.id} sang ${data.appointment.appointmentDate} ${data.appointment.startTime} (Phí: ${money(data.fee)})`,
      });
      setRescheduleOpen(false);
      setHistoryPanel({ appointment: data.appointment, history: data.history });
      setHistoryOpen(true);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewHistory(appointment) {
    try {
      const data = await fetchRescheduleHistory(appointment.id);
      setHistoryPanel({ appointment, history: data.history });
      setHistoryOpen(true);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openComplete(appointment) {
    setCompleteTarget(appointment);
    setCompleteForm({ serviceFee: "", discountCode: "" });
    setCompleteError("");
    setCompleteOpen(true);
  }

  async function handleComplete(event) {
    event.preventDefault();
    if (!completeTarget) return;
    try {
      setCompleteError("");
      const rawFee = completeForm.serviceFee;
      const serviceFee = rawFee === "" ? 0 : Number(rawFee);
      const data = await completeAppointment(completeTarget.id, {
        serviceFee,
        discountCode: completeForm.discountCode,
      });
      setBanner({
        type: "ok",
        text: `Đã hoàn tất lịch #${data.appointment.id} — Tổng thu: ${money(data.appointment.totalAmount)}`,
      });
      setCompleteOpen(false);
      await refreshList();
    } catch (err) {
      setCompleteError(err.message);
    }
  }

  async function handleLoadReport(event) {
    event.preventDefault();
    try {
      const data = await fetchDoctorReport(reportRange.from, reportRange.to);
      setDoctorReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  function openCheckIn(appointment) {
    setCheckInTarget(appointment);
    setCheckInTime(appointment.startTime || "");
    setCheckInError("");
    setCheckInOpen(true);
  }

  async function handleCheckIn(event) {
    event.preventDefault();
    if (!checkInTarget) return;
    try {
      setCheckInError("");
      const data = await checkInAppointment(checkInTarget.id, checkInTime.trim());
      setBanner({
        type: "ok",
        text: `Đã check-in lịch #${data.appointment.id} lúc ${data.appointment.arrivalTime}`,
      });
      setCheckInOpen(false);
      await refreshList();
    } catch (err) {
      setCheckInError(err.message);
    }
  }

  function openReschedule(appointment) {
    setRescheduleTarget(appointment);
    setRescheduleForm({
      newDate: appointment.appointmentDate || "",
      newStartTime: appointment.startTime || "08:00",
    });
    setRescheduleError("");
    setRescheduleOpen(true);
  }

  async function handleReschedule(event) {
    event.preventDefault();
    if (!rescheduleTarget) return;
    try {
      setRescheduleError("");
      const data = await rescheduleAppointment(rescheduleTarget.id, rescheduleForm);
      setBanner({
        type: "ok",
        text: `Đã đổi lịch #${data.appointment.id} sang ${data.appointment.appointmentDate} ${data.appointment.startTime} (Phí: ${money(data.fee)})`,
      });
      setRescheduleOpen(false);
      setHistoryPanel({ appointment: data.appointment, history: data.history });
      setHistoryOpen(true);
      await refreshList();
    } catch (err) {
      setRescheduleError(err.message);
    }
  }

  async function handleViewHistory(appointment) {
    try {
      const data = await fetchRescheduleHistory(appointment.id);
      setHistoryPanel({ appointment, history: data.history });
      setHistoryOpen(true);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openComplete(appointment) {
    setCompleteTarget(appointment);
    setCompleteForm({ serviceFee: "", discountCode: "" });
    setCompleteError("");
    setCompleteOpen(true);
  }

  async function handleComplete(event) {
    event.preventDefault();
    if (!completeTarget) return;
    try {
      setCompleteError("");
      const rawFee = completeForm.serviceFee;
      const serviceFee = rawFee === "" ? 0 : Number(rawFee);
      const data = await completeAppointment(completeTarget.id, {
        serviceFee,
        discountCode: completeForm.discountCode,
      });
      setBanner({
        type: "ok",
        text: `Đã hoàn tất lịch #${data.appointment.id} — Tổng thu: ${money(data.appointment.totalAmount)}`,
      });
      setCompleteOpen(false);
      await refreshList();
    } catch (err) {
      setCompleteError(err.message);
    }
  }

  async function handleLoadReport(event) {
    event.preventDefault();
    try {
      const data = await fetchDoctorReport(reportRange.from, reportRange.to);
      setDoctorReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>ClinicQ</h1>
      <div className="meta">Quản lý lịch khám phòng khám · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Đặt lịch khám</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.doctorId} onChange={(e) => setForm({ ...form, doctorId: e.target.value })}>
            {doctors.map((doctor) => (
              <option key={doctor.id} value={doctor.id}>
                {doctor.name} - {doctor.specialty} ({money(doctor.consultationFee)})
              </option>
            ))}
          </select>
          <input
            placeholder="Tên bệnh nhân"
            value={form.patientName}
            onChange={(e) => setForm({ ...form, patientName: e.target.value })}
          />
          <span />
          <label>
            Ngày hẹn{" "}
            <input type="date" value={form.appointmentDate} onChange={(e) => setForm({ ...form, appointmentDate: e.target.value })} />
          </label>
          <label>
            Giờ{" "}
            <select value={form.startTime} onChange={(e) => setForm({ ...form, startTime: e.target.value })}>
              {SLOT_TIMES.map((time) => (
                <option key={time} value={time}>{time}</option>
              ))}
            </select>
          </label>
          <button type="submit">Đặt lịch</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select value={filters.specialty} onChange={(e) => changeFilter("specialty", e.target.value)}>
            <option value="">Tất cả chuyên khoa</option>
            {SPECIALTIES.map((specialty) => (
              <option key={specialty} value={specialty}>{specialty}</option>
            ))}
          </select>
          <input
            placeholder="Tìm tên bệnh nhân"
            value={filters.patient}
            onChange={(e) => changeFilter("patient", e.target.value)}
          />
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Bác sĩ</th><th>Chuyên khoa</th><th>Bệnh nhân</th><th>Ngày hẹn</th><th>Giờ</th><th>Giờ đến</th><th>Phí khám</th><th>Đổi lịch</th><th>Tổng thu</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {appointments.map((appointment) => (
              <tr key={appointment.id}>
                <td>{appointment.id}</td>
                <td>{appointment.doctor?.name}</td>
                <td>{appointment.doctor?.specialty}</td>
                <td>{appointment.patientName}</td>
                <td>{appointment.appointmentDate}</td>
                <td>{appointment.startTime}</td>
                <td>{appointment.arrivalTime || "-"}</td>
                <td>{money(appointment.consultationFee)}</td>
                <td>{appointment.rescheduleCount}/2 ({money(appointment.rescheduleFee)})</td>
                <td>{appointment.status === "COMPLETED" ? money(appointment.totalAmount) : "-"}</td>
                <td>{STATUS_LABELS[appointment.status] || appointment.status}</td>
                <td>
                  <div style={{ display: "flex", gap: "6px", alignItems: "center", flexWrap: "nowrap", whiteSpace: "nowrap" }}>
                    {appointment.status === "BOOKED" && (
                      <>
                        <button type="button" className="btn-checkin" onClick={() => openCheckIn(appointment)}>
                          Check-in
                        </button>
                        <button type="button" className="btn-reschedule" onClick={() => openReschedule(appointment)}>
                          Đổi lịch
                        </button>
                      </>
                    )}
                    {appointment.status === "CHECKED_IN" && (
                      <button type="button" className="btn-complete" onClick={() => openComplete(appointment)}>
                        Hoàn tất
                      </button>
                    )}
                    <button type="button" className="btn-history" onClick={() => handleViewHistory(appointment)}>
                      Lịch sử
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div
        className={`modal-backdrop fast ${checkInOpen ? "open" : ""}`}
        onClick={() => setCheckInOpen(false)}
      >
        <div className="modal-dialog light" onClick={(e) => e.stopPropagation()}>
          {checkInTarget && (
            <form onSubmit={handleCheckIn}>
              <div className="modal-header">
                <h3>Check-in lịch #{checkInTarget.id} — {checkInTarget.patientName}</h3>
                <button type="button" className="secondary" onClick={() => setCheckInOpen(false)}>
                  Đóng
                </button>
              </div>
              {checkInError && <div className="banner err">{checkInError}</div>}
              <div className="modal-row-between">
                <span>Ngày hẹn: <strong>{checkInTarget.appointmentDate}</strong></span>
                <span>Giờ hẹn: <strong>{checkInTarget.startTime}</strong></span>
              </div>
              <div className="modal-row-between">
                <label>
                  Giờ đến (HH:mm){" "}
                  <input
                    type="text"
                    placeholder="07:55"
                    style={{ width: "120px" }}
                    value={checkInTime}
                    onChange={(e) => setCheckInTime(e.target.value)}
                  />
                </label>
              </div>
              <div className="modal-footer">
                <button type="button" className="secondary" onClick={() => setCheckInOpen(false)}>
                  Huỷ
                </button>
                <button type="submit" className="btn-checkin">Xác nhận check-in</button>
              </div>
            </form>
          )}
        </div>
      </div>

      <div
        className={`modal-backdrop fast ${rescheduleOpen ? "open" : ""}`}
        onClick={() => setRescheduleOpen(false)}
      >
        <div className="modal-dialog light" onClick={(e) => e.stopPropagation()}>
          {rescheduleTarget && (
            <form onSubmit={handleReschedule}>
              <div className="modal-header">
                <h3>Đổi lịch khám #{rescheduleTarget.id} — {rescheduleTarget.patientName}</h3>
                <button type="button" className="secondary" onClick={() => setRescheduleOpen(false)}>
                  Đóng
                </button>
              </div>
              {rescheduleError && <div className="banner err">{rescheduleError}</div>}
              <div className="modal-row-between">
                <span>Lịch hiện tại: <strong>{rescheduleTarget.appointmentDate}</strong></span>
                <span>Giờ hiện tại: <strong>{rescheduleTarget.startTime}</strong></span>
              </div>
              <div className="modal-row-between">
                <label>
                  Ngày mới{" "}
                  <input
                    type="date"
                    value={rescheduleForm.newDate}
                    onChange={(e) => setRescheduleForm({ ...rescheduleForm, newDate: e.target.value })}
                  />
                </label>
                <label>
                  Giờ mới{" "}
                  <select
                    value={rescheduleForm.newStartTime}
                    onChange={(e) => setRescheduleForm({ ...rescheduleForm, newStartTime: e.target.value })}
                  >
                    {SLOT_TIMES.map((time) => (
                      <option key={time} value={time}>{time}</option>
                    ))}
                  </select>
                </label>
              </div>
              <div className="modal-footer">
                <button type="button" className="secondary" onClick={() => setRescheduleOpen(false)}>
                  Huỷ
                </button>
                <button type="submit">Xác nhận đổi</button>
              </div>
            </form>
          )}
        </div>
      </div>

      <div
        className={`modal-backdrop ${historyOpen ? "open" : ""}`}
        onClick={() => setHistoryOpen(false)}
      >
        <div className="modal-dialog" onClick={(e) => e.stopPropagation()}>
          {historyPanel && (
            <>
              <div className="modal-header">
                <h3>
                  Lịch sử đổi lịch #{historyPanel.appointment.id} — {historyPanel.appointment.patientName}
                </h3>
                <button type="button" className="secondary" onClick={() => setHistoryOpen(false)}>
                  Đóng
                </button>
              </div>
              {historyPanel.history.length === 0 ? (
                <p>Chưa có bản ghi đổi lịch nào.</p>
              ) : historyPanel.history.length > 1 ? (
                <ul className="history-bullets">
                  {historyPanel.history.map((item, idx) => (
                    <li key={item.id ?? idx}>
                      <strong>Lần {idx + 1}:</strong> {item.oldDate} {item.oldTime} → {item.newDate} {item.newTime} · Phí: <strong>{money(item.fee)}</strong> · Ngày đổi: {item.rescheduledDate}
                    </li>
                  ))}
                </ul>
              ) : (
                <table>
                  <thead>
                    <tr>
                      <th>Lần</th><th>Ngày giờ cũ</th><th>Ngày giờ mới</th><th>Phí đổi</th><th>Ngày thực hiện</th>
                    </tr>
                  </thead>
                  <tbody>
                    {historyPanel.history.map((item, idx) => (
                      <tr key={item.id ?? idx}>
                        <td>{idx + 1}</td>
                        <td>{item.oldDate} {item.oldTime}</td>
                        <td>{item.newDate} {item.newTime}</td>
                        <td>{money(item.fee)}</td>
                        <td>{item.rescheduledDate}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </>
          )}
        </div>
      </div>

      <div
        className={`modal-backdrop fast ${completeOpen ? "open" : ""}`}
        onClick={() => setCompleteOpen(false)}
      >
        <div className="modal-dialog light" onClick={(e) => e.stopPropagation()}>
          {completeTarget && (
            <form onSubmit={handleComplete}>
              <div className="modal-header">
                <h3>Hoàn tất khám #{completeTarget.id} — {completeTarget.patientName}</h3>
                <button type="button" className="secondary" onClick={() => setCompleteOpen(false)}>
                  Đóng
                </button>
              </div>
              {completeError && <div className="banner err">{completeError}</div>}
              <div className="modal-row-between">
                <span>Phí khám: <strong>{money(completeTarget.consultationFee)}</strong></span>
                <span>Phí đổi lịch: <strong>{money(completeTarget.rescheduleFee)}</strong></span>
              </div>
              <div className="modal-row-between">
                <label>
                  Phí dịch vụ{" "}
                  <input
                    type="number"
                    min="0"
                    placeholder="0"
                    style={{ width: "120px" }}
                    value={completeForm.serviceFee}
                    onChange={(e) => setCompleteForm({ ...completeForm, serviceFee: e.target.value })}
                  />
                </label>
                <label>
                  Mã giảm giá{" "}
                  <input
                    type="text"
                    placeholder="HEALTH10"
                    style={{ width: "120px" }}
                    value={completeForm.discountCode}
                    onChange={(e) => setCompleteForm({ ...completeForm, discountCode: e.target.value })}
                  />
                </label>
              </div>
              <div className="modal-footer">
                <button type="button" className="secondary" onClick={() => setCompleteOpen(false)}>
                  Huỷ
                </button>
                <button type="submit">Xác nhận hoàn tất</button>
              </div>
            </form>
          )}
        </div>
      </div>

      <div className="card">
        <h3>Báo cáo theo bác sĩ</h3>
        <form className="filter-row" onSubmit={handleLoadReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {doctorReport && (
          <table>
            <thead>
              <tr>
                <th>ID</th><th>Bác sĩ</th><th>Chuyên khoa</th><th>Lượt khám xong</th><th>Lịch huỷ</th><th>Doanh thu</th>
              </tr>
            </thead>
            <tbody>
              {doctorReport.doctors.map((doc) => (
                <tr key={doc.doctorId}>
                  <td>{doc.doctorId}</td>
                  <td>{doc.doctorName}</td>
                  <td>{doc.specialty}</td>
                  <td>{doc.completedCount}</td>
                  <td>{doc.cancelledCount}</td>
                  <td>{money(doc.revenue)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
