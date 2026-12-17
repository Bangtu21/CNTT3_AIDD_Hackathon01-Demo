package com.pawcare.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "stays")
public class Stay {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "pet_name", nullable = false, length = 100)
  private String petName;

  @Column(name = "owner_name", nullable = false, length = 100)
  private String ownerName;

  @Enumerated(EnumType.STRING)
  @Column(name = "kennel_type", nullable = false, length = 10)
  private KennelType kennelType;

  @Column(name = "check_in_date", nullable = false)
  private LocalDate checkInDate;

  @Column(nullable = false)
  private int nights;

  @Column(name = "total_price", nullable = false)
  private int totalPrice;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private StayStatus status = StayStatus.BOOKED;

  @Column(name = "reschedule_count", nullable = false)
  private int rescheduleCount = 0;

  @Column(name = "total_fee", nullable = false)
  private int totalFee = 0;

  @Column(nullable = false)
  private int discount = 0;

  @Column(name = "final_amount", nullable = false)
  private int finalAmount = 0;

  @Column(name = "completed_date")
  private LocalDate completedDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public String getPetName() { return petName; }
  public void setPetName(String petName) { this.petName = petName; }

  public String getOwnerName() { return ownerName; }
  public void setOwnerName(String ownerName) { this.ownerName = ownerName; }

  public KennelType getKennelType() { return kennelType; }
  public void setKennelType(KennelType kennelType) { this.kennelType = kennelType; }

  public LocalDate getCheckInDate() { return checkInDate; }
  public void setCheckInDate(LocalDate checkInDate) { this.checkInDate = checkInDate; }

  public int getNights() { return nights; }
  public void setNights(int nights) { this.nights = nights; }

  public int getTotalPrice() { return totalPrice; }
  public void setTotalPrice(int totalPrice) { this.totalPrice = totalPrice; }

  public StayStatus getStatus() { return status; }
  public void setStatus(StayStatus status) { this.status = status; }

  public int getRescheduleCount() { return rescheduleCount; }
  public void setRescheduleCount(int rescheduleCount) { this.rescheduleCount = rescheduleCount; }

  public int getTotalFee() { return totalFee; }
  public void setTotalFee(int totalFee) { this.totalFee = totalFee; }

  public int getDiscount() { return discount; }
  public void setDiscount(int discount) { this.discount = discount; }

  public int getFinalAmount() { return finalAmount; }
  public void setFinalAmount(int finalAmount) { this.finalAmount = finalAmount; }

  public LocalDate getCompletedDate() { return completedDate; }
  public void setCompletedDate(LocalDate completedDate) { this.completedDate = completedDate; }
}
