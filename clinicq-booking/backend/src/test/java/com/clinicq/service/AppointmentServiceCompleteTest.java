package com.clinicq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.clinicq.dto.CompleteAppointmentRequest;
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
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceCompleteTest {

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
  void completeWithDiscountRoundingCapAndRescheduleFee() {
    // #9: 185000 + 150000 = 335000 -> 10% = 33500 -> 34000; total = 301000
    Appointment appt9 = checkedInAppointment(9L, 185000, 0);
    when(appointmentRepository.findById(9L)).thenReturn(Optional.of(appt9));
    when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

    Appointment res9 = appointmentService.completeAppointment(9L, request(150000, "HEALTH10"));
    assertEquals(AppointmentStatus.COMPLETED, res9.getStatus());
    assertEquals(150000, res9.getServiceFee());
    assertEquals("HEALTH10", res9.getDiscountCode());
    assertEquals(34000, res9.getDiscountAmount());
    assertEquals(301000, res9.getTotalAmount());
    assertEquals(LocalDate.of(2026, 12, 23), res9.getCompletedDate());

    // #3: 200000 + 400000 = 600000 -> 10% = 60000 -> capped 50000; total = 550000
    Appointment appt3 = checkedInAppointment(3L, 200000, 0);
    when(appointmentRepository.findById(3L)).thenReturn(Optional.of(appt3));

    Appointment res3 = appointmentService.completeAppointment(3L, request(400000, "HEALTH10"));
    assertEquals(50000, res3.getDiscountAmount());
    assertEquals(550000, res3.getTotalAmount());

    // rescheduleFee is NOT discounted, but added to totalAmount
    Appointment withReschedule = checkedInAppointment(21L, 230000, 35000);
    when(appointmentRepository.findById(21L)).thenReturn(Optional.of(withReschedule));

    Appointment res21 = appointmentService.completeAppointment(21L, request(0, "HEALTH10"));
    assertEquals(23000, res21.getDiscountAmount());
    assertEquals(242000, res21.getTotalAmount());
  }

  @Test
  void completeWithoutDiscountOrServiceFee() {
    Appointment appt = checkedInAppointment(9L, 185000, 0);
    when(appointmentRepository.findById(9L)).thenReturn(Optional.of(appt));
    when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

    Appointment res = appointmentService.completeAppointment(9L, request(null, ""));
    assertEquals(0, res.getServiceFee());
    assertNull(res.getDiscountCode());
    assertEquals(0, res.getDiscountAmount());
    assertEquals(185000, res.getTotalAmount());
  }

  @Test
  void completeInvalidServiceFeeOrDiscountCodeThrows400() {
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.completeAppointment(9L, request(-1, null))).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.completeAppointment(9L, request(12.5, null))).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.completeAppointment(9L, request("abc", null))).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.completeAppointment(9L, request(0, "health10"))).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.completeAppointment(9L, request(0, " HEALTH10"))).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.completeAppointment(9L, request(0, "VIP50"))).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class,
            () -> appointmentService.completeAppointment(9L, request(0, "   "))).getStatus());
  }

  @Test
  void completeNotFoundThrows404() {
    when(appointmentRepository.findById(999L)).thenReturn(Optional.empty());
    ApiException ex = assertThrows(ApiException.class,
        () -> appointmentService.completeAppointment(999L, null));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void completeNonCheckedInThrows409() {
    Appointment booked = checkedInAppointment(1L, 150000, 0);
    booked.setStatus(AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(1L)).thenReturn(Optional.of(booked));

    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class,
            () -> appointmentService.completeAppointment(1L, null)).getStatus());
  }

  private static CompleteAppointmentRequest request(Object serviceFee, String discountCode) {
    CompleteAppointmentRequest req = new CompleteAppointmentRequest();
    req.setServiceFee(serviceFee);
    req.setDiscountCode(discountCode);
    return req;
  }

  private static Appointment checkedInAppointment(Long id, int consultationFee, int rescheduleFee) {
    Doctor doctor = new Doctor();
    doctor.setId(2L);
    doctor.setName("Tran Van Hung");
    doctor.setSpecialty(Specialty.GENERAL);
    doctor.setConsultationFee(consultationFee);

    Appointment appointment = new Appointment();
    appointment.setId(id);
    appointment.setDoctor(doctor);
    appointment.setPatientName("Patient " + id);
    appointment.setAppointmentDate(LocalDate.of(2026, 12, 23));
    appointment.setStartTime(LocalTime.of(13, 30));
    appointment.setConsultationFee(consultationFee);
    appointment.setRescheduleFee(rescheduleFee);
    appointment.setStatus(AppointmentStatus.CHECKED_IN);
    return appointment;
  }
}
