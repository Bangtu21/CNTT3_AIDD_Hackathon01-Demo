package com.pawcare.dto;

import com.pawcare.model.Stay;
import java.util.List;

public class StayHistoryResponse {
  private final Stay stay;
  private final List<RescheduleHistoryResponse> history;

  public StayHistoryResponse(Stay stay, List<RescheduleHistoryResponse> history) {
    this.stay = stay;
    this.history = history;
  }

  public Stay getStay() { return stay; }
  public List<RescheduleHistoryResponse> getHistory() { return history; }
}
