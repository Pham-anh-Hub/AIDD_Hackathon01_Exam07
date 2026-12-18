package com.clinicq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceRescheduleTest {

  @Mock
  private AppointmentRepository appointmentRepository;

  @Mock
  private DoctorRepository doctorRepository;

  @Mock
  private RescheduleHistoryRepository rescheduleHistoryRepository;

  private AppointmentService appointmentService;

  @BeforeEach
  void setUp() {
    appointmentService = new AppointmentService(
        appointmentRepository, doctorRepository, rescheduleHistoryRepository, "2026-12-23");
  }

  @Test
  void rescheduleFeeCalculationAndRounding() {
    // >= 3 days notice: 0%
    Appointment a3Days = bookedAppointment(5L, LocalDate.of(2026, 12, 26), LocalTime.of(10, 0), 230000, 0, 0);
    when(appointmentRepository.findById(5L)).thenReturn(Optional.of(a3Days));
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(any(), any(), any(), any()))
        .thenReturn(List.of());
    when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.save(any(RescheduleHistory.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(5L)).thenReturn(List.of(new RescheduleHistory()));

    RescheduleRequest req0 = request("2026-12-28", "10:00");
    RescheduleResponse res0 = appointmentService.rescheduleAppointment(5L, req0);
    assertEquals(0, res0.getFee());
    assertEquals(1, res0.getAppointment().getRescheduleCount());
    assertEquals(0, res0.getAppointment().getRescheduleFee());
    assertEquals(LocalDate.of(2026, 12, 28), res0.getAppointment().getAppointmentDate());

    // 1 day notice: 15% of 230000 = 34500 -> 35000
    Appointment a1Day = bookedAppointment(4L, LocalDate.of(2026, 12, 24), LocalTime.of(9, 0), 230000, 0, 0);
    when(appointmentRepository.findById(4L)).thenReturn(Optional.of(a1Day));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(4L)).thenReturn(List.of(new RescheduleHistory()));

    RescheduleResponse res15 = appointmentService.rescheduleAppointment(4L, request("2026-12-29", "14:00"));
    assertEquals(35000, res15.getFee());
    assertEquals(35000, res15.getAppointment().getRescheduleFee());

    // 0 days notice (TODAY): 30% of 185000 = 55500 -> 56000
    Appointment aToday = bookedAppointment(2L, LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), 185000, 1, 28000);
    when(appointmentRepository.findById(2L)).thenReturn(Optional.of(aToday));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(2L)).thenReturn(List.of(new RescheduleHistory()));

    RescheduleResponse res30 = appointmentService.rescheduleAppointment(2L, request("2027-01-06", "16:30"));
    assertEquals(56000, res30.getFee());
    assertEquals(2, res30.getAppointment().getRescheduleCount());
    assertEquals(84000, res30.getAppointment().getRescheduleFee());
    verify(rescheduleHistoryRepository, times(3)).save(any(RescheduleHistory.class));
  }

  @Test
  void rescheduleInvalidNewDateOrTimeOrSameSlotThrows400() {
    // newDate == TODAY
    ApiException exToday = assertThrows(ApiException.class,
        () -> appointmentService.rescheduleAppointment(1L, request("2026-12-23", "09:00")));
    assertEquals(HttpStatus.BAD_REQUEST, exToday.getStatus());

    // newDate > TODAY + 14
    ApiException exTooFar = assertThrows(ApiException.class,
        () -> appointmentService.rescheduleAppointment(1L, request("2027-01-07", "09:00")));
    assertEquals(HttpStatus.BAD_REQUEST, exTooFar.getStatus());

    // invalid slot time
    ApiException exBadSlot = assertThrows(ApiException.class,
        () -> appointmentService.rescheduleAppointment(1L, request("2026-12-25", "12:00")));
    assertEquals(HttpStatus.BAD_REQUEST, exBadSlot.getStatus());

    // same date & time as current
    Appointment current = bookedAppointment(4L, LocalDate.of(2026, 12, 24), LocalTime.of(9, 0), 230000, 0, 0);
    when(appointmentRepository.findById(4L)).thenReturn(Optional.of(current));
    ApiException exSame = assertThrows(ApiException.class,
        () -> appointmentService.rescheduleAppointment(4L, request("2026-12-24", "09:00")));
    assertEquals(HttpStatus.BAD_REQUEST, exSame.getStatus());
  }

  @Test
  void rescheduleNotFoundThrows404() {
    when(appointmentRepository.findById(999L)).thenReturn(Optional.empty());
    ApiException ex = assertThrows(ApiException.class,
        () -> appointmentService.rescheduleAppointment(999L, request("2026-12-25", "09:00")));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void rescheduleStatusPastMaxCountOrConflictThrows409() {
    Appointment checkedIn = bookedAppointment(3L, LocalDate.of(2026, 12, 25), LocalTime.of(8, 30), 200000, 0, 0);
    checkedIn.setStatus(AppointmentStatus.CHECKED_IN);
    when(appointmentRepository.findById(3L)).thenReturn(Optional.of(checkedIn));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class,
            () -> appointmentService.rescheduleAppointment(3L, request("2026-12-26", "09:00"))).getStatus());

    Appointment past = bookedAppointment(10L, LocalDate.of(2026, 12, 20), LocalTime.of(9, 0), 150000, 0, 0);
    when(appointmentRepository.findById(10L)).thenReturn(Optional.of(past));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class,
            () -> appointmentService.rescheduleAppointment(10L, request("2026-12-26", "09:00"))).getStatus());

    Appointment maxCount = bookedAppointment(8L, LocalDate.of(2026, 12, 28), LocalTime.of(15, 0), 320000, 2, 48000);
    when(appointmentRepository.findById(8L)).thenReturn(Optional.of(maxCount));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class,
            () -> appointmentService.rescheduleAppointment(8L, request("2026-12-29", "09:00"))).getStatus());

    Appointment conflictTarget = bookedAppointment(5L, LocalDate.of(2026, 12, 26), LocalTime.of(10, 0), 230000, 0, 0);
    when(appointmentRepository.findById(5L)).thenReturn(Optional.of(conflictTarget));
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(any(), any(), any(), any()))
        .thenReturn(List.of(bookedAppointment(4L, LocalDate.of(2026, 12, 24), LocalTime.of(9, 0), 230000, 0, 0)));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class,
            () -> appointmentService.rescheduleAppointment(5L, request("2026-12-24", "09:00"))).getStatus());
  }

  private static RescheduleRequest request(String newDate, String newStartTime) {
    RescheduleRequest req = new RescheduleRequest();
    req.setNewDate(newDate);
    req.setNewStartTime(newStartTime);
    return req;
  }

  private static Appointment bookedAppointment(
      Long id, LocalDate date, LocalTime time, int fee, int rescheduleCount, int rescheduleFee) {
    Doctor doctor = new Doctor();
    doctor.setId(4L);
    doctor.setName("Pham Thu Trang");
    doctor.setSpecialty(Specialty.PEDIATRICS);
    doctor.setConsultationFee(fee);

    Appointment appointment = new Appointment();
    appointment.setId(id);
    appointment.setDoctor(doctor);
    appointment.setPatientName("Patient " + id);
    appointment.setAppointmentDate(date);
    appointment.setStartTime(time);
    appointment.setConsultationFee(fee);
    appointment.setStatus(AppointmentStatus.BOOKED);
    appointment.setRescheduleCount(rescheduleCount);
    appointment.setRescheduleFee(rescheduleFee);
    return appointment;
  }
}
