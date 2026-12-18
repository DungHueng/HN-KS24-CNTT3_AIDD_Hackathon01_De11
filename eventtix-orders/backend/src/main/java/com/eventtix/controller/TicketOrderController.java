package com.eventtix.controller;

import com.eventtix.dto.AddTicketsRequest;
import com.eventtix.dto.CreateOrderRequest;
import com.eventtix.dto.PayOrderRequest;
import com.eventtix.model.TicketOrder;
import com.eventtix.service.TicketOrderService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class TicketOrderController {
  private final TicketOrderService orderService;

  public TicketOrderController(TicketOrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping
  public Map<String, Object> listOrders(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String ticketType,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return orderService.listOrders(status, ticketType, page, size);
  }

  @PostMapping
  public ResponseEntity<Map<String, TicketOrder>> createOrder(@RequestBody CreateOrderRequest request) {
    TicketOrder created = orderService.createOrder(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("order", created));
  }

  @PostMapping("/{id}/cancel")
  public Map<String, TicketOrder> cancelOrder(@PathVariable Long id) {
    return Map.of("order", orderService.cancelOrder(id));
  }

  @PostMapping("/{orderId}/add-tickets")
  public Map<String, Object> addTickets(
      @PathVariable Long orderId,
      @RequestBody(required = false) AddTicketsRequest request) {
    return orderService.addTickets(orderId, request);
  }

  @GetMapping("/{orderId}/ticket-addition-history")
  public Map<String, Object> getTicketAdditionHistory(@PathVariable Long orderId) {
    return orderService.getTicketAdditionHistory(orderId);
  }

  @PostMapping("/{orderId}/pay")
  public Map<String, Object> payOrder(
      @PathVariable Long orderId,
      @RequestBody(required = false) PayOrderRequest request) {
    return orderService.payOrder(orderId, request);
  }
}
