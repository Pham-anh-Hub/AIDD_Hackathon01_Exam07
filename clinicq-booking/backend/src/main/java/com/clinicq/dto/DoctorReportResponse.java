package com.clinicq.dto;

import java.time.LocalDate;
import java.util.List;

public class DoctorReportResponse {
  private LocalDate from;
  private LocalDate to;
  private List<DoctorReportItem> doctors;

  public DoctorReportResponse(LocalDate from, LocalDate to, List<DoctorReportItem> doctors) {
    this.from = from;
    this.to = to;
    this.doctors = doctors;
  }

  public LocalDate getFrom() { return from; }
  public LocalDate getTo() { return to; }
  public List<DoctorReportItem> getDoctors() { return doctors; }
}
