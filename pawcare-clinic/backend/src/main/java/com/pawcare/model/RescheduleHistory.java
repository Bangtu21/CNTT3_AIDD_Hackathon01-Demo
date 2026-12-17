package com.pawcare.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "stay_reschedule_history")
public class RescheduleHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "stay_id", nullable = false)
  private Stay stay;

  @Column(name = "old_check_in_date", nullable = false)
  private LocalDate oldCheckInDate;

  @Column(name = "new_check_in_date", nullable = false)
  private LocalDate newCheckInDate;

  @Column(name = "notice_days", nullable = false)
  private int noticeDays;

  @Column(nullable = false)
  private int fee;

  @Column(name = "rescheduled_date", nullable = false)
  private LocalDate rescheduledDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Stay getStay() { return stay; }
  public void setStay(Stay stay) { this.stay = stay; }

  public LocalDate getOldCheckInDate() { return oldCheckInDate; }
  public void setOldCheckInDate(LocalDate oldCheckInDate) { this.oldCheckInDate = oldCheckInDate; }

  public LocalDate getNewCheckInDate() { return newCheckInDate; }
  public void setNewCheckInDate(LocalDate newCheckInDate) { this.newCheckInDate = newCheckInDate; }

  public int getNoticeDays() { return noticeDays; }
  public void setNoticeDays(int noticeDays) { this.noticeDays = noticeDays; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getRescheduledDate() { return rescheduledDate; }
  public void setRescheduledDate(LocalDate rescheduledDate) { this.rescheduledDate = rescheduledDate; }
}
