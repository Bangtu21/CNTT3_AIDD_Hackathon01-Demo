package com.pawcare.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class StayServiceRescheduleTest {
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
    stay.setNights(2);
    stay.setTotalPrice(totalPrice);
    stay.setStatus(status);
    stay.setRescheduleCount(rescheduleCount);
    stay.setTotalFee(totalFee);
    stay.setDiscount(0);
    stay.setFinalAmount(status == StayStatus.COMPLETED ? totalPrice : 0);
    stay.setCompletedDate(status == StayStatus.COMPLETED ? LocalDate.of(2026, 12, 19) : null);
    return stay;
  }

  private RescheduleStayRequest req(String newCheckInDate) {
    RescheduleStayRequest r = new RescheduleStayRequest();
    r.setNewCheckInDate(newCheckInDate);
    return r;
  }

  private void wireHistoryStore(List<RescheduleHistory> historyStore) {
    AtomicLong seq = new AtomicLong(1);
    when(rescheduleHistoryRepository.save(any(RescheduleHistory.class))).thenAnswer(inv -> {
      RescheduleHistory item = inv.getArgument(0);
      if (item.getId() == null) {
        item.setId(seq.getAndIncrement());
      }
      historyStore.add(item);
      return item;
    });
    when(rescheduleHistoryRepository.findByStayIdOrderByIdAsc(any(Long.class))).thenAnswer(inv -> {
      Long stayId = inv.getArgument(0);
      return historyStore.stream().filter(h -> h.getStay().getId().equals(stayId)).toList();
    });
  }

  @Test
  void rescheduleStay_calculatesZeroFeeWhenNoticeDaysAtLeastThree() {
    Stay mun = makeStay(11L, "Mun", KennelType.SMALL, LocalDate.of(2026, 12, 23), 200000, StayStatus.BOOKED, 0, 0);
    List<RescheduleHistory> historyStore = new ArrayList<>();
    when(stayRepository.findById(11L)).thenReturn(Optional.of(mun));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        LocalDate.of(2026, 12, 27), KennelType.SMALL, StayStatus.BOOKED)).thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    wireHistoryStore(historyStore);

    RescheduleStayResponse response = stayService.rescheduleStay(11L, req("2026-12-27"));

    assertThat(response.getFee()).isZero();
    assertThat(response.getStay().getCheckInDate()).isEqualTo(LocalDate.of(2026, 12, 27));
    assertThat(response.getStay().getRescheduleCount()).isEqualTo(1);
    assertThat(response.getStay().getTotalFee()).isZero();
    assertThat(response.getHistory()).hasSize(1);
    assertThat(response.getHistory().get(0).getOldCheckInDate()).isEqualTo(LocalDate.of(2026, 12, 23));
    assertThat(response.getHistory().get(0).getNewCheckInDate()).isEqualTo(LocalDate.of(2026, 12, 27));
    assertThat(response.getHistory().get(0).getNoticeDays()).isEqualTo(3);
    assertThat(response.getHistory().get(0).getFee()).isZero();
    assertThat(response.getHistory().get(0).getRescheduledDate()).isEqualTo(LocalDate.of(2026, 12, 20));
  }

  @Test
  void rescheduleStay_calculates15PercentRoundedAndAccumulatesAcrossTwoReschedules() {
    Stay lu = makeStay(15L, "Lu", KennelType.SMALL, LocalDate.of(2026, 12, 21), 400000, StayStatus.BOOKED, 0, 0);
    List<RescheduleHistory> historyStore = new ArrayList<>();
    when(stayRepository.findById(15L)).thenReturn(Optional.of(lu));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(any(), any(), any())).thenReturn(1L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    wireHistoryStore(historyStore);

    RescheduleStayResponse first = stayService.rescheduleStay(15L, req("2026-12-22"));
    assertThat(first.getFee()).isEqualTo(60000);
    assertThat(first.getStay().getRescheduleCount()).isEqualTo(1);
    assertThat(first.getStay().getTotalFee()).isEqualTo(60000);

    RescheduleStayResponse second = stayService.rescheduleStay(15L, req("2026-12-25"));
    assertThat(second.getFee()).isEqualTo(60000);
    assertThat(second.getStay().getRescheduleCount()).isEqualTo(2);
    assertThat(second.getStay().getTotalFee()).isEqualTo(120000);
    assertThat(second.getHistory()).hasSize(2);
    assertThat(second.getHistory().get(0).getNoticeDays()).isEqualTo(1);
    assertThat(second.getHistory().get(1).getNoticeDays()).isEqualTo(2);
    assertThat(second.getHistory().get(0).getId()).isLessThan(second.getHistory().get(1).getId());

    // Half-up rounding check for odd price (1003 * 15% = 150.45 -> 150; 1005 * 15% = 150.75 -> 151)
    Stay oddDown15 = makeStay(89L, "OddDown15", KennelType.SMALL, LocalDate.of(2026, 12, 21), 1003, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findById(89L)).thenReturn(Optional.of(oddDown15));
    assertThat(stayService.rescheduleStay(89L, req("2026-12-25")).getFee()).isEqualTo(150);

    Stay odd15 = makeStay(90L, "Odd15", KennelType.SMALL, LocalDate.of(2026, 12, 21), 1005, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findById(90L)).thenReturn(Optional.of(odd15));
    assertThat(stayService.rescheduleStay(90L, req("2026-12-25")).getFee()).isEqualTo(151);
  }

  @Test
  void rescheduleStay_calculates30PercentFeeWhenNoticeDaysIsZero() {
    Stay lucky = makeStay(3L, "Lucky", KennelType.LARGE, LocalDate.of(2026, 12, 20), 500000, StayStatus.BOOKED, 0, 0);
    List<RescheduleHistory> historyStore = new ArrayList<>();
    when(stayRepository.findById(3L)).thenReturn(Optional.of(lucky));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        LocalDate.of(2026, 12, 27), KennelType.LARGE, StayStatus.BOOKED)).thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    wireHistoryStore(historyStore);

    RescheduleStayResponse response = stayService.rescheduleStay(3L, req("2026-12-27"));

    assertThat(response.getFee()).isEqualTo(150000);
    assertThat(response.getStay().getTotalFee()).isEqualTo(150000);
    assertThat(response.getHistory().get(0).getNoticeDays()).isZero();

    Stay odd30 = makeStay(91L, "Odd30", KennelType.SMALL, LocalDate.of(2026, 12, 20), 1005, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findById(91L)).thenReturn(Optional.of(odd30));
    assertThat(stayService.rescheduleStay(91L, req("2026-12-27")).getFee()).isEqualTo(302);

    Stay oddDown30 = makeStay(92L, "OddDown30", KennelType.SMALL, LocalDate.of(2026, 12, 20), 1001, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findById(92L)).thenReturn(Optional.of(oddDown30));
    assertThat(stayService.rescheduleStay(92L, req("2026-12-27")).getFee()).isEqualTo(300);
  }

  @Test
  void rescheduleStay_rejectsInvalidDatesWith400() {
    Stay milo = makeStay(1L, "Milo", KennelType.SMALL, LocalDate.of(2026, 12, 25), 400000, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findById(1L)).thenReturn(Optional.of(milo));

    assertThatThrownBy(() -> stayService.rescheduleStay(1L, null))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(() -> stayService.rescheduleStay(1L, req(null)))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(() -> stayService.rescheduleStay(1L, req("2026-02-31")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(() -> stayService.rescheduleStay(1L, req("2026-12-19")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(() -> stayService.rescheduleStay(1L, req("2026-12-25")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
  }

  @Test
  void rescheduleStay_rejectsNonBookedMaxCountPastDateAndFullCapacityWith409() {
    Stay kiki = makeStay(4L, "Kiki", KennelType.SMALL, LocalDate.of(2026, 12, 28), 200000, StayStatus.CANCELLED, 0, 0);
    Stay max = makeStay(5L, "Max", KennelType.LARGE, LocalDate.of(2026, 12, 25), 500000, StayStatus.COMPLETED, 0, 0);
    Stay tom = makeStay(10L, "Tom", KennelType.SMALL, LocalDate.of(2026, 12, 24), 400000, StayStatus.BOOKED, 2, 60000);
    Stay gau = makeStay(12L, "Gau", KennelType.LARGE, LocalDate.of(2026, 12, 18), 750000, StayStatus.BOOKED, 0, 0);
    Stay milo = makeStay(1L, "Milo", KennelType.SMALL, LocalDate.of(2026, 12, 25), 400000, StayStatus.BOOKED, 0, 0);

    when(stayRepository.findById(4L)).thenReturn(Optional.of(kiki));
    when(stayRepository.findById(5L)).thenReturn(Optional.of(max));
    when(stayRepository.findById(10L)).thenReturn(Optional.of(tom));
    when(stayRepository.findById(12L)).thenReturn(Optional.of(gau));
    when(stayRepository.findById(1L)).thenReturn(Optional.of(milo));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        LocalDate.of(2026, 12, 26), KennelType.SMALL, StayStatus.BOOKED)).thenReturn(4L);

    // Even when sending same checkInDate, status/max-count/past-date 409 takes precedence over same-date 400
    assertThatThrownBy(() -> stayService.rescheduleStay(4L, req("2026-12-28")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    assertThatThrownBy(() -> stayService.rescheduleStay(5L, req("2026-12-29")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    assertThatThrownBy(() -> stayService.rescheduleStay(10L, req("2026-12-24")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    assertThatThrownBy(() -> stayService.rescheduleStay(12L, req("2026-12-29")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    assertThatThrownBy(() -> stayService.rescheduleStay(1L, req("2026-12-26")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

    // SMALL full (4/4) on 2026-12-26 must NOT block LARGE stays on 2026-12-26
    Stay lucky = makeStay(3L, "Lucky", KennelType.LARGE, LocalDate.of(2026, 12, 20), 500000, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findById(3L)).thenReturn(Optional.of(lucky));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        LocalDate.of(2026, 12, 26), KennelType.LARGE, StayStatus.BOOKED)).thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    wireHistoryStore(new ArrayList<>());

    RescheduleStayResponse largeRes = stayService.rescheduleStay(3L, req("2026-12-26"));
    assertThat(largeRes.getStay().getCheckInDate()).isEqualTo(LocalDate.of(2026, 12, 26));
    assertThat(largeRes.getFee()).isEqualTo(150000);
  }

  @Test
  void rescheduleStay_andGetStayHistory_throw404WhenStayMissingAndReturnOrderedHistory() {
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> stayService.rescheduleStay(999L, req("2026-12-25")))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    assertThatThrownBy(() -> stayService.getStayHistory(999L))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

    Stay lu = makeStay(15L, "Lu", KennelType.SMALL, LocalDate.of(2026, 12, 25), 400000, StayStatus.BOOKED, 1, 60000);
    RescheduleHistory h1 = new RescheduleHistory();
    h1.setId(1L);
    h1.setStay(lu);
    h1.setOldCheckInDate(LocalDate.of(2026, 12, 21));
    h1.setNewCheckInDate(LocalDate.of(2026, 12, 25));
    h1.setNoticeDays(1);
    h1.setFee(60000);
    h1.setRescheduledDate(LocalDate.of(2026, 12, 20));
    when(stayRepository.findById(15L)).thenReturn(Optional.of(lu));
    when(rescheduleHistoryRepository.findByStayIdOrderByIdAsc(15L)).thenReturn(List.of(h1));

    StayHistoryResponse historyRes = stayService.getStayHistory(15L);
    assertThat(historyRes.getStay().getId()).isEqualTo(15L);
    assertThat(historyRes.getHistory()).hasSize(1);
    assertThat(historyRes.getHistory().get(0).getFee()).isEqualTo(60000);
  }
}
