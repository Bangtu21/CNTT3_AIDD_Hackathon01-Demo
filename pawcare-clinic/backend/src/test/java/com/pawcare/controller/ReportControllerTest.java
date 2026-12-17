package com.pawcare.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.dto.DailyReportResponse;
import com.pawcare.exception.ApiException;
import com.pawcare.service.StayService;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReportController.class)
class ReportControllerTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private StayService stayService;

  @Test
  void getDailyReport_returns200WithCapacityAndRevenueJson() throws Exception {
    DailyReportResponse report = new DailyReportResponse(
        LocalDate.of(2026, 12, 19),
        new DailyReportResponse.CapacityReport(
            4,
            new DailyReportResponse.KennelCapacityReport(1, 3),
            new DailyReportResponse.KennelCapacityReport(1, 3)),
        new DailyReportResponse.RevenueReport(2, 650000L, 60000L, 40000L, 670000L));

    when(stayService.getDailyReport("2026-12-19")).thenReturn(report);

    mockMvc.perform(get("/api/reports/daily").param("date", "2026-12-19"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.date").value("2026-12-19"))
        .andExpect(jsonPath("$.capacity.maxPerType").value(4))
        .andExpect(jsonPath("$.capacity.small.booked").value(1))
        .andExpect(jsonPath("$.capacity.small.available").value(3))
        .andExpect(jsonPath("$.capacity.large.booked").value(1))
        .andExpect(jsonPath("$.capacity.large.available").value(3))
        .andExpect(jsonPath("$.revenue.completedCount").value(2))
        .andExpect(jsonPath("$.revenue.totalPrice").value(650000))
        .andExpect(jsonPath("$.revenue.totalFee").value(60000))
        .andExpect(jsonPath("$.revenue.totalDiscount").value(40000))
        .andExpect(jsonPath("$.revenue.totalFinalAmount").value(670000));
  }

  @Test
  void getDailyReport_returns400JsonErrorWhenDateMissingBlankOrInvalid() throws Exception {
    when(stayService.getDailyReport(null))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "date must be a valid YYYY-MM-DD date"));
    when(stayService.getDailyReport(""))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "date must be a valid YYYY-MM-DD date"));
    when(stayService.getDailyReport("2026-02-31"))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "date is not a valid calendar date"));

    mockMvc.perform(get("/api/reports/daily"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(get("/api/reports/daily").param("date", ""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(get("/api/reports/daily").param("date", "2026-02-31"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }
}
