package com.pawcare.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.RescheduleStayRequest;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleHistoryRepository;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class StayServiceCompleteTest {
  @Mock
  private StayRepository stayRepository;

  @Mock
  private RescheduleHistoryRepository rescheduleHistoryRepository;

  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, rescheduleHistoryRepository, "2026-12-20");
  }

  private Stay makeStay(
      Long id,
      String petName,
      KennelType kennelType,
      LocalDate checkInDate,
      int nights,
      int totalPrice,
      StayStatus status,
      int rescheduleCount,
      int totalFee) {
    Stay stay = new Stay();
    stay.setId(id);
    stay.setPetName(petName);
    stay.setOwnerName("Owner " + id);
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(nights);
    stay.setTotalPrice(totalPrice);
    stay.setStatus(status);
    stay.setRescheduleCount(rescheduleCount);
    stay.setTotalFee(totalFee);
    stay.setDiscount(0);
    stay.setFinalAmount(status == StayStatus.COMPLETED ? totalPrice + totalFee : 0);
    stay.setCompletedDate(status == StayStatus.COMPLETED ? LocalDate.of(2026, 12, 19) : null);
    return stay;
  }

  private CompleteStayRequest codeReq(String loyaltyCode) {
    CompleteStayRequest req = new CompleteStayRequest();
    req.setLoyaltyCode(loyaltyCode);
    return req;
  }

  @Test
  void completeStay_withoutCodeSetsZeroDiscountAndComputesFinalAmount() {
    Stay pi1 = makeStay(16L, "Pi", KennelType.SMALL, LocalDate.of(2026, 12, 17), 2, 400000, StayStatus.BOOKED, 1, 60000);
    Stay pi2 = makeStay(160L, "Pi2", KennelType.SMALL, LocalDate.of(2026, 12, 17), 2, 400000, StayStatus.BOOKED, 1, 60000);
    Stay pi3 = makeStay(161L, "Pi3", KennelType.SMALL, LocalDate.of(2026, 12, 17), 2, 400000, StayStatus.BOOKED, 1, 60000);

    when(stayRepository.findById(16L)).thenReturn(Optional.of(pi1));
    when(stayRepository.findById(160L)).thenReturn(Optional.of(pi2));
    when(stayRepository.findById(161L)).thenReturn(Optional.of(pi3));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay resNull = stayService.completeStay(16L, null);
    assertThat(resNull.getStatus()).isEqualTo(StayStatus.COMPLETED);
    assertThat(resNull.getDiscount()).isZero();
    assertThat(resNull.getFinalAmount()).isEqualTo(460000);
    assertThat(resNull.getCompletedDate()).isEqualTo(LocalDate.of(2026, 12, 20));

    Stay resEmpty = stayService.completeStay(160L, new CompleteStayRequest());
    assertThat(resEmpty.getDiscount()).isZero();
    assertThat(resEmpty.getFinalAmount()).isEqualTo(460000);

    Stay resBlank = stayService.completeStay(161L, codeReq("   "));
    assertThat(resBlank.getDiscount()).isZero();
    assertThat(resBlank.getFinalAmount()).isEqualTo(460000);
  }

  @Test
  void completeStay_withPaw10Applies10PercentWithFeeAndCap100000AndHalfUpRounding() {
    Stay lucky = makeStay(3L, "Lucky", KennelType.LARGE, LocalDate.of(2026, 12, 20), 2, 500000, StayStatus.BOOKED, 0, 0);
    Stay pi = makeStay(16L, "Pi", KennelType.SMALL, LocalDate.of(2026, 12, 17), 2, 400000, StayStatus.BOOKED, 1, 60000);
    Stay rex = makeStay(14L, "Rex", KennelType.LARGE, LocalDate.of(2026, 12, 16), 5, 1250000, StayStatus.BOOKED, 0, 0);
    Stay oddUp = makeStay(90L, "OddUp", KennelType.SMALL, LocalDate.of(2026, 12, 20), 2, 1005, StayStatus.BOOKED, 0, 0);
    Stay oddDown = makeStay(91L, "OddDown", KennelType.SMALL, LocalDate.of(2026, 12, 20), 2, 1004, StayStatus.BOOKED, 0, 0);

    when(stayRepository.findById(3L)).thenReturn(Optional.of(lucky));
    when(stayRepository.findById(16L)).thenReturn(Optional.of(pi));
    when(stayRepository.findById(14L)).thenReturn(Optional.of(rex));
    when(stayRepository.findById(90L)).thenReturn(Optional.of(oddUp));
    when(stayRepository.findById(91L)).thenReturn(Optional.of(oddDown));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay luckyDone = stayService.completeStay(3L, codeReq(" PAW10 "));
    assertThat(luckyDone.getDiscount()).isEqualTo(50000);
    assertThat(luckyDone.getFinalAmount()).isEqualTo(450000);
    assertThat(luckyDone.getCompletedDate()).isEqualTo(LocalDate.of(2026, 12, 20));

    Stay piDone = stayService.completeStay(16L, codeReq("PAW10"));
    assertThat(piDone.getDiscount()).isEqualTo(40000);
    assertThat(piDone.getFinalAmount()).isEqualTo(420000);

    Stay rexDone = stayService.completeStay(14L, codeReq("PAW10"));
    assertThat(rexDone.getDiscount()).isEqualTo(100000);
    assertThat(rexDone.getFinalAmount()).isEqualTo(1150000);

    assertThat(stayService.completeStay(90L, codeReq("PAW10")).getDiscount()).isEqualTo(101);
    assertThat(stayService.completeStay(91L, codeReq("PAW10")).getDiscount()).isEqualTo(100);
  }

  @Test
  void completeStay_rejectsNonBookedAndFutureCheckInWith409AndBlocksLaterCancelOrReschedule() {
    Stay kiki = makeStay(4L, "Kiki", KennelType.SMALL, LocalDate.of(2026, 12, 28), 1, 200000, StayStatus.CANCELLED, 0, 0);
    Stay max = makeStay(5L, "Max", KennelType.LARGE, LocalDate.of(2026, 12, 15), 2, 500000, StayStatus.COMPLETED, 0, 0);
    Stay milo = makeStay(1L, "Milo", KennelType.SMALL, LocalDate.of(2026, 12, 25), 2, 400000, StayStatus.BOOKED, 0, 0);
    Stay lucky = makeStay(3L, "Lucky", KennelType.LARGE, LocalDate.of(2026, 12, 20), 2, 500000, StayStatus.BOOKED, 0, 0);

    when(stayRepository.findById(4L)).thenReturn(Optional.of(kiki));
    when(stayRepository.findById(5L)).thenReturn(Optional.of(max));
    when(stayRepository.findById(1L)).thenReturn(Optional.of(milo));
    when(stayRepository.findById(3L)).thenReturn(Optional.of(lucky));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    assertThatThrownBy(() -> stayService.completeStay(4L, codeReq("BAD")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

    assertThatThrownBy(() -> stayService.completeStay(5L, null))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

    assertThatThrownBy(() -> stayService.completeStay(1L, codeReq("PAW10")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

    stayService.completeStay(3L, null);
    assertThatThrownBy(() -> stayService.cancelStay(3L))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

    RescheduleStayRequest rescheduleReq = new RescheduleStayRequest();
    rescheduleReq.setNewCheckInDate("2026-12-27");
    assertThatThrownBy(() -> stayService.rescheduleStay(3L, rescheduleReq))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
  }

  @Test
  void completeStay_rejectsInvalidCodeLowercaseAndOneNightWith400AndMissingWith404() {
    Stay lucky = makeStay(3L, "Lucky", KennelType.LARGE, LocalDate.of(2026, 12, 20), 2, 500000, StayStatus.BOOKED, 0, 0);
    Stay coco = makeStay(13L, "Coco", KennelType.SMALL, LocalDate.of(2026, 12, 18), 1, 200000, StayStatus.BOOKED, 0, 0);

    when(stayRepository.findById(3L)).thenReturn(Optional.of(lucky));
    when(stayRepository.findById(13L)).thenReturn(Optional.of(coco));
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    assertThatThrownBy(() -> stayService.completeStay(3L, codeReq("PAW20")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

    assertThatThrownBy(() -> stayService.completeStay(3L, codeReq("paw10")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

    assertThatThrownBy(() -> stayService.completeStay(13L, codeReq("PAW10")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

    Stay cocoWithoutCode = stayService.completeStay(13L, null);
    assertThat(cocoWithoutCode.getFinalAmount()).isEqualTo(200000);
    assertThat(cocoWithoutCode.getDiscount()).isZero();

    assertThatThrownBy(() -> stayService.completeStay(999L, null))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
  }
}
