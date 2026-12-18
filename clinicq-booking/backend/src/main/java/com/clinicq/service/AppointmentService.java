package com.clinicq.service;

import com.clinicq.dto.CheckInRequest;
import com.clinicq.dto.CompleteAppointmentRequest;
import com.clinicq.dto.CreateAppointmentRequest;
import com.clinicq.dto.DoctorReportItem;
import com.clinicq.dto.DoctorReportResponse;
import com.clinicq.dto.RescheduleRequest;
import com.clinicq.dto.RescheduleResponse;
import com.clinicq.exception.ApiException;
import com.clinicq.model.Appointment;
import com.clinicq.model.AppointmentStatus;
import com.clinicq.model.Doctor;
import com.clinicq.model.RescheduleHistory;
import com.clinicq.model.Specialty;
import com.clinicq.repository.AppointmentRepository;
import com.clinicq.repository.DoctorRepository;
import com.clinicq.repository.RescheduleHistoryRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService {
  public static final LocalTime MORNING_FIRST_SLOT = LocalTime.of(8, 0);
  public static final LocalTime MORNING_LAST_SLOT = LocalTime.of(11, 30);
  public static final LocalTime AFTERNOON_FIRST_SLOT = LocalTime.of(13, 30);
  public static final LocalTime AFTERNOON_LAST_SLOT = LocalTime.of(16, 30);
  /** Every status except CANCELLED keeps the doctor's slot. */
  private static final List<AppointmentStatus> SLOT_HOLDING_STATUSES =
      List.of(AppointmentStatus.BOOKED, AppointmentStatus.CHECKED_IN, AppointmentStatus.COMPLETED);

  private final AppointmentRepository appointmentRepository;
  private final DoctorRepository doctorRepository;
  private final RescheduleHistoryRepository rescheduleHistoryRepository;
  private final String configuredToday;

  public AppointmentService(
      AppointmentRepository appointmentRepository,
      DoctorRepository doctorRepository,
      String configuredToday) {
    this(appointmentRepository, doctorRepository, null, configuredToday);
  }

  @Autowired
  public AppointmentService(
      AppointmentRepository appointmentRepository,
      DoctorRepository doctorRepository,
      RescheduleHistoryRepository rescheduleHistoryRepository,
      @Value("${clinicq.today:2026-12-23}") String configuredToday) {
    this.appointmentRepository = appointmentRepository;
    this.doctorRepository = doctorRepository;
    this.rescheduleHistoryRepository = rescheduleHistoryRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** Any real clock time written as HH:mm (00:00 - 23:59). */
  public LocalTime parseClockTime(String rawTime, String fieldName) {
    if (rawTime == null || !rawTime.matches("^\\d{2}:\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid HH:mm time");
    }
    try {
      return LocalTime.parse(rawTime);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid time");
    }
  }

  /** A slot starts at :00 or :30, from 08:00 to 11:30 or from 13:30 to 16:30, and lasts 30 minutes. */
  public LocalTime parseSlotTime(String rawTime, String fieldName) {
    LocalTime time = parseClockTime(rawTime, fieldName);
    boolean onGrid = time.getMinute() == 0 || time.getMinute() == 30;
    boolean morning = !time.isBefore(MORNING_FIRST_SLOT) && !time.isAfter(MORNING_LAST_SLOT);
    boolean afternoon = !time.isBefore(AFTERNOON_FIRST_SLOT) && !time.isAfter(AFTERNOON_LAST_SLOT);
    if (!onGrid || !(morning || afternoon)) {
      throw new ApiException(HttpStatus.BAD_REQUEST,
          fieldName + " must be a slot at :00 or :30, 08:00-11:30 or 13:30-16:30");
    }
    return time;
  }

  public List<Doctor> listDoctors() {
    return doctorRepository.findAllByOrderByIdAsc();
  }

  public List<Appointment> listAppointments(String statusFilter, String patientFilter, String specialtyFilter) {
    AppointmentStatus status = null;
    if (statusFilter != null && !statusFilter.trim().isEmpty()) {
      try {
        status = AppointmentStatus.valueOf(statusFilter.trim());
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }

    Specialty specialty = null;
    if (specialtyFilter != null && !specialtyFilter.trim().isEmpty()) {
      try {
        specialty = Specialty.valueOf(specialtyFilter.trim());
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid specialty filter");
      }
    }

    String normalizedPatient = patientFilter == null ? "" : patientFilter.trim().toLowerCase(Locale.ROOT);

    List<Appointment> appointments = appointmentRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final AppointmentStatus targetStatus = status;
      appointments = appointments.stream().filter(a -> a.getStatus() == targetStatus).toList();
    }
    if (specialty != null) {
      final Specialty targetSpecialty = specialty;
      appointments = appointments.stream()
          .filter(a -> a.getDoctor() != null && a.getDoctor().getSpecialty() == targetSpecialty)
          .toList();
    }
    if (!normalizedPatient.isEmpty()) {
      appointments = appointments.stream()
          .filter(a -> a.getPatientName().toLowerCase(Locale.ROOT).contains(normalizedPatient))
          .toList();
    }
    return appointments;
  }

  private boolean hasConflict(Long doctorId, LocalDate date, LocalTime startTime) {
    return !appointmentRepository
        .findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(doctorId, date, startTime, SLOT_HOLDING_STATUSES)
        .isEmpty();
  }

  public Appointment createAppointment(CreateAppointmentRequest request) {
    if (request == null || request.getPatientName() == null || request.getPatientName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "patientName is required");
    }
    if (request.getDoctorId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "doctorId is required");
    }
    Doctor doctor = doctorRepository.findById(request.getDoctorId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Doctor not found"));
    LocalDate appointmentDate = parseStrictDate(request.getAppointmentDate(), "appointmentDate");
    LocalTime startTime = parseSlotTime(request.getStartTime(), "startTime");
    if (appointmentDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "appointmentDate cannot be in the past");
    }
    if (hasConflict(doctor.getId(), appointmentDate, startTime)) {
      throw new ApiException(HttpStatus.CONFLICT, "Doctor already has an appointment in this slot");
    }

    Appointment appointment = new Appointment();
    appointment.setDoctor(doctor);
    appointment.setPatientName(request.getPatientName().trim());
    appointment.setAppointmentDate(appointmentDate);
    appointment.setStartTime(startTime);
    appointment.setConsultationFee(doctor.getConsultationFee());
    appointment.setStatus(AppointmentStatus.BOOKED);
    return appointmentRepository.save(appointment);
  }

  public Appointment checkInAppointment(Long id, CheckInRequest request) {
    LocalTime arrivalTime = parseClockTime(request != null ? request.getArrivalTime() : null, "arrivalTime");
    Appointment appointment = appointmentRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment not found"));
    if (appointment.getStatus() != AppointmentStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED appointments can be checked in");
    }
    if (!appointment.getAppointmentDate().equals(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Can only check in on the appointment date (TODAY)");
    }
    if (arrivalTime.isAfter(appointment.getStartTime().plusMinutes(15))) {
      throw new ApiException(HttpStatus.CONFLICT, "Patient is more than 15 minutes late");
    }
    appointment.setStatus(AppointmentStatus.CHECKED_IN);
    appointment.setArrivalTime(arrivalTime);
    return appointmentRepository.save(appointment);
  }

  @Transactional
  public RescheduleResponse rescheduleAppointment(Long id, RescheduleRequest request) {
    if (request == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate and newStartTime are required");
    }
    LocalDate today = getToday();
    LocalDate newDate = parseStrictDate(request.getNewDate(), "newDate");
    if (!newDate.isAfter(today) || newDate.isAfter(today.plusDays(14))) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must be between tomorrow and 14 days after TODAY");
    }
    LocalTime newStartTime = parseSlotTime(request.getNewStartTime(), "newStartTime");

    Appointment appointment = appointmentRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment not found"));
    if (appointment.getStatus() != AppointmentStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED appointments can be rescheduled");
    }
    if (appointment.getAppointmentDate().isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Past appointments cannot be rescheduled");
    }
    if (appointment.getRescheduleCount() >= 2) {
      throw new ApiException(HttpStatus.CONFLICT, "Appointment has reached the maximum of 2 reschedules");
    }
    if (newDate.equals(appointment.getAppointmentDate()) && newStartTime.equals(appointment.getStartTime())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate and newStartTime must differ from current slot");
    }
    if (hasConflict(appointment.getDoctor().getId(), newDate, newStartTime)) {
      throw new ApiException(HttpStatus.CONFLICT, "Doctor already has an appointment in this slot");
    }

    int fee = calculateRescheduleFee(appointment.getConsultationFee(), today, appointment.getAppointmentDate());

    RescheduleHistory historyEntry = new RescheduleHistory();
    historyEntry.setAppointment(appointment);
    historyEntry.setOldDate(appointment.getAppointmentDate());
    historyEntry.setOldTime(appointment.getStartTime());
    historyEntry.setNewDate(newDate);
    historyEntry.setNewTime(newStartTime);
    historyEntry.setFee(fee);
    historyEntry.setRescheduledDate(today);
    rescheduleHistoryRepository.save(historyEntry);

    appointment.setAppointmentDate(newDate);
    appointment.setStartTime(newStartTime);
    appointment.setRescheduleCount(appointment.getRescheduleCount() + 1);
    appointment.setRescheduleFee(appointment.getRescheduleFee() + fee);
    Appointment saved = appointmentRepository.save(appointment);

    List<RescheduleHistory> history = rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(saved.getId());
    return new RescheduleResponse(saved, fee, history);
  }

  public List<RescheduleHistory> getRescheduleHistory(Long id) {
    if (!appointmentRepository.existsById(id)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Appointment not found");
    }
    return rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(id);
  }

  private int calculateRescheduleFee(int consultationFee, LocalDate today, LocalDate oldDate) {
    long daysNotice = ChronoUnit.DAYS.between(today, oldDate);
    int rate;
    if (daysNotice >= 3) {
      rate = 0;
    } else if (daysNotice >= 1) {
      rate = 15;
    } else {
      rate = 30;
    }
    return roundToThousand(consultationFee * rate / 100.0);
  }

  public Appointment completeAppointment(Long id, CompleteAppointmentRequest request) {
    int serviceFee = parseNonNegativeInt(request != null ? request.getServiceFee() : null, "serviceFee");
    String rawCode = request != null ? request.getDiscountCode() : null;
    String discountCode = null;
    if (rawCode != null && !rawCode.isEmpty()) {
      if (!"HEALTH10".equals(rawCode)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid discountCode");
      }
      discountCode = rawCode;
    }

    Appointment appointment = appointmentRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment not found"));
    if (appointment.getStatus() != AppointmentStatus.CHECKED_IN) {
      throw new ApiException(HttpStatus.CONFLICT, "Only CHECKED_IN appointments can be completed");
    }

    int discountAmount = 0;
    if ("HEALTH10".equals(discountCode)) {
      int roundedDiscount = roundToThousand((appointment.getConsultationFee() + serviceFee) * 0.10);
      discountAmount = Math.min(50000, roundedDiscount);
    }
    int totalAmount = appointment.getConsultationFee() + appointment.getRescheduleFee() + serviceFee - discountAmount;

    appointment.setServiceFee(serviceFee);
    appointment.setDiscountCode(discountCode);
    appointment.setDiscountAmount(discountAmount);
    appointment.setTotalAmount(totalAmount);
    appointment.setStatus(AppointmentStatus.COMPLETED);
    appointment.setCompletedDate(getToday());
    return appointmentRepository.save(appointment);
  }

  private int parseNonNegativeInt(Object rawValue, String fieldName) {
    if (rawValue == null) {
      return 0;
    }
    if (rawValue instanceof Integer intVal) {
      if (intVal < 0) {
        throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be >= 0");
      }
      return intVal;
    }
    if (rawValue instanceof Long longVal) {
      if (longVal < 0 || longVal > Integer.MAX_VALUE) {
        throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid non-negative integer");
      }
      return longVal.intValue();
    }
    throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a non-negative integer");
  }

  private int roundToThousand(double amount) {
    return (int) (Math.round(amount / 1000.0) * 1000);
  }

  public DoctorReportResponse getDoctorReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must not be after to");
    }

    List<Doctor> doctors = doctorRepository.findAllByOrderByIdAsc();
    List<Appointment> inRange = appointmentRepository.findAllByOrderByIdAsc().stream()
        .filter(a -> !a.getAppointmentDate().isBefore(from) && !a.getAppointmentDate().isAfter(to))
        .toList();

    List<DoctorReportItem> items = doctors.stream().map(doctor -> {
      long completedCount = 0;
      long cancelledCount = 0;
      long revenue = 0;
      for (Appointment appt : inRange) {
        if (appt.getDoctor() != null && doctor.getId().equals(appt.getDoctor().getId())) {
          if (appt.getStatus() == AppointmentStatus.COMPLETED) {
            completedCount++;
            revenue += appt.getTotalAmount();
          } else if (appt.getStatus() == AppointmentStatus.CANCELLED) {
            cancelledCount++;
          }
        }
      }
      return new DoctorReportItem(
          doctor.getId(), doctor.getName(), doctor.getSpecialty(),
          completedCount, cancelledCount, revenue);
    }).toList();

    return new DoctorReportResponse(from, to, items);
  }
}
