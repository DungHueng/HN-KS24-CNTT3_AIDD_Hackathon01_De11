package com.eventtix.controller;

import com.eventtix.service.TicketOrderService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {
  private final TicketOrderService orderService;

  public HealthController(TicketOrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping("/health")
  public Map<String, Object> health() {
    return Map.of("ok", true, "today", orderService.getToday().toString());
  }
}
