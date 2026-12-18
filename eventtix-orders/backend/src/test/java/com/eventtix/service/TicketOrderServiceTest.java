package com.eventtix.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.eventtix.config.SystemDateProvider;
import com.eventtix.dto.CreateOrderRequest;
import com.eventtix.exception.ApiException;
import com.eventtix.model.Event;
import com.eventtix.model.OrderStatus;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import com.eventtix.repository.EventRepository;
import com.eventtix.repository.TicketOrderRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class TicketOrderServiceTest {
  @Mock
  private TicketOrderRepository orderRepository;

  @Mock
  private EventRepository eventRepository;

  private TicketOrderService service;

  @BeforeEach
  void setUp() {
    SystemDateProvider dateProvider = new SystemDateProvider("2026-12-19");
    service = new TicketOrderService(orderRepository, eventRepository, dateProvider);
  }

  private Event sampleEvent(Long id, LocalDate eventDate, int stdCap, int vipCap) {
    Event event = new Event();
    event.setId(id);
    event.setName("Test Event");
    event.setEventDate(eventDate);
    event.setStartTime("19:00");
    event.setStandardPrice(300_000);
    event.setVipPrice(700_000);
    event.setStandardCapacity(stdCap);
    event.setVipCapacity(vipCap);
    return event;
  }

  private TicketOrder sampleOrder(Long id, Event event, TicketType type, OrderStatus status, int qty) {
    TicketOrder order = new TicketOrder();
    order.setId(id);
    order.setEvent(event);
    order.setCustomerName("Customer " + id);
    order.setTicketType(type);
    order.setQuantity(qty);
    order.setTicketAmount(qty * event.priceFor(type));
    order.setStatus(status);
    return order;
  }

  @Test
  void listOrders_computesCeilingTotalPagesAndReturnsLastPartialPage() {
    TicketOrder o21 = sampleOrder(21L, sampleEvent(1L, LocalDate.of(2026, 12, 25), 20, 6), TicketType.STANDARD, OrderStatus.PENDING, 1);
    TicketOrder o22 = sampleOrder(22L, sampleEvent(1L, LocalDate.of(2026, 12, 25), 20, 6), TicketType.VIP, OrderStatus.PAID, 1);

    when(orderRepository.countFiltered(null, null)).thenReturn(22L);
    when(orderRepository.findFiltered(null, null, PageRequest.of(4, 5)))
        .thenReturn(new PageImpl<>(List.of(o21, o22)));

    Map<String, Object> result = service.listOrders(null, null, "5", "5");

    assertEquals(5L, result.get("page"));
    assertEquals(5, result.get("size"));
    assertEquals(22L, result.get("totalItems"));
    assertEquals(5L, result.get("totalPages"));
    assertEquals(List.of(o21, o22), result.get("orders"));
  }

  @Test
  void listOrders_pageBeyondTotalPages_returnsEmptyList() {
    when(orderRepository.countFiltered(OrderStatus.PENDING, TicketType.VIP)).thenReturn(3L);

    Map<String, Object> result = service.listOrders("PENDING", "VIP", "4", "5");

    assertEquals(4L, result.get("page"));
    assertEquals(3L, result.get("totalItems"));
    assertEquals(1L, result.get("totalPages"));
    assertEquals(List.of(), result.get("orders"));
    verify(orderRepository, never()).findFiltered(any(), any(), any());
  }

  @Test
  void listOrders_zeroTotalItems_returnsZeroPagesAndEmptyList() {
    when(orderRepository.countFiltered(OrderStatus.CANCELLED, TicketType.VIP)).thenReturn(0L);

    Map<String, Object> result = service.listOrders("CANCELLED", "VIP", "1", "10");

    assertEquals(0L, result.get("totalItems"));
    assertEquals(0L, result.get("totalPages"));
    assertEquals(List.of(), result.get("orders"));
  }

  @Test
  void listOrders_invalidPagingOrFilter_throwsBadRequest() {
    ApiException pageZero = assertThrows(ApiException.class, () -> service.listOrders(null, null, "0", "10"));
    assertEquals(HttpStatus.BAD_REQUEST, pageZero.getStatus());

    ApiException pageFloat = assertThrows(ApiException.class, () -> service.listOrders(null, null, "1.5", "10"));
    assertEquals(HttpStatus.BAD_REQUEST, pageFloat.getStatus());

    ApiException sizeZero = assertThrows(ApiException.class, () -> service.listOrders(null, null, "1", "0"));
    assertEquals(HttpStatus.BAD_REQUEST, sizeZero.getStatus());

    ApiException sizeOver = assertThrows(ApiException.class, () -> service.listOrders(null, null, "1", "51"));
    assertEquals(HttpStatus.BAD_REQUEST, sizeOver.getStatus());

    ApiException badType = assertThrows(ApiException.class, () -> service.listOrders(null, "GOLD", "1", "10"));
    assertEquals(HttpStatus.BAD_REQUEST, badType.getStatus());

    ApiException badStatus = assertThrows(ApiException.class, () -> service.listOrders("DONE", null, "1", "10"));
    assertEquals(HttpStatus.BAD_REQUEST, badStatus.getStatus());
  }

  @Test
  void cancelOrder_pendingExactlyThreeDaysBefore_succeedsWithoutDeleting() {
    Event event = sampleEvent(1L, LocalDate.of(2026, 12, 22), 20, 6);
    TicketOrder order = sampleOrder(1L, event, TicketType.STANDARD, OrderStatus.PENDING, 4);

    when(orderRepository.findEventIdById(1L)).thenReturn(Optional.of(1L));
    when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
    when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
    when(orderRepository.save(any(TicketOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    TicketOrder cancelled = service.cancelOrder(1L);

    assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());
    verify(orderRepository, never()).delete(any());
    verify(orderRepository, never()).deleteById(any());
  }

  @Test
  void cancelOrder_lessThanThreeDaysBefore_throwsConflict() {
    Event event = sampleEvent(4L, LocalDate.of(2026, 12, 21), 12, 4);
    TicketOrder order = sampleOrder(5L, event, TicketType.STANDARD, OrderStatus.PENDING, 3);

    when(orderRepository.findEventIdById(5L)).thenReturn(Optional.of(4L));
    when(eventRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(event));
    when(orderRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(order));

    ApiException ex = assertThrows(ApiException.class, () -> service.cancelOrder(5L));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void cancelOrder_paidOrCancelled_throwsConflict() {
    Event event = sampleEvent(2L, LocalDate.of(2026, 12, 26), 15, 5);
    TicketOrder paidOrder = sampleOrder(3L, event, TicketType.STANDARD, OrderStatus.PAID, 2);

    when(orderRepository.findEventIdById(3L)).thenReturn(Optional.of(2L));
    when(eventRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(event));
    when(orderRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(paidOrder));

    ApiException ex = assertThrows(ApiException.class, () -> service.cancelOrder(3L));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void cancelOrder_notFound_throwsNotFound() {
    when(orderRepository.findEventIdById(999L)).thenReturn(Optional.empty());

    ApiException ex = assertThrows(ApiException.class, () -> service.cancelOrder(999L));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void createOrder_exceedingCapacity_throwsConflict() {
    Event event = sampleEvent(1L, LocalDate.of(2026, 12, 22), 20, 6);
    CreateOrderRequest req = new CreateOrderRequest();
    req.setEventId(1L);
    req.setCustomerName("Tester");
    req.setTicketType("VIP");
    req.setQuantity(5);

    when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
    when(orderRepository.sumQuantityByEventIdAndTicketTypeAndStatusIn(eq(1L), eq(TicketType.VIP), any()))
        .thenReturn(2);

    ApiException ex = assertThrows(ApiException.class, () -> service.createOrder(req));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }
}
