package com.pawcare.dto;

import java.time.LocalDate;

public class DailyReportResponse {
  private final LocalDate date;
  private final CapacityReport capacity;
  private final RevenueReport revenue;

  public DailyReportResponse(LocalDate date, CapacityReport capacity, RevenueReport revenue) {
    this.date = date;
    this.capacity = capacity;
    this.revenue = revenue;
  }

  public LocalDate getDate() { return date; }
  public CapacityReport getCapacity() { return capacity; }
  public RevenueReport getRevenue() { return revenue; }

  public static class CapacityReport {
    private final int maxPerType;
    private final KennelCapacityReport small;
    private final KennelCapacityReport large;

    public CapacityReport(int maxPerType, KennelCapacityReport small, KennelCapacityReport large) {
      this.maxPerType = maxPerType;
      this.small = small;
      this.large = large;
    }

    public int getMaxPerType() { return maxPerType; }
    public KennelCapacityReport getSmall() { return small; }
    public KennelCapacityReport getLarge() { return large; }
  }

  public static class KennelCapacityReport {
    private final int booked;
    private final int available;

    public KennelCapacityReport(int booked, int available) {
      this.booked = booked;
      this.available = available;
    }

    public int getBooked() { return booked; }
    public int getAvailable() { return available; }
  }

  public static class RevenueReport {
    private final int completedCount;
    private final long totalPrice;
    private final long totalFee;
    private final long totalDiscount;
    private final long totalFinalAmount;

    public RevenueReport(
        int completedCount,
        long totalPrice,
        long totalFee,
        long totalDiscount,
        long totalFinalAmount) {
      this.completedCount = completedCount;
      this.totalPrice = totalPrice;
      this.totalFee = totalFee;
      this.totalDiscount = totalDiscount;
      this.totalFinalAmount = totalFinalAmount;
    }

    public int getCompletedCount() { return completedCount; }
    public long getTotalPrice() { return totalPrice; }
    public long getTotalFee() { return totalFee; }
    public long getTotalDiscount() { return totalDiscount; }
    public long getTotalFinalAmount() { return totalFinalAmount; }
  }
}
