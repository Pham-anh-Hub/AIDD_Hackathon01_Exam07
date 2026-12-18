package com.clinicq.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "reschedule_history")
public class RescheduleHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "appointment_id", nullable = false)
  private Appointment appointment;

  @Column(name = "old_date", nullable = false)
  private LocalDate oldDate;

  @JsonFormat(pattern = "HH:mm")
  @Column(name = "old_time", nullable = false)
  private LocalTime oldTime;

  @Column(name = "new_date", nullable = false)
  private LocalDate newDate;

  @JsonFormat(pattern = "HH:mm")
  @Column(name = "new_time", nullable = false)
  private LocalTime newTime;

  @Column(nullable = false)
  private int fee;

  @Column(name = "rescheduled_date", nullable = false)
  private LocalDate rescheduledDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Appointment getAppointment() { return appointment; }
  public void setAppointment(Appointment appointment) { this.appointment = appointment; }

  public LocalDate getOldDate() { return oldDate; }
  public void setOldDate(LocalDate oldDate) { this.oldDate = oldDate; }

  public LocalTime getOldTime() { return oldTime; }
  public void setOldTime(LocalTime oldTime) { this.oldTime = oldTime; }

  public LocalDate getNewDate() { return newDate; }
  public void setNewDate(LocalDate newDate) { this.newDate = newDate; }

  public LocalTime getNewTime() { return newTime; }
  public void setNewTime(LocalTime newTime) { this.newTime = newTime; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getRescheduledDate() { return rescheduledDate; }
  public void setRescheduledDate(LocalDate rescheduledDate) { this.rescheduledDate = rescheduledDate; }
}
