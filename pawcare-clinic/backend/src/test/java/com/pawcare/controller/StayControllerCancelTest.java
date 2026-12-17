package com.pawcare.controller;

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
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StayController.class)
class StayControllerCancelTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private StayService stayService;

  @Test
  void cancelStay_returns200WithUpdatedStay() throws Exception {
    Stay cancelled = new Stay();
    cancelled.setId(1L);
    cancelled.setPetName("Milo");
    cancelled.setOwnerName("Nguyen Minh Anh");
    cancelled.setKennelType(KennelType.SMALL);
    cancelled.setCheckInDate(LocalDate.of(2026, 12, 25));
    cancelled.setNights(2);
    cancelled.setTotalPrice(400000);
    cancelled.setStatus(StayStatus.CANCELLED);

    when(stayService.cancelStay(1L)).thenReturn(cancelled);

    mockMvc.perform(post("/api/stays/1/cancel"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.id").value(1))
        .andExpect(jsonPath("$.stay.status").value("CANCELLED"));
  }

  @Test
  void cancelStay_returns409And404And400OnErrors() throws Exception {
    when(stayService.cancelStay(4L))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled"));
    when(stayService.cancelStay(5L))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled"));
    when(stayService.cancelStay(999L))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));

    mockMvc.perform(post("/api/stays/4/cancel"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/5/cancel"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/999/cancel"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/stays/abc/cancel"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }
}
