package com.pawcare.dto;

import com.pawcare.model.Stay;
import java.util.List;

public class RescheduleStayResponse {
  private final Stay stay;
  private final int fee;
  private final List<RescheduleHistoryResponse> history;

  public RescheduleStayResponse(Stay stay, int fee, List<RescheduleHistoryResponse> history) {
    this.stay = stay;
    this.fee = fee;
    this.history = history;
  }

  public Stay getStay() { return stay; }
  public int getFee() { return fee; }
  public List<RescheduleHistoryResponse> getHistory() { return history; }
}
