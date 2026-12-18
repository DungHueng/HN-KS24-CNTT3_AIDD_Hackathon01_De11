package com.eventtix.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.eventtix.config.SystemDateProvider;
import com.eventtix.dto.AddTicketsRequest;
import com.eventtix.dto.CreateOrderRequest;
import com.eventtix.exception.ApiException;
import com.eventtix.model.Event;
import com.eventtix.model.OrderStatus;
import com.eventtix.model.OrderTicketAdditionHistory;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import com.eventtix.repository.EventRepository;
import com.eventtix.repository.OrderTicketAdditionHistoryRepository;
import com.eventtix.repository.TicketOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.DoubleNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
class TicketOrderServiceTest {
  @Mock
  private TicketOrderRepository orderRepository;

  @Mock
  private EventRepository eventRepository;

  @Mock
  private OrderTicketAdditionHistoryRepository additionHistoryRepository;

  private TicketOrderService service;
  private final ObjectMapper objectMapper = new ObjectMapper();

  @BeforeEach
  void setUp() {
    SystemDateProvider dateProvider = new SystemDateProvider("2026-12-19");
    service = new TicketOrderService(orderRepository, eventRepository, additionHistoryRepository, dateProvider);
  }

  private Event sampleEvent(Long id, LocalDate eventDate, int stdCap, int vipCap) {
    Event event = new Event();
    event.setId(id);
    event.setName("Test Event");
    event.setEventDate(eventDate);
    event.setStartTime("19:00");
    event.setStandardPrice(500_000);
    event.setVipPrice(1_200_000);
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

  private AddTicketsRequest addReq(int count) {
    AddTicketsRequest req = new AddTicketsRequest();
    req.setAddedTickets(IntNode.valueOf(count));
    return req;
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

  @Test
  void calculateAdditionFee_appliesFullPriceForFirstTwoAndFifteenPercentDiscountFromThird() {
    assertEquals(500_000, service.calculateAdditionFee(500_000, 1));
    assertEquals(1_000_000, service.calculateAdditionFee(500_000, 2));
    assertEquals(1_425_000, service.calculateAdditionFee(500_000, 3));
    assertEquals(1_850_000, service.calculateAdditionFee(500_000, 4));
    assertEquals(997_500, service.calculateAdditionFee(350_000, 3));
    // Non-multiple-of-100 price: floor(105 * 0.85) = floor(89.25) = 89 -> 2*105 + 2*89 = 388
    assertEquals(388, service.calculateAdditionFee(105, 4));
  }

  @Test
  void addTickets_validRequest_updatesOrderPreservesTicketAmountAndSavesHistory() {
    Event event = sampleEvent(5L, LocalDate.of(2026, 12, 31), 25, 6);
    TicketOrder order = sampleOrder(7L, event, TicketType.STANDARD, OrderStatus.PENDING, 6);

    when(orderRepository.findEventIdById(7L)).thenReturn(Optional.of(5L));
    when(eventRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(event));
    when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));
    when(orderRepository.sumQuantityByEventIdAndTicketTypeAndStatusIn(eq(5L), eq(TicketType.STANDARD), any()))
        .thenReturn(9);
    when(orderRepository.save(any(TicketOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(additionHistoryRepository.save(any(OrderTicketAdditionHistory.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(additionHistoryRepository.findByOrderIdOrderByIdAsc(7L))
        .thenAnswer(inv -> List.of());

    Map<String, Object> result = service.addTickets(7L, addReq(4));

    assertEquals(1_850_000, result.get("fee"));
    assertEquals(10, order.getQuantity());
    assertEquals(3_000_000, order.getTicketAmount());
    assertEquals(1_850_000, order.getAddedFee());
    assertEquals(1, order.getAddCount());
    assertEquals(OrderStatus.PENDING, order.getStatus());

    ArgumentCaptor<OrderTicketAdditionHistory> captor = ArgumentCaptor.forClass(OrderTicketAdditionHistory.class);
    verify(additionHistoryRepository).save(captor.capture());
    OrderTicketAdditionHistory savedHist = captor.getValue();
    assertEquals(6, savedHist.getPreviousQuantity());
    assertEquals(10, savedHist.getNewQuantity());
    assertEquals(4, savedHist.getAddedTickets());
    assertEquals(1_850_000, savedHist.getFee());
    assertEquals(LocalDate.of(2026, 12, 19), savedHist.getAddedDate());
  }

  @Test
  void addTickets_invalidAddedTickets_throwsBadRequest() {
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> service.addTickets(7L, null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> service.addTickets(7L, new AddTicketsRequest())).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> service.addTickets(7L, addReq(0))).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> service.addTickets(7L, addReq(-1))).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> service.addTickets(7L, addReq(7))).getStatus());

    AddTicketsRequest decimalReq = new AddTicketsRequest();
    decimalReq.setAddedTickets(DoubleNode.valueOf(1.5));
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> service.addTickets(7L, decimalReq)).getStatus());

    AddTicketsRequest stringReq = new AddTicketsRequest();
    stringReq.setAddedTickets(TextNode.valueOf("2"));
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> service.addTickets(7L, stringReq)).getStatus());

    verifyNoInteractions(orderRepository, eventRepository, additionHistoryRepository);
  }

  @Test
  void addTickets_rejectsNonPendingTodayPastMaxCountAndOverCapacity() {
    Event futureEvent = sampleEvent(5L, LocalDate.of(2026, 12, 31), 25, 6);
    Event todayEvent = sampleEvent(3L, LocalDate.of(2026, 12, 19), 30, 8);
    Event pastEvent = sampleEvent(6L, LocalDate.of(2026, 12, 17), 20, 5);

    when(orderRepository.findEventIdById(999L)).thenReturn(Optional.empty());
    assertEquals(HttpStatus.NOT_FOUND,
        assertThrows(ApiException.class, () -> service.addTickets(999L, addReq(1))).getStatus());

    TicketOrder paid = sampleOrder(3L, futureEvent, TicketType.STANDARD, OrderStatus.PAID, 2);
    when(orderRepository.findEventIdById(3L)).thenReturn(Optional.of(5L));
    when(eventRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(futureEvent));
    when(orderRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(paid));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> service.addTickets(3L, addReq(1))).getStatus());

    TicketOrder todayOrder = sampleOrder(13L, todayEvent, TicketType.VIP, OrderStatus.PENDING, 1);
    when(orderRepository.findEventIdById(13L)).thenReturn(Optional.of(3L));
    when(eventRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(todayEvent));
    when(orderRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(todayOrder));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> service.addTickets(13L, addReq(1))).getStatus());

    TicketOrder pastOrder = sampleOrder(11L, pastEvent, TicketType.STANDARD, OrderStatus.PENDING, 3);
    when(orderRepository.findEventIdById(11L)).thenReturn(Optional.of(6L));
    when(eventRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(pastEvent));
    when(orderRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(pastOrder));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> service.addTickets(11L, addReq(1))).getStatus());

    TicketOrder maxAdded = sampleOrder(9L, futureEvent, TicketType.STANDARD, OrderStatus.PENDING, 3);
    maxAdded.setAddCount(2);
    when(orderRepository.findEventIdById(9L)).thenReturn(Optional.of(5L));
    when(orderRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(maxAdded));
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> service.addTickets(9L, addReq(1))).getStatus());

    TicketOrder vipOrder = sampleOrder(8L, futureEvent, TicketType.VIP, OrderStatus.PENDING, 3);
    when(orderRepository.findEventIdById(8L)).thenReturn(Optional.of(5L));
    when(orderRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(vipOrder));
    when(orderRepository.sumQuantityByEventIdAndTicketTypeAndStatusIn(eq(5L), eq(TicketType.VIP), any()))
        .thenReturn(5);
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> service.addTickets(8L, addReq(2))).getStatus());
    assertEquals(3, vipOrder.getQuantity());
    assertEquals(0, vipOrder.getAddedFee());
    assertEquals(0, vipOrder.getAddCount());
    verify(additionHistoryRepository, never()).save(any());
  }

  @Test
  void addTickets_isTransactionalAndPropagatesHistorySaveFailureForRollback() throws NoSuchMethodException {
    assertNotNull(TicketOrderService.class
        .getMethod("addTickets", Long.class, AddTicketsRequest.class)
        .getAnnotation(Transactional.class));

    Event event = sampleEvent(5L, LocalDate.of(2026, 12, 31), 25, 6);
    TicketOrder order = sampleOrder(7L, event, TicketType.STANDARD, OrderStatus.PENDING, 6);

    when(orderRepository.findEventIdById(7L)).thenReturn(Optional.of(5L));
    when(eventRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(event));
    when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));
    when(orderRepository.sumQuantityByEventIdAndTicketTypeAndStatusIn(eq(5L), eq(TicketType.STANDARD), any()))
        .thenReturn(9);
    when(orderRepository.save(any(TicketOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(additionHistoryRepository.save(any(OrderTicketAdditionHistory.class)))
        .thenThrow(new IllegalStateException("DB insert failed"));

    assertThrows(IllegalStateException.class, () -> service.addTickets(7L, addReq(1)));
  }

  @Test
  void getTicketAdditionHistory_returnsHistoryOrThrowsNotFound() {
    when(orderRepository.existsById(999L)).thenReturn(false);
    assertEquals(HttpStatus.NOT_FOUND,
        assertThrows(ApiException.class, () -> service.getTicketAdditionHistory(999L)).getStatus());

    when(orderRepository.existsById(7L)).thenReturn(true);
    when(additionHistoryRepository.findByOrderIdOrderByIdAsc(7L)).thenReturn(List.of());
    Map<String, Object> result = service.getTicketAdditionHistory(7L);
    assertEquals(7L, result.get("orderId"));
    assertEquals(List.of(), result.get("history"));
  }
}
