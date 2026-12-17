package com.pawcare.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.dto.RescheduleHistoryResponse;
import com.pawcare.dto.RescheduleStayResponse;
import com.pawcare.dto.StayHistoryResponse;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.service.StayService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StayController.class)
class StayControllerRescheduleTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private StayService stayService;

  private Stay makeStay(Long id) {
    Stay stay = new Stay();
    stay.setId(id);
    stay.setPetName("Lu");
    stay.setOwnerName("Phan Ngoc Han");
    stay.setKennelType(KennelType.SMALL);
    stay.setCheckInDate(LocalDate.of(2026, 12, 25));
    stay.setNights(2);
    stay.setTotalPrice(400000);
    stay.setStatus(StayStatus.BOOKED);
    stay.setRescheduleCount(1);
    stay.setTotalFee(60000);
    return stay;
  }

  @Test
  void rescheduleStay_returns200WithStayFeeAndHistory() throws Exception {
    Stay stay = makeStay(15L);
    RescheduleHistoryResponse item = new RescheduleHistoryResponse(
        1L, 15L, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 25),
        1, 60000, LocalDate.of(2026, 12, 20));
    when(stayService.rescheduleStay(eq(15L), any()))
        .thenReturn(new RescheduleStayResponse(stay, 60000, List.of(item)));

    mockMvc.perform(post("/api/stays/15/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newCheckInDate\":\"2026-12-25\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.id").value(15))
        .andExpect(jsonPath("$.fee").value(60000))
        .andExpect(jsonPath("$.history[0].noticeDays").value(1));
  }

  @Test
  void rescheduleStay_andHistory_returnExpectedErrorCodes() throws Exception {
    when(stayService.rescheduleStay(eq(1L), any()))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "newCheckInDate is not a valid calendar date"));
    when(stayService.rescheduleStay(eq(10L), any()))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit (2) reached"));
    when(stayService.rescheduleStay(eq(999L), any()))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    when(stayService.getStayHistory(999L))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));

    mockMvc.perform(post("/api/stays/1/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newCheckInDate\":\"2026-02-31\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newCheckInDate\":\"2026-12-29\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/999/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newCheckInDate\":\"2026-12-29\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/abc/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newCheckInDate\":\"2026-12-29\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(get("/api/stays/999/history"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(get("/api/stays/abc/history"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void getStayHistory_returns200WithStayAndHistory() throws Exception {
    Stay stay = makeStay(15L);
    when(stayService.getStayHistory(15L))
        .thenReturn(new StayHistoryResponse(stay, List.of()));

    mockMvc.perform(get("/api/stays/15/history"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.id").value(15))
        .andExpect(jsonPath("$.history").isArray());
  }

  @Test
  void rescheduleStay_returns400OnMalformedOrMissingJsonBody() throws Exception {
    mockMvc.perform(post("/api/stays/15/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{bad"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid JSON payload"));

    mockMvc.perform(post("/api/stays/15/reschedule")
            .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid JSON payload"));
  }
}
