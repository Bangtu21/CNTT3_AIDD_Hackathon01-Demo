package com.pawcare.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.pawcare.dto.DailyReportResponse;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleHistoryRepository;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class StayServiceReportTest {
  @Mock
  private StayRepository stayRepository;

  @Mock
  private RescheduleHistoryRepository rescheduleHistoryRepository;

  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, rescheduleHistoryRepository, "2026-12-20");
  }

  private Stay makeCompletedStay(
      Long id, String petName, KennelType type, LocalDate checkInDate, LocalDate completedDate,
      int totalPrice, int totalFee, int discount, int finalAmount) {
    Stay stay = new Stay();
    stay.setId(id);
    stay.setPetName(petName);
    stay.setOwnerName("Owner " + id);
    stay.setKennelType(type);
    stay.setCheckInDate(checkInDate);
    stay.setNights(2);
    stay.setTotalPrice(totalPrice);
    stay.setStatus(StayStatus.COMPLETED);
    stay.setRescheduleCount(totalFee > 0 ? 1 : 0);
    stay.setTotalFee(totalFee);
    stay.setDiscount(discount);
    stay.setFinalAmount(finalAmount);
    stay.setCompletedDate(completedDate);
    return stay;
  }

  @Test
  void getDailyReport_aggregatesCapacityAndRevenueForCompletedDate() {
    LocalDate d = LocalDate.of(2026, 12, 19);
    Stay mochi = makeCompletedStay(
        18L, "Mochi", KennelType.SMALL, LocalDate.of(2026, 12, 17), d, 400000, 60000, 40000, 420000);
    Stay bo = makeCompletedStay(
        19L, "Bo", KennelType.LARGE, LocalDate.of(2026, 12, 18), d, 250000, 0, 0, 250000);

    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(d, KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(1L);
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(d, KennelType.LARGE, StayStatus.BOOKED))
        .thenReturn(1L);
    when(stayRepository.findByStatusAndCompletedDate(StayStatus.COMPLETED, d))
        .thenReturn(List.of(mochi, bo));

    DailyReportResponse report = stayService.getDailyReport("2026-12-19");

    assertThat(report.getDate()).isEqualTo(d);
    assertThat(report.getCapacity().getMaxPerType()).isEqualTo(4);
    assertThat(report.getCapacity().getSmall().getBooked()).isEqualTo(1);
    assertThat(report.getCapacity().getSmall().getAvailable()).isEqualTo(3);
    assertThat(report.getCapacity().getLarge().getBooked()).isEqualTo(1);
    assertThat(report.getCapacity().getLarge().getAvailable()).isEqualTo(3);

    assertThat(report.getRevenue().getCompletedCount()).isEqualTo(2);
    assertThat(report.getRevenue().getTotalPrice()).isEqualTo(650000L);
    assertThat(report.getRevenue().getTotalFee()).isEqualTo(60000L);
    assertThat(report.getRevenue().getTotalDiscount()).isEqualTo(40000L);
    assertThat(report.getRevenue().getTotalFinalAmount()).isEqualTo(670000L);
  }

  @Test
  void getDailyReport_handlesFullCapacityAndZeroRevenue() {
    LocalDate d = LocalDate.of(2026, 12, 26);
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(d, KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(4L);
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(d, KennelType.LARGE, StayStatus.BOOKED))
        .thenReturn(0L);
    when(stayRepository.findByStatusAndCompletedDate(StayStatus.COMPLETED, d))
        .thenReturn(List.of());

    DailyReportResponse report = stayService.getDailyReport("2026-12-26");

    assertThat(report.getCapacity().getSmall().getBooked()).isEqualTo(4);
    assertThat(report.getCapacity().getSmall().getAvailable()).isZero();
    assertThat(report.getCapacity().getLarge().getBooked()).isZero();
    assertThat(report.getCapacity().getLarge().getAvailable()).isEqualTo(4);

    assertThat(report.getRevenue().getCompletedCount()).isZero();
    assertThat(report.getRevenue().getTotalPrice()).isZero();
    assertThat(report.getRevenue().getTotalFee()).isZero();
    assertThat(report.getRevenue().getTotalDiscount()).isZero();
    assertThat(report.getRevenue().getTotalFinalAmount()).isZero();
  }

  @Test
  void getDailyReport_rejectsNullBlankBadFormatAndInvalidCalendarDateWith400() {
    for (String badDate : new String[] {null, "", "   ", "2026/12/20", "2026-02-31"}) {
      assertThatThrownBy(() -> stayService.getDailyReport(badDate))
          .isInstanceOf(ApiException.class)
          .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
  }
}
