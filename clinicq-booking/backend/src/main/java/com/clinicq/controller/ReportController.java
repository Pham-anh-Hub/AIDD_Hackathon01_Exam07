package com.clinicq.controller;

import com.clinicq.dto.DoctorReportResponse;
import com.clinicq.service.AppointmentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
  private final AppointmentService appointmentService;

  public ReportController(AppointmentService appointmentService) {
    this.appointmentService = appointmentService;
  }

  @GetMapping("/doctors")
  public DoctorReportResponse getDoctorReport(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return appointmentService.getDoctorReport(from, to);
  }
}
