package com.clinicq.dto;

import com.clinicq.model.Appointment;
import com.clinicq.model.RescheduleHistory;
import java.util.List;

public class RescheduleResponse {
  private Appointment appointment;
  private int fee;
  private List<RescheduleHistory> history;

  public RescheduleResponse(Appointment appointment, int fee, List<RescheduleHistory> history) {
    this.appointment = appointment;
    this.fee = fee;
    this.history = history;
  }

  public Appointment getAppointment() {
    return appointment;
  }

  public int getFee() {
    return fee;
  }

  public List<RescheduleHistory> getHistory() {
    return history;
  }
}
