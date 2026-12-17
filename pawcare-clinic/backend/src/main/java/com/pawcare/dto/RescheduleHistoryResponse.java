package com.pawcare.dto;

import com.pawcare.model.RescheduleHistory;
import java.time.LocalDate;

public class RescheduleHistoryResponse {
  private final Long id;
  private final Long stayId;
  private final LocalDate oldCheckInDate;
  private final LocalDate newCheckInDate;
  private final int noticeDays;
  private final int fee;
  private final LocalDate rescheduledDate;

  public RescheduleHistoryResponse(
      Long id,
      Long stayId,
      LocalDate oldCheckInDate,
      LocalDate newCheckInDate,
      int noticeDays,
      int fee,
      LocalDate rescheduledDate) {
    this.id = id;
    this.stayId = stayId;
    this.oldCheckInDate = oldCheckInDate;
    this.newCheckInDate = newCheckInDate;
    this.noticeDays = noticeDays;
    this.fee = fee;
    this.rescheduledDate = rescheduledDate;
  }

  public static RescheduleHistoryResponse fromEntity(RescheduleHistory entity) {
    return new RescheduleHistoryResponse(
        entity.getId(),
        entity.getStay().getId(),
        entity.getOldCheckInDate(),
        entity.getNewCheckInDate(),
        entity.getNoticeDays(),
        entity.getFee(),
        entity.getRescheduledDate());
  }

  public Long getId() { return id; }
  public Long getStayId() { return stayId; }
  public LocalDate getOldCheckInDate() { return oldCheckInDate; }
  public LocalDate getNewCheckInDate() { return newCheckInDate; }
  public int getNoticeDays() { return noticeDays; }
  public int getFee() { return fee; }
  public LocalDate getRescheduledDate() { return rescheduledDate; }
}
