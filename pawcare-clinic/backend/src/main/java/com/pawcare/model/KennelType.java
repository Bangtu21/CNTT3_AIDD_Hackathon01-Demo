package com.pawcare.model;

public enum KennelType {
  SMALL(200000),
  LARGE(250000);

  private final int pricePerNight;

  KennelType(int pricePerNight) {
    this.pricePerNight = pricePerNight;
  }

  public int getPricePerNight() {
    return pricePerNight;
  }
}
