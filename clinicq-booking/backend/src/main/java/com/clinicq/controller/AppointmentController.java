package com.clinicq.controller;

import com.clinicq.dto.CheckInRequest;
import com.clinicq.dto.CompleteAppointmentRequest;
import com.clinicq.dto.CreateAppointmentRequest;
import com.clinicq.dto.RescheduleRequest;
import com.clinicq.dto.RescheduleResponse;
import com.clinicq.model.Appointment;
import com.clinicq.model.RescheduleHistory;
import com.clinicq.service.AppointmentService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
  private final AppointmentService appointmentService;

  public AppointmentController(AppointmentService appointmentService) {
    this.appointmentService = appointmentService;
  }

  @GetMapping
  public Map<String, List<Appointment>> listAppointments(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String patient,
      @RequestParam(required = false) String specialty) {
    return Map.of("appointments", appointmentService.listAppointments(status, patient, specialty));
  }

  @PostMapping
  public ResponseEntity<Map<String, Appointment>> createAppointment(@RequestBody CreateAppointmentRequest request) {
    Appointment created = appointmentService.createAppointment(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("appointment", created));
  }

  @PostMapping("/{id}/check-in")
  public Map<String, Appointment> checkInAppointment(
      @PathVariable Long id,
      @RequestBody(required = false) CheckInRequest request) {
    return Map.of("appointment", appointmentService.checkInAppointment(id, request));
  }

  @PostMapping("/{id}/reschedule")
  public RescheduleResponse rescheduleAppointment(
      @PathVariable Long id,
      @RequestBody(required = false) RescheduleRequest request) {
    return appointmentService.rescheduleAppointment(id, request);
  }

  @GetMapping("/{id}/reschedule-history")
  public Map<String, List<RescheduleHistory>> getRescheduleHistory(@PathVariable Long id) {
    return Map.of("history", appointmentService.getRescheduleHistory(id));
  }

  @PostMapping("/{id}/complete")
  public Map<String, Appointment> completeAppointment(
      @PathVariable Long id,
      @RequestBody(required = false) CompleteAppointmentRequest request) {
    return Map.of("appointment", appointmentService.completeAppointment(id, request));
  }
}
