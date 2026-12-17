package com.pawcare.controller;

import com.pawcare.dto.DailyReportResponse;
import com.pawcare.service.StayService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
  private final StayService stayService;

  public ReportController(StayService stayService) {
    this.stayService = stayService;
  }

  @GetMapping("/daily")
  public ResponseEntity<DailyReportResponse> getDailyReport(
      @RequestParam(required = false) String date) {
    return ResponseEntity.ok(stayService.getDailyReport(date));
  }
}
