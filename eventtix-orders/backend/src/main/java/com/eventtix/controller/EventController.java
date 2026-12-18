package com.eventtix.controller;

import com.eventtix.model.Event;
import com.eventtix.service.TicketOrderService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
public class EventController {
  private final TicketOrderService orderService;

  public EventController(TicketOrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping
  public Map<String, List<Event>> listEvents() {
    return Map.of("events", orderService.listEvents());
  }
}
