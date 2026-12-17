package com.pawcare.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pawcare.model.KennelType;
import com.pawcare.model.RescheduleHistory;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class RescheduleHistoryResponseTest {
  @Test
  void fromEntity_copiesAllFieldsAndFlattensStayId() {
    Stay stay = new Stay();
    stay.setId(15L);

    RescheduleHistory entity = new RescheduleHistory();
    entity.setId(7L);
    entity.setStay(stay);
    entity.setOldCheckInDate(LocalDate.of(2026, 12, 21));
    entity.setNewCheckInDate(LocalDate.of(2026, 12, 25));
    entity.setNoticeDays(1);
    entity.setFee(60000);
    entity.setRescheduledDate(LocalDate.of(2026, 12, 20));

    RescheduleHistoryResponse dto = RescheduleHistoryResponse.fromEntity(entity);
    assertThat(dto.getId()).isEqualTo(7L);
    assertThat(dto.getStayId()).isEqualTo(15L);
    assertThat(dto.getOldCheckInDate()).isEqualTo(LocalDate.of(2026, 12, 21));
    assertThat(dto.getNewCheckInDate()).isEqualTo(LocalDate.of(2026, 12, 25));
    assertThat(dto.getNoticeDays()).isEqualTo(1);
    assertThat(dto.getFee()).isEqualTo(60000);
    assertThat(dto.getRescheduledDate()).isEqualTo(LocalDate.of(2026, 12, 20));
  }

  @Test
  void rescheduleStayResponse_serializesStayFeeAndHistoryWithoutNestedStayProxy() throws Exception {
    Stay stay = new Stay();
    stay.setId(15L);
    stay.setPetName("Lu");
    stay.setOwnerName("Phan Ngoc Han");
    stay.setKennelType(KennelType.SMALL);
    stay.setCheckInDate(LocalDate.of(2026, 12, 25));
    stay.setNights(2);
    stay.setTotalPrice(400000);
    stay.setStatus(StayStatus.BOOKED);
    stay.setRescheduleCount(1);
    stay.setTotalFee(60000);

    RescheduleHistory entity = new RescheduleHistory();
    entity.setId(1L);
    entity.setStay(stay);
    entity.setOldCheckInDate(LocalDate.of(2026, 12, 21));
    entity.setNewCheckInDate(LocalDate.of(2026, 12, 25));
    entity.setNoticeDays(1);
    entity.setFee(60000);
    entity.setRescheduledDate(LocalDate.of(2026, 12, 20));

    RescheduleStayResponse response = new RescheduleStayResponse(
        stay, 60000, List.of(RescheduleHistoryResponse.fromEntity(entity)));

    ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    JsonNode json = mapper.readTree(mapper.writeValueAsString(response));

    assertThat(json.get("stay").get("id").asLong()).isEqualTo(15L);
    assertThat(json.get("fee").asInt()).isEqualTo(60000);
    assertThat(json.get("history").get(0).get("stayId").asLong()).isEqualTo(15L);
    assertThat(json.get("history").get(0).has("stay")).isFalse();
  }
}
