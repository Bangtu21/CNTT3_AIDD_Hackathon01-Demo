package com.pawcare.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StayController.class)
class StayControllerFilterTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private StayService stayService;

  @Test
  void getStays_passesStatusAndPetNameToService() throws Exception {
    Stay milo = new Stay();
    milo.setId(1L);
    milo.setPetName("Milo");
    milo.setOwnerName("Nguyen Minh Anh");
    milo.setKennelType(KennelType.SMALL);
    milo.setCheckInDate(LocalDate.of(2026, 12, 25));
    milo.setNights(2);
    milo.setTotalPrice(400000);
    milo.setStatus(StayStatus.BOOKED);

    when(stayService.listStays("BOOKED", " milo ")).thenReturn(List.of(milo));

    mockMvc.perform(get("/api/stays").param("status", "BOOKED").param("petName", " milo "))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stays[0].id").value(1))
        .andExpect(jsonPath("$.stays[0].petName").value("Milo"));

    verify(stayService).listStays("BOOKED", " milo ");
  }

  @Test
  void getStays_returns400JsonErrorWhenStatusInvalid() throws Exception {
    when(stayService.listStays("UNKNOWN", null))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED, or COMPLETED"));

    mockMvc.perform(get("/api/stays").param("status", "UNKNOWN"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("status must be BOOKED, CANCELLED, or COMPLETED"));
  }
}
