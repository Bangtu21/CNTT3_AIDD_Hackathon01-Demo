package com.pawcare.controller;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleStayRequest;
import com.pawcare.dto.RescheduleStayResponse;
import com.pawcare.dto.StayHistoryResponse;
import com.pawcare.model.Stay;
import com.pawcare.service.StayService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/stays")
public class StayController {
  private final StayService stayService;

  public StayController(StayService stayService) {
    this.stayService = stayService;
  }

  @GetMapping
  public Map<String, List<Stay>> listStays(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String petName) {
    return Map.of("stays", stayService.listStays(status, petName));
  }

  @PostMapping
  public ResponseEntity<Map<String, Stay>> createStay(@RequestBody CreateStayRequest request) {
    Stay created = stayService.createStay(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("stay", created));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<Map<String, Stay>> cancelStay(@PathVariable Long id) {
    Stay cancelled = stayService.cancelStay(id);
    return ResponseEntity.ok(Map.of("stay", cancelled));
  }

  @PostMapping("/{id}/reschedule")
  public ResponseEntity<RescheduleStayResponse> rescheduleStay(
      @PathVariable Long id, @RequestBody RescheduleStayRequest request) {
    return ResponseEntity.ok(stayService.rescheduleStay(id, request));
  }

  @GetMapping("/{id}/history")
  public ResponseEntity<StayHistoryResponse> getStayHistory(@PathVariable Long id) {
    return ResponseEntity.ok(stayService.getStayHistory(id));
  }

  @PostMapping("/{id}/complete")
  public ResponseEntity<Map<String, Stay>> completeStay(
      @PathVariable Long id, @RequestBody(required = false) CompleteStayRequest request) {
    return ResponseEntity.ok(Map.of("stay", stayService.completeStay(id, request)));
  }
}
