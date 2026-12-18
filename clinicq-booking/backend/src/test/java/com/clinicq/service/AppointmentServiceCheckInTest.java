package com.clinicq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clinicq.dto.CheckInRequest;
import com.clinicq.exception.ApiException;
import com.clinicq.model.Appointment;
import com.clinicq.model.AppointmentStatus;
import com.clinicq.model.Doctor;
import com.clinicq.model.Specialty;
import com.clinicq.repository.AppointmentRepository;
import com.clinicq.repository.DoctorRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceCheckInTest {

  @Mock
  private AppointmentRepository appointmentRepository;

  @Mock
  private DoctorRepository doctorRepository;

  private AppointmentService appointmentService;

  @BeforeEach
  void setUp() {
    appointmentService = new AppointmentService(appointmentRepository, doctorRepository, "2026-12-23");
  }

  @Test
  void checkInSuccessEarlyAndExactly15MinLate() {
    Appointment early = bookedToday(1L, LocalTime.of(8, 0));
    when(appointmentRepository.findById(1L)).thenReturn(Optional.of(early));
    when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

    CheckInRequest req1 = new CheckInRequest();
    req1.setArrivalTime("07:55");
    Appointment res1 = appointmentService.checkInAppointment(1L, req1);

    assertEquals(AppointmentStatus.CHECKED_IN, res1.getStatus());
    assertEquals(LocalTime.of(7, 55), res1.getArrivalTime());

    Appointment late15 = bookedToday(2L, LocalTime.of(9, 0));
    when(appointmentRepository.findById(2L)).thenReturn(Optional.of(late15));

    CheckInRequest req2 = new CheckInRequest();
    req2.setArrivalTime("09:15");
    Appointment res2 = appointmentService.checkInAppointment(2L, req2);

    assertEquals(AppointmentStatus.CHECKED_IN, res2.getStatus());
    assertEquals(LocalTime.of(9, 15), res2.getArrivalTime());
  }

  @Test
  void checkInMissingOrInvalidTimeThrows400() {
    ApiException nullReq = assertThrows(ApiException.class,
        () -> appointmentService.checkInAppointment(1L, null));
    assertEquals(HttpStatus.BAD_REQUEST, nullReq.getStatus());

    CheckInRequest badFormat = new CheckInRequest();
    badFormat.setArrivalTime("8:00");
    ApiException ex1 = assertThrows(ApiException.class,
        () -> appointmentService.checkInAppointment(1L, badFormat));
    assertEquals(HttpStatus.BAD_REQUEST, ex1.getStatus());

    CheckInRequest invalidHour = new CheckInRequest();
    invalidHour.setArrivalTime("25:00");
    ApiException ex2 = assertThrows(ApiException.class,
        () -> appointmentService.checkInAppointment(1L, invalidHour));
    assertEquals(HttpStatus.BAD_REQUEST, ex2.getStatus());
  }

  @Test
  void checkInNotFoundThrows404() {
    when(appointmentRepository.findById(999L)).thenReturn(Optional.empty());
    CheckInRequest req = new CheckInRequest();
    req.setArrivalTime("08:00");

    ApiException ex = assertThrows(ApiException.class,
        () -> appointmentService.checkInAppointment(999L, req));

    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void checkInWrongStatusThrows409() {
    Appointment checkedIn = bookedToday(3L, LocalTime.of(8, 30));
    checkedIn.setStatus(AppointmentStatus.CHECKED_IN);
    when(appointmentRepository.findById(3L)).thenReturn(Optional.of(checkedIn));

    CheckInRequest req = new CheckInRequest();
    req.setArrivalTime("08:30");

    ApiException ex = assertThrows(ApiException.class,
        () -> appointmentService.checkInAppointment(3L, req));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void checkInWrongDateThrows409() {
    Appointment otherDay = bookedToday(4L, LocalTime.of(9, 0));
    otherDay.setAppointmentDate(LocalDate.of(2026, 12, 24));
    when(appointmentRepository.findById(4L)).thenReturn(Optional.of(otherDay));

    CheckInRequest req = new CheckInRequest();
    req.setArrivalTime("09:00");

    ApiException ex = assertThrows(ApiException.class,
        () -> appointmentService.checkInAppointment(4L, req));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void checkInMoreThan15MinLateThrows409AndKeepsBooked() {
    Appointment late16 = bookedToday(2L, LocalTime.of(9, 0));
    when(appointmentRepository.findById(2L)).thenReturn(Optional.of(late16));

    CheckInRequest req = new CheckInRequest();
    req.setArrivalTime("09:16");

    ApiException ex = assertThrows(ApiException.class,
        () -> appointmentService.checkInAppointment(2L, req));

    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    assertEquals(AppointmentStatus.BOOKED, late16.getStatus());
    verify(appointmentRepository, never()).save(any());

    // Spec section 3 test case: #12 at 10:30, arrives 10:50 -> 409, keeps BOOKED
    Appointment appt12 = bookedToday(12L, LocalTime.of(10, 30));
    when(appointmentRepository.findById(12L)).thenReturn(Optional.of(appt12));

    CheckInRequest req12 = new CheckInRequest();
    req12.setArrivalTime("10:50");
    ApiException ex12 = assertThrows(ApiException.class,
        () -> appointmentService.checkInAppointment(12L, req12));

    assertEquals(HttpStatus.CONFLICT, ex12.getStatus());
    assertEquals(AppointmentStatus.BOOKED, appt12.getStatus());
  }

  private static Appointment bookedToday(Long id, LocalTime startTime) {
    Doctor doctor = new Doctor();
    doctor.setId(1L);
    doctor.setName("Nguyen Thi Lan");
    doctor.setSpecialty(Specialty.GENERAL);
    doctor.setConsultationFee(150000);

    Appointment appointment = new Appointment();
    appointment.setId(id);
    appointment.setDoctor(doctor);
    appointment.setPatientName("Nguyen Van An");
    appointment.setAppointmentDate(LocalDate.of(2026, 12, 23));
    appointment.setStartTime(startTime);
    appointment.setConsultationFee(150000);
    appointment.setStatus(AppointmentStatus.BOOKED);
    return appointment;
  }
}
