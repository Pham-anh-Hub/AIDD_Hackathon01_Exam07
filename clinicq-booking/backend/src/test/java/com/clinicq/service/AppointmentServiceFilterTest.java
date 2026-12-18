package com.clinicq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.clinicq.exception.ApiException;
import com.clinicq.model.Appointment;
import com.clinicq.model.AppointmentStatus;
import com.clinicq.model.Doctor;
import com.clinicq.model.Specialty;
import com.clinicq.repository.AppointmentRepository;
import com.clinicq.repository.DoctorRepository;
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
class AppointmentServiceFilterTest {

  @Mock
  private AppointmentRepository appointmentRepository;

  @Mock
  private DoctorRepository doctorRepository;

  private AppointmentService appointmentService;
  private List<Appointment> sampleAppointments;

  @BeforeEach
  void setUp() {
    appointmentService = new AppointmentService(appointmentRepository, doctorRepository, "2026-12-23");

    Doctor generalDoc = doctor(1L, "Nguyen Thi Lan", Specialty.GENERAL);
    Doctor dermDoc = doctor(6L, "Vo Ngoc Anh", Specialty.DERMATOLOGY);
    Doctor pedDoc = doctor(3L, "Le Minh Tuan", Specialty.PEDIATRICS);

    sampleAppointments = List.of(
        appointment(1L, generalDoc, "Nguyen Van An", AppointmentStatus.BOOKED),
        appointment(2L, dermDoc, "Nguyen Thu Ha", AppointmentStatus.BOOKED),
        appointment(3L, pedDoc, "Nguyen Duc Long", AppointmentStatus.COMPLETED),
        appointment(4L, generalDoc, "Tran Thi Bich", AppointmentStatus.BOOKED)
    );
  }

  @Test
  void patientFilterCaseInsensitiveAndTrimmed() {
    when(appointmentRepository.findAllByOrderByIdAsc()).thenReturn(sampleAppointments);

    List<Appointment> result = appointmentService.listAppointments(null, "  NGUYEN ", null);

    assertEquals(List.of(1L, 2L, 3L), result.stream().map(Appointment::getId).toList());
  }

  @Test
  void patientFilterBlankIgnored() {
    when(appointmentRepository.findAllByOrderByIdAsc()).thenReturn(sampleAppointments);

    List<Appointment> result = appointmentService.listAppointments(null, "   ", null);

    assertEquals(4, result.size());
  }

  @Test
  void specialtyFilterValidAndCombined() {
    when(appointmentRepository.findAllByOrderByIdAsc()).thenReturn(sampleAppointments);

    List<Appointment> result = appointmentService.listAppointments("BOOKED", "nguyen", " DERMATOLOGY ");

    assertEquals(List.of(2L), result.stream().map(Appointment::getId).toList());
  }

  @Test
  void specialtyFilterInvalidThrows400() {
    ApiException ex = assertThrows(ApiException.class,
        () -> appointmentService.listAppointments(null, null, "CARDIOLOGY"));

    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  private static Doctor doctor(Long id, String name, Specialty specialty) {
    Doctor doctor = new Doctor();
    doctor.setId(id);
    doctor.setName(name);
    doctor.setSpecialty(specialty);
    doctor.setConsultationFee(200000);
    return doctor;
  }

  private static Appointment appointment(Long id, Doctor doctor, String patientName, AppointmentStatus status) {
    Appointment appointment = new Appointment();
    appointment.setId(id);
    appointment.setDoctor(doctor);
    appointment.setPatientName(patientName);
    appointment.setAppointmentDate(LocalDate.of(2026, 12, 23));
    appointment.setStartTime(LocalTime.of(8, 0));
    appointment.setConsultationFee(doctor.getConsultationFee());
    appointment.setStatus(status);
    return appointment;
  }
}
