package com.pawcare.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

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
class StayServiceFilterTest {
  @Mock
  private StayRepository stayRepository;

  @Mock
  private RescheduleHistoryRepository rescheduleHistoryRepository;

  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, rescheduleHistoryRepository, "2026-12-20");
  }

  private Stay makeStay(Long id, String petName, StayStatus status) {
    Stay stay = new Stay();
    stay.setId(id);
    stay.setPetName(petName);
    stay.setOwnerName("Owner " + id);
    stay.setKennelType(KennelType.SMALL);
    stay.setCheckInDate(LocalDate.of(2026, 12, 25));
    stay.setNights(2);
    stay.setTotalPrice(400000);
    stay.setStatus(status);
    stay.setRescheduleCount(0);
    stay.setTotalFee(0);
    stay.setDiscount(0);
    stay.setFinalAmount(status == StayStatus.COMPLETED ? 400000 : 0);
    stay.setCompletedDate(status == StayStatus.COMPLETED ? LocalDate.of(2026, 12, 19) : null);
    return stay;
  }

  @Test
  void listStays_trimsAndIgnoresCaseForPetName() {
    Stay milo = makeStay(1L, "Milo", StayStatus.BOOKED);
    Stay nhim = makeStay(20L, "Nhim", StayStatus.BOOKED);
    when(stayRepository.findAllByOrderByIdAsc()).thenReturn(List.of(milo, nhim));

    List<Stay> exactTrimmed = stayService.listStays(null, "  milo  ");
    assertThat(exactTrimmed).extracting(Stay::getId).containsExactly(1L);

    List<Stay> partialUpper = stayService.listStays(null, "MI");
    assertThat(partialUpper).extracting(Stay::getId).containsExactly(1L);
  }

  @Test
  void listStays_combinesStatusAndPetNameWithAndSemantics() {
    Stay milo = makeStay(1L, "Milo", StayStatus.BOOKED);
    Stay mochi = makeStay(18L, "Mochi", StayStatus.COMPLETED);
    when(stayRepository.findAllByOrderByIdAsc()).thenReturn(List.of(milo, mochi));

    List<Stay> result = stayService.listStays("BOOKED", "m");
    assertThat(result).extracting(Stay::getId).containsExactly(1L);
  }

  @Test
  void listStays_treatsWhitespaceFiltersAsUnfilteredAndMatchesWildcardsLiterally() {
    Stay milo = makeStay(1L, "Milo", StayStatus.BOOKED);
    Stay mochi = makeStay(18L, "Mochi", StayStatus.COMPLETED);
    Stay wildcardPet = makeStay(23L, "100%_Pet", StayStatus.BOOKED);
    when(stayRepository.findAllByOrderByIdAsc()).thenReturn(List.of(milo, mochi, wildcardPet));

    assertThat(stayService.listStays("   ", "   "))
        .extracting(Stay::getId)
        .containsExactly(1L, 18L, 23L);
    assertThat(stayService.listStays(null, "%_"))
        .extracting(Stay::getPetName)
        .containsExactly("100%_Pet");
  }

  @Test
  void listStays_throwsBadRequestOnInvalidOrLowercaseStatus() {
    assertThatThrownBy(() -> stayService.listStays("UNKNOWN", null))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

    assertThatThrownBy(() -> stayService.listStays("booked", null))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
  }
}
