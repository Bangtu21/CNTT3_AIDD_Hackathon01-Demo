package com.pawcare.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.service.StayService;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StayController.class)
class StayControllerCompleteTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private StayService stayService;

  @Test
  void completeStay_returns200WithAndWithoutRequestBody() throws Exception {
    Stay rex = new Stay();
    rex.setId(14L);
    rex.setPetName("Rex");
    rex.setOwnerName("Cao Minh Tri");
    rex.setKennelType(KennelType.LARGE);
    rex.setCheckInDate(LocalDate.of(2026, 12, 16));
    rex.setNights(5);
    rex.setTotalPrice(1250000);
    rex.setStatus(StayStatus.COMPLETED);
    rex.setDiscount(100000);
    rex.setFinalAmount(1150000);
    rex.setCompletedDate(LocalDate.of(2026, 12, 20));

    Stay lucky = new Stay();
    lucky.setId(3L);
    lucky.setPetName("Lucky");
    lucky.setOwnerName("Le Thu Ha");
    lucky.setKennelType(KennelType.LARGE);
    lucky.setCheckInDate(LocalDate.of(2026, 12, 20));
    lucky.setNights(2);
    lucky.setTotalPrice(500000);
    lucky.setStatus(StayStatus.COMPLETED);
    lucky.setDiscount(0);
    lucky.setFinalAmount(500000);
    lucky.setCompletedDate(LocalDate.of(2026, 12, 20));

    when(stayService.completeStay(eq(14L), any())).thenReturn(rex);
    when(stayService.completeStay(eq(3L), isNull())).thenReturn(lucky);

    mockMvc.perform(post("/api/stays/14/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"loyaltyCode\":\"PAW10\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.status").value("COMPLETED"))
        .andExpect(jsonPath("$.stay.discount").value(100000))
        .andExpect(jsonPath("$.stay.finalAmount").value(1150000));

    mockMvc.perform(post("/api/stays/3/complete"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.id").value(3))
        .andExpect(jsonPath("$.stay.discount").value(0));

    verify(stayService).completeStay(eq(3L), isNull());
  }

  @Test
  void completeStay_returnsExpectedErrorResponses() throws Exception {
    when(stayService.completeStay(eq(13L), any()))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "PAW10 requires at least 2 nights"));
    when(stayService.completeStay(eq(1L), any()))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Cannot complete a stay before its check-in date"));
    when(stayService.completeStay(eq(999L), any()))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));

    mockMvc.perform(post("/api/stays/13/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"loyaltyCode\":\"PAW10\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/1/complete"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/999/complete"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/abc/complete"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/3/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{bad"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid JSON payload"));
  }
}
