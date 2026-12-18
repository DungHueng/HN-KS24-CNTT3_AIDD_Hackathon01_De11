package com.eventtix.controller;

import com.eventtix.service.TicketOrderService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
  private final TicketOrderService orderService;

  public ReportController(TicketOrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping("/sales")
  public Map<String, Object> getSalesReport(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return orderService.getSalesReport(from, to);
  }
}
