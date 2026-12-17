package com.pawcare.dto;

public class CreateStayRequest {
  private String petName;
  private String ownerName;
  private String kennelType;
  private String checkInDate;
  private Integer nights;

  public String getPetName() { return petName; }
  public void setPetName(String petName) { this.petName = petName; }

  public String getOwnerName() { return ownerName; }
  public void setOwnerName(String ownerName) { this.ownerName = ownerName; }

  public String getKennelType() { return kennelType; }
  public void setKennelType(String kennelType) { this.kennelType = kennelType; }

  public String getCheckInDate() { return checkInDate; }
  public void setCheckInDate(String checkInDate) { this.checkInDate = checkInDate; }

  public Integer getNights() { return nights; }
  public void setNights(Integer nights) { this.nights = nights; }
}
