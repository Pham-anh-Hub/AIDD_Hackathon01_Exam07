package com.clinicq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.clinicq.dto.DoctorReportItem;
import com.clinicq.dto.DoctorReportResponse;
import com.clinicq.exception.ApiException;
import com.clinicq.model.Appointment;
import com.clinicq.model.AppointmentStatus;
import com.clinicq.model.Doctor;
import com.clinicq.model.Specialty;
import com.clinicq.repository.AppointmentRepository;
import com.clinicq.repository.DoctorRepository;
import com.clinicq.repository.RescheduleHistoryRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceReportTest {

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
  void reportIncludesAllDoctorsInIdOrderAndExcludesBookedCheckedIn() {
    Doctor d1 = doctor(1L, "Nguyen Thi Lan", Specialty.GENERAL);
    Doctor d2 = doctor(2L, "Tran Van Hung", Specialty.GENERAL);
    Doctor d3 = doctor(3L, "Le Minh Tuan", Specialty.PEDIATRICS);
    when(doctorRepository.findAllByOrderByIdAsc()).thenReturn(List.of(d1, d2, d3));

    when(appointmentRepository.findAllByOrderByIdAsc()).thenReturn(List.of(
        // inside [2026-12-10, 2026-12-23]
        appt(1L, d1, LocalDate.of(2026, 12, 10), AppointmentStatus.COMPLETED, 150000),
        appt(2L, d1, LocalDate.of(2026, 12, 23), AppointmentStatus.CANCELLED, 0),
        appt(3L, d1, LocalDate.of(2026, 12, 23), AppointmentStatus.BOOKED, 0),
        appt(4L, d2, LocalDate.of(2026, 12, 15), AppointmentStatus.CHECKED_IN, 0),
        appt(5L, d2, LocalDate.of(2026, 12, 18), AppointmentStatus.COMPLETED, 274000),
        // outside range
        appt(6L, d3, LocalDate.of(2026, 12, 9), AppointmentStatus.COMPLETED, 200000),
        appt(7L, d3, LocalDate.of(2026, 12, 24), AppointmentStatus.CANCELLED, 0)
    ));

    DoctorReportResponse report = appointmentService.getDoctorReport("2026-12-10", "2026-12-23");
    assertEquals(LocalDate.of(2026, 12, 10), report.getFrom());
    assertEquals(LocalDate.of(2026, 12, 23), report.getTo());
    assertEquals(3, report.getDoctors().size());

    DoctorReportItem item1 = report.getDoctors().get(0);
    assertEquals(1L, item1.getDoctorId());
    assertEquals(1, item1.getCompletedCount());
    assertEquals(1, item1.getCancelledCount());
    assertEquals(150000, item1.getRevenue());

    DoctorReportItem item2 = report.getDoctors().get(1);
    assertEquals(2L, item2.getDoctorId());
    assertEquals(1, item2.getCompletedCount());
    assertEquals(0, item2.getCancelledCount());
    assertEquals(274000, item2.getRevenue());

    DoctorReportItem item3 = report.getDoctors().get(2);
    assertEquals(3L, item3.getDoctorId());
    assertEquals(0, item3.getCompletedCount());
    assertEquals(0, item3.getCancelledCount());
    assertEquals(0, item3.getRevenue());
  }

  @Test
  void reportInvalidOrMissingDatesThrow400() {
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.getDoctorReport(null, "2026-12-23")).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.getDoctorReport("2026-12-23", "invalid")).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.getDoctorReport("2026-12-24", "2026-12-23")).getStatus());
  }

  private static Doctor doctor(Long id, String name, Specialty specialty) {
    Doctor doctor = new Doctor();
    doctor.setId(id);
    doctor.setName(name);
    doctor.setSpecialty(specialty);
    doctor.setConsultationFee(200000);
    return doctor;
  }

  private static Appointment appt(
      Long id, Doctor doctor, LocalDate date, AppointmentStatus status, int totalAmount) {
    Appointment appointment = new Appointment();
    appointment.setId(id);
    appointment.setDoctor(doctor);
    appointment.setPatientName("Patient " + id);
    appointment.setAppointmentDate(date);
    appointment.setStartTime(LocalTime.of(9, 0));
    appointment.setStatus(status);
    appointment.setTotalAmount(totalAmount);
    return appointment;
  }
}
