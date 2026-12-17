package com.pawcare.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pawcare.dto.CreateStayRequest;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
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
class StayServiceCancelTest {
  @Mock
  private StayRepository stayRepository;

  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, "2026-12-20");
  }

  private Stay makeStay(Long id, String petName, StayStatus status, int totalPrice, int rescheduleCount, int totalFee) {
    Stay stay = new Stay();
    stay.setId(id);
    stay.setPetName(petName);
    stay.setOwnerName("Owner " + id);
    stay.setKennelType(KennelType.SMALL);
    stay.setCheckInDate(LocalDate.of(2026, 12, 24));
    stay.setNights(2);
    stay.setTotalPrice(totalPrice);
    stay.setStatus(status);
    stay.setRescheduleCount(rescheduleCount);
    stay.setTotalFee(totalFee);
    stay.setDiscount(status == StayStatus.COMPLETED ? 40000 : 0);
    stay.setFinalAmount(status == StayStatus.COMPLETED ? 420000 : 0);
    stay.setCompletedDate(status == StayStatus.COMPLETED ? LocalDate.of(2026, 12, 19) : null);
    return stay;
  }

  @Test
  void cancelStay_updatesBookedStayToCancelledWithoutDeletingOrChangingPricing() {
    Stay tom = makeStay(10L, "Tom", StayStatus.BOOKED, 400000, 2, 60000);
    when(stayRepository.findById(10L)).thenReturn(Optional.of(tom));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay result = stayService.cancelStay(10L);

    assertThat(result.getStatus()).isEqualTo(StayStatus.CANCELLED);
    assertThat(result.getTotalPrice()).isEqualTo(400000);
    assertThat(result.getRescheduleCount()).isEqualTo(2);
    assertThat(result.getTotalFee()).isEqualTo(60000);
    assertThat(result.getDiscount()).isZero();
    assertThat(result.getFinalAmount()).isZero();
    assertThat(result.getCompletedDate()).isNull();
    verify(stayRepository).save(tom);
    verify(stayRepository, never()).delete(any());
    verify(stayRepository, never()).deleteById(any());
  }

  @Test
  void cancelStay_throwsConflictForCancelledOrCompletedAndNotFoundForMissing() {
    Stay kiki = makeStay(4L, "Kiki", StayStatus.CANCELLED, 200000, 0, 0);
    Stay max = makeStay(5L, "Max", StayStatus.COMPLETED, 500000, 0, 0);
    when(stayRepository.findById(4L)).thenReturn(Optional.of(kiki));
    when(stayRepository.findById(5L)).thenReturn(Optional.of(max));
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> stayService.cancelStay(4L))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

    assertThatThrownBy(() -> stayService.cancelStay(5L))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

    assertThatThrownBy(() -> stayService.cancelStay(999L))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
  }

  @Test
  void cancelStay_freesKennelCapacityForSubsequentCreateStay() {
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        LocalDate.of(2026, 12, 26), KennelType.SMALL, StayStatus.BOOKED)).thenReturn(3L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    CreateStayRequest request = new CreateStayRequest();
    request.setPetName("Bim");
    request.setOwnerName("Tran Van A");
    request.setKennelType("SMALL");
    request.setCheckInDate("2026-12-26");
    request.setNights(1);

    Stay created = stayService.createStay(request);
    assertThat(created.getStatus()).isEqualTo(StayStatus.BOOKED);
    assertThat(created.getTotalPrice()).isEqualTo(200000);
  }
}
