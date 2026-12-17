package com.pawcare.service;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.DailyReportResponse;
import com.pawcare.dto.RescheduleHistoryResponse;
import com.pawcare.dto.RescheduleStayRequest;
import com.pawcare.dto.RescheduleStayResponse;
import com.pawcare.dto.StayHistoryResponse;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.RescheduleHistory;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleHistoryRepository;
import com.pawcare.repository.StayRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StayService {
  public static final int MAX_CAPACITY_PER_TYPE = 4;
  public static final int MAX_RESCHEDULES = 2;
  public static final String LOYALTY_CODE_PAW10 = "PAW10";
  public static final int MAX_LOYALTY_DISCOUNT = 100_000;

  private final StayRepository stayRepository;
  private final RescheduleHistoryRepository rescheduleHistoryRepository;
  private final String configuredToday;

  public StayService(
      StayRepository stayRepository,
      RescheduleHistoryRepository rescheduleHistoryRepository,
      @Value("${pawcare.today:2026-12-20}") String configuredToday) {
    this.stayRepository = stayRepository;
    this.rescheduleHistoryRepository = rescheduleHistoryRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  private StayStatus parseStatusFilter(String statusFilter) {
    if (statusFilter == null || statusFilter.trim().isEmpty()) {
      return null;
    }
    try {
      return StayStatus.valueOf(statusFilter.trim());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED, or COMPLETED");
    }
  }

  private String normalizePetNameFilter(String petNameFilter) {
    if (petNameFilter == null) {
      return null;
    }
    String trimmed = petNameFilter.trim();
    return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
  }

  public List<Stay> listStays(String statusFilter, String petNameFilter) {
    StayStatus targetStatus = parseStatusFilter(statusFilter);
    String normalizedPetName = normalizePetNameFilter(petNameFilter);
    List<Stay> stays = stayRepository.findAllByOrderByIdAsc();
    if (targetStatus == null && normalizedPetName == null) {
      return stays;
    }
    return stays.stream()
        .filter(stay -> targetStatus == null || stay.getStatus() == targetStatus)
        .filter(stay -> normalizedPetName == null
            || (stay.getPetName() != null
                && stay.getPetName().toLowerCase(Locale.ROOT).contains(normalizedPetName)))
        .toList();
  }

  public Stay createStay(CreateStayRequest request) {
    if (request == null || request.getPetName() == null || request.getPetName().isBlank()
        || request.getOwnerName() == null || request.getOwnerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "petName and ownerName are required");
    }
    KennelType kennelType;
    try {
      kennelType = KennelType.valueOf(request.getKennelType());
    } catch (Exception ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
    LocalDate checkInDate = parseStrictDate(request.getCheckInDate(), "checkInDate");
    if (checkInDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot book a date in the past");
    }
    if (request.getNights() == null || request.getNights() < 1 || request.getNights() > 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "nights must be between 1 and 30");
    }
    long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        checkInDate, kennelType, StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No available kennels for this date");
    }

    Stay stay = new Stay();
    stay.setPetName(request.getPetName().trim());
    stay.setOwnerName(request.getOwnerName().trim());
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(request.getNights());
    stay.setTotalPrice(kennelType.getPricePerNight() * request.getNights());
    stay.setStatus(StayStatus.BOOKED);
    return stayRepository.save(stay);
  }

  private Stay findStayOrThrow(Long id) {
    return stayRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
  }

  private int calculateRoundedPercent(int amount, int percent) {
    return BigDecimal.valueOf(amount)
        .multiply(BigDecimal.valueOf(percent))
        .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
        .intValueExact();
  }

  private int calculateRescheduleFee(int totalPrice, long noticeDays) {
    if (noticeDays >= 3) {
      return 0;
    }
    int ratePercent = noticeDays >= 1 ? 15 : 30;
    return calculateRoundedPercent(totalPrice, ratePercent);
  }

  private List<RescheduleHistoryResponse> loadHistoryResponses(Long stayId) {
    return rescheduleHistoryRepository.findByStayIdOrderByIdAsc(stayId).stream()
        .map(RescheduleHistoryResponse::fromEntity)
        .toList();
  }

  @Transactional
  public Stay cancelStay(Long id) {
    Stay stay = findStayOrThrow(id);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return stayRepository.save(stay);
  }

  @Transactional
  public RescheduleStayResponse rescheduleStay(Long id, RescheduleStayRequest request) {
    Stay stay = findStayOrThrow(id);
    LocalDate today = getToday();
    LocalDate newDate = parseStrictDate(
        request == null ? null : request.getNewCheckInDate(), "newCheckInDate");
    if (newDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newCheckInDate cannot be in the past");
    }
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be rescheduled");
    }
    if (stay.getRescheduleCount() >= MAX_RESCHEDULES) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit (2) reached");
    }
    LocalDate oldDate = stay.getCheckInDate();
    long noticeDays = ChronoUnit.DAYS.between(today, oldDate);
    if (noticeDays < 0) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot reschedule a stay past its check-in date");
    }
    if (newDate.equals(oldDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newCheckInDate must be different from current checkInDate");
    }
    long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        newDate, stay.getKennelType(), StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No available kennels for the new date");
    }

    int fee = calculateRescheduleFee(stay.getTotalPrice(), noticeDays);
    stay.setCheckInDate(newDate);
    stay.setRescheduleCount(stay.getRescheduleCount() + 1);
    stay.setTotalFee(stay.getTotalFee() + fee);
    Stay updatedStay = stayRepository.save(stay);

    RescheduleHistory historyEntry = new RescheduleHistory();
    historyEntry.setStay(updatedStay);
    historyEntry.setOldCheckInDate(oldDate);
    historyEntry.setNewCheckInDate(newDate);
    historyEntry.setNoticeDays((int) noticeDays);
    historyEntry.setFee(fee);
    historyEntry.setRescheduledDate(today);
    rescheduleHistoryRepository.save(historyEntry);

    return new RescheduleStayResponse(updatedStay, fee, loadHistoryResponses(updatedStay.getId()));
  }

  @Transactional(readOnly = true)
  public StayHistoryResponse getStayHistory(Long id) {
    Stay stay = findStayOrThrow(id);
    return new StayHistoryResponse(stay, loadHistoryResponses(stay.getId()));
  }

  @Transactional
  public Stay completeStay(Long id, CompleteStayRequest request) {
    Stay stay = findStayOrThrow(id);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be completed");
    }
    LocalDate today = getToday();
    if (stay.getCheckInDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot complete a stay before its check-in date");
    }
    String code = (request == null || request.getLoyaltyCode() == null)
        ? ""
        : request.getLoyaltyCode().trim();
    int discount = 0;
    if (!code.isEmpty()) {
      if (!LOYALTY_CODE_PAW10.equals(code)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid loyalty code");
      }
      if (stay.getNights() < 2) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "PAW10 requires at least 2 nights");
      }
      discount = Math.min(calculateRoundedPercent(stay.getTotalPrice(), 10), MAX_LOYALTY_DISCOUNT);
    }

    int finalAmount = stay.getTotalPrice() + stay.getTotalFee() - discount;
    stay.setDiscount(discount);
    stay.setFinalAmount(finalAmount);
    stay.setStatus(StayStatus.COMPLETED);
    stay.setCompletedDate(today);
    return stayRepository.save(stay);
  }

  @Transactional(readOnly = true)
  public DailyReportResponse getDailyReport(String rawDate) {
    LocalDate reportDate = parseStrictDate(rawDate, "date");

    int smallBooked = (int) stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        reportDate, KennelType.SMALL, StayStatus.BOOKED);
    int largeBooked = (int) stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        reportDate, KennelType.LARGE, StayStatus.BOOKED);
    DailyReportResponse.CapacityReport capacity = new DailyReportResponse.CapacityReport(
        MAX_CAPACITY_PER_TYPE,
        new DailyReportResponse.KennelCapacityReport(
            smallBooked, Math.max(0, MAX_CAPACITY_PER_TYPE - smallBooked)),
        new DailyReportResponse.KennelCapacityReport(
            largeBooked, Math.max(0, MAX_CAPACITY_PER_TYPE - largeBooked)));

    List<Stay> completedStays = stayRepository.findByStatusAndCompletedDate(
        StayStatus.COMPLETED, reportDate);
    long totalPrice = 0;
    long totalFee = 0;
    long totalDiscount = 0;
    long totalFinalAmount = 0;
    for (Stay stay : completedStays) {
      totalPrice += stay.getTotalPrice();
      totalFee += stay.getTotalFee();
      totalDiscount += stay.getDiscount();
      totalFinalAmount += stay.getFinalAmount();
    }
    DailyReportResponse.RevenueReport revenue = new DailyReportResponse.RevenueReport(
        completedStays.size(), totalPrice, totalFee, totalDiscount, totalFinalAmount);

    return new DailyReportResponse(reportDate, capacity, revenue);
  }
}
