package com.eventtix.service;

import com.eventtix.config.SystemDateProvider;
import com.eventtix.dto.AddTicketsRequest;
import com.eventtix.dto.CreateOrderRequest;
import com.eventtix.dto.PayOrderRequest;
import com.eventtix.dto.SalesReportAggregate;
import com.eventtix.exception.ApiException;
import com.eventtix.model.Event;
import com.eventtix.model.OrderRefundHistory;
import com.eventtix.model.OrderStatus;
import com.eventtix.model.OrderTicketAdditionHistory;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import com.eventtix.repository.EventRepository;
import com.eventtix.repository.OrderRefundHistoryRepository;
import com.eventtix.repository.OrderTicketAdditionHistoryRepository;
import com.eventtix.repository.TicketOrderRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketOrderService {
  public static final int MAX_TICKETS_PER_ORDER = 6;
  public static final int MAX_ADDED_TICKETS = 6;
  public static final int MAX_ADD_COUNT = 2;
  public static final int FULL_PRICE_ADDED_TICKETS = 2;
  public static final int DISCOUNTED_TICKET_RATE_PERCENT = 85;
  public static final String VALID_DISCOUNT_CODE = "TIX10";
  public static final int MIN_QUANTITY_FOR_DISCOUNT = 2;
  public static final int TIX10_DISCOUNT_PERCENT = 10;
  public static final int MAX_TIX10_DISCOUNT = 150_000;
  public static final String REFUND_REASON_RESCHEDULED = "EVENT_RESCHEDULED";
  public static final int MAX_CUSTOMER_NAME_LENGTH = 100;
  public static final int DEFAULT_PAGE = 1;
  public static final int DEFAULT_PAGE_SIZE = 10;
  public static final int MAX_PAGE_SIZE = 50;
  public static final int MIN_DAYS_BEFORE_CANCEL = 3;
  private static final DateTimeFormatter STRICT_ISO_DATE =
      DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
  private static final List<OrderStatus> HOLDING_STATUSES = List.of(OrderStatus.PENDING, OrderStatus.PAID);

  private final TicketOrderRepository orderRepository;
  private final EventRepository eventRepository;
  private final OrderTicketAdditionHistoryRepository additionHistoryRepository;
  private final OrderRefundHistoryRepository refundHistoryRepository;
  private final SystemDateProvider systemDateProvider;

  public TicketOrderService(
      TicketOrderRepository orderRepository,
      EventRepository eventRepository,
      OrderTicketAdditionHistoryRepository additionHistoryRepository,
      OrderRefundHistoryRepository refundHistoryRepository,
      SystemDateProvider systemDateProvider) {
    this.orderRepository = orderRepository;
    this.eventRepository = eventRepository;
    this.additionHistoryRepository = additionHistoryRepository;
    this.refundHistoryRepository = refundHistoryRepository;
    this.systemDateProvider = systemDateProvider;
  }

  public LocalDate getToday() {
    return systemDateProvider.getToday();
  }

  private TicketType parseTicketType(String rawTicketType) {
    try {
      return TicketType.valueOf(rawTicketType);
    } catch (IllegalArgumentException | NullPointerException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "ticketType must be STANDARD or VIP");
    }
  }

  private OrderStatus parseOrderStatus(String rawStatus) {
    try {
      return OrderStatus.valueOf(rawStatus);
    } catch (IllegalArgumentException | NullPointerException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
    }
  }

  private long parseIntegerParam(String rawValue, String fieldName, long defaultValue, long minValue, long maxValue) {
    if (rawValue == null || rawValue.isEmpty()) {
      return defaultValue;
    }
    if (!rawValue.matches("^-?\\d+$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a whole number");
    }
    long value;
    try {
      value = Long.parseLong(rawValue);
    } catch (NumberFormatException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is out of supported range");
    }
    if (value < minValue || value > maxValue) {
      String message = maxValue == Long.MAX_VALUE
          ? fieldName + " must be at least " + minValue
          : fieldName + " must be between " + minValue + " and " + maxValue;
      throw new ApiException(HttpStatus.BAD_REQUEST, message);
    }
    return value;
  }

  private int parseAddedTickets(JsonNode rawAddedTickets) {
    if (rawAddedTickets == null
        || rawAddedTickets.isNull()
        || !rawAddedTickets.isNumber()
        || !rawAddedTickets.isIntegralNumber()
        || !rawAddedTickets.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "addedTickets must be a whole number from 1 to 6");
    }
    int value = rawAddedTickets.asInt();
    if (value < 1 || value > MAX_ADDED_TICKETS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "addedTickets must be a whole number from 1 to 6");
    }
    return value;
  }

  private String extractRawDiscountCode(PayOrderRequest request) {
    if (request == null || request.getDiscountCode() == null || request.getDiscountCode().isNull()) {
      return null;
    }
    JsonNode node = request.getDiscountCode();
    if (!node.isTextual()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "discountCode must be a string");
    }
    String raw = node.asText();
    return raw.trim().isEmpty() ? null : raw;
  }

  private LocalDate parseRequiredReportDate(String rawDate, String fieldName) {
    if (rawDate == null || rawDate.trim().isEmpty()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " date is required (YYYY-MM-DD)");
    }
    try {
      return LocalDate.parse(rawDate.trim(), STRICT_ISO_DATE);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid date in YYYY-MM-DD format");
    }
  }

  int calculateAdditionFee(int ticketPrice, int addedTickets) {
    int fullPriceTickets = Math.min(addedTickets, FULL_PRICE_ADDED_TICKETS);
    int discountedTickets = Math.max(addedTickets - FULL_PRICE_ADDED_TICKETS, 0);
    int discountedUnitPrice = (int) (((long) ticketPrice * DISCOUNTED_TICKET_RATE_PERCENT) / 100L);
    long totalFee = (long) fullPriceTickets * ticketPrice + (long) discountedTickets * discountedUnitPrice;
    return Math.toIntExact(totalFee);
  }

  int calculateTix10Discount(int subtotal) {
    long percentDiscount = ((long) subtotal * TIX10_DISCOUNT_PERCENT) / 100L;
    return (int) Math.min(percentDiscount, MAX_TIX10_DISCOUNT);
  }

  public List<Event> listEvents() {
    return eventRepository.findAllByOrderByIdAsc();
  }

  @Transactional(readOnly = true)
  public Map<String, Object> listOrders(String statusFilter, String ticketTypeFilter, String rawPage, String rawSize) {
    OrderStatus status = (statusFilter != null && !statusFilter.isEmpty())
        ? parseOrderStatus(statusFilter)
        : null;
    TicketType ticketType = (ticketTypeFilter != null && !ticketTypeFilter.isEmpty())
        ? parseTicketType(ticketTypeFilter)
        : null;

    long page = parseIntegerParam(rawPage, "page", DEFAULT_PAGE, 1L, Long.MAX_VALUE);
    int size = (int) parseIntegerParam(rawSize, "size", DEFAULT_PAGE_SIZE, 1L, MAX_PAGE_SIZE);

    long totalItems = orderRepository.countFiltered(status, ticketType);
    long totalPages = totalItems == 0 ? 0L : (totalItems + size - 1) / size;

    List<TicketOrder> pageItems = (page > totalPages || (page - 1) > Integer.MAX_VALUE)
        ? List.of()
        : orderRepository.findFiltered(status, ticketType, PageRequest.of((int) (page - 1), size)).getContent();

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("orders", pageItems);
    result.put("page", page);
    result.put("size", size);
    result.put("totalItems", totalItems);
    result.put("totalPages", totalPages);
    return result;
  }

  /** Tickets held by PENDING and PAID orders of one event and one ticket type. */
  private int countHeldTickets(Long eventId, TicketType ticketType) {
    return orderRepository.sumQuantityByEventIdAndTicketTypeAndStatusIn(eventId, ticketType, HOLDING_STATUSES);
  }

  /** Locks Event before TicketOrder to serialize capacity-changing actions and avoid deadlocks. */
  private TicketOrder lockOrderWithEvent(Long orderId) {
    Long eventId = orderRepository.findEventIdById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));

    eventRepository.findByIdForUpdate(eventId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));
    return orderRepository.findByIdForUpdate(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public TicketOrder createOrder(CreateOrderRequest request) {
    if (request == null || request.getCustomerName() == null || request.getCustomerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName is required");
    }
    String trimmedCustomerName = request.getCustomerName().trim();
    if (trimmedCustomerName.length() > MAX_CUSTOMER_NAME_LENGTH) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName must not exceed 100 characters");
    }
    if (request.getEventId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "eventId is required");
    }
    TicketType ticketType = parseTicketType(request.getTicketType());
    Integer quantity = request.getQuantity();
    if (quantity == null || quantity < 1 || quantity > MAX_TICKETS_PER_ORDER) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "quantity must be a whole number from 1 to 6");
    }

    // Lock the event row first so concurrent creations/cancellations serialize per event.
    Event event = eventRepository.findByIdForUpdate(request.getEventId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));
    if (event.getEventDate().isBefore(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "The event is already over");
    }
    if (countHeldTickets(event.getId(), ticketType) + quantity > event.capacityFor(ticketType)) {
      throw new ApiException(HttpStatus.CONFLICT, "Not enough " + ticketType + " seats left for this event");
    }

    TicketOrder order = new TicketOrder();
    order.setEvent(event);
    order.setCustomerName(trimmedCustomerName);
    order.setTicketType(ticketType);
    order.setQuantity(quantity);
    order.setTicketAmount(quantity * event.priceFor(ticketType));
    order.setStatus(OrderStatus.PENDING);
    return orderRepository.save(order);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public TicketOrder cancelOrder(Long orderId) {
    TicketOrder order = lockOrderWithEvent(orderId);
    OrderStatus currentStatus = order.getStatus();

    if (currentStatus == OrderStatus.CANCELLED) {
      throw new ApiException(HttpStatus.CONFLICT, "Order is already cancelled");
    }

    LocalDate today = getToday();
    long daysBeforeEvent = ChronoUnit.DAYS.between(today, order.getEvent().getEventDate());

    if (currentStatus == OrderStatus.PENDING) {
      if (daysBeforeEvent < MIN_DAYS_BEFORE_CANCEL) {
        throw new ApiException(HttpStatus.CONFLICT, "Orders can only be cancelled at least 3 days before the event");
      }
      order.setStatus(OrderStatus.CANCELLED);
      return orderRepository.save(order);
    }

    // PAID orders can only be cancelled with full refund when the event has been rescheduled.
    if (!order.getEvent().isRescheduled()) {
      throw new ApiException(HttpStatus.CONFLICT, "PAID orders can only be cancelled when the event is rescheduled");
    }
    if (daysBeforeEvent < MIN_DAYS_BEFORE_CANCEL) {
      throw new ApiException(HttpStatus.CONFLICT, "Orders can only be cancelled at least 3 days before the event");
    }

    int refundAmount = order.getFinalAmount();
    order.setStatus(OrderStatus.CANCELLED);
    order.setRefundAmount(refundAmount);
    order.setRefundedDate(today);
    TicketOrder savedOrder = orderRepository.save(order);

    OrderRefundHistory refundHistory = new OrderRefundHistory();
    refundHistory.setOrder(savedOrder);
    refundHistory.setRefundAmount(refundAmount);
    refundHistory.setRefundedDate(today);
    refundHistory.setReason(REFUND_REASON_RESCHEDULED);
    refundHistoryRepository.save(refundHistory);

    return savedOrder;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> addTickets(Long orderId, AddTicketsRequest request) {
    int addedTickets = parseAddedTickets(request != null ? request.getAddedTickets() : null);
    TicketOrder order = lockOrderWithEvent(orderId);

    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can add tickets");
    }
    Event event = order.getEvent();
    LocalDate today = getToday();
    if (!event.getEventDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot add tickets on or after the event date");
    }
    if (order.getAddCount() >= MAX_ADD_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Tickets can be added at most 2 times per order");
    }
    int heldTickets = countHeldTickets(event.getId(), order.getTicketType());
    if (heldTickets + addedTickets > event.capacityFor(order.getTicketType())) {
      throw new ApiException(HttpStatus.CONFLICT, "Not enough " + order.getTicketType() + " seats left for this event");
    }

    int ticketPrice = event.priceFor(order.getTicketType());
    int fee = calculateAdditionFee(ticketPrice, addedTickets);
    int previousQuantity = order.getQuantity();
    int newQuantity = previousQuantity + addedTickets;

    order.setQuantity(newQuantity);
    order.setAddCount(order.getAddCount() + 1);
    order.setAddedFee(order.getAddedFee() + fee);
    TicketOrder savedOrder = orderRepository.save(order);

    OrderTicketAdditionHistory entry = new OrderTicketAdditionHistory();
    entry.setOrder(savedOrder);
    entry.setPreviousQuantity(previousQuantity);
    entry.setNewQuantity(newQuantity);
    entry.setAddedTickets(addedTickets);
    entry.setFee(fee);
    entry.setAddedDate(today);
    additionHistoryRepository.save(entry);

    List<OrderTicketAdditionHistory> history = additionHistoryRepository.findByOrderIdOrderByIdAsc(orderId);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("order", savedOrder);
    result.put("fee", fee);
    result.put("history", history);
    return result;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> getTicketAdditionHistory(Long orderId) {
    if (!orderRepository.existsById(orderId)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Order not found");
    }
    List<OrderTicketAdditionHistory> history = additionHistoryRepository.findByOrderIdOrderByIdAsc(orderId);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("orderId", orderId);
    result.put("history", history);
    return result;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, Object> payOrder(Long orderId, PayOrderRequest request) {
    String discountCode = extractRawDiscountCode(request);
    TicketOrder order = lockOrderWithEvent(orderId);

    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can be paid");
    }

    LocalDate today = getToday();
    if (order.getEvent().getEventDate().isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot pay for a past event");
    }

    int subtotal = Math.addExact(order.getTicketAmount(), order.getAddedFee());
    int discount = 0;
    if (discountCode != null) {
      if (!VALID_DISCOUNT_CODE.equals(discountCode)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid discount code");
      }
      if (order.getQuantity() < MIN_QUANTITY_FOR_DISCOUNT) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "TIX10 requires at least 2 tickets");
      }
      discount = calculateTix10Discount(subtotal);
    }

    int finalAmount = Math.max(subtotal - discount, 0);
    order.setDiscountCode(discountCode);
    order.setDiscount(discount);
    order.setFinalAmount(finalAmount);
    order.setStatus(OrderStatus.PAID);
    order.setPaidDate(today);
    TicketOrder savedOrder = orderRepository.save(order);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("order", savedOrder);
    result.put("ticketAmount", savedOrder.getTicketAmount());
    result.put("addedFee", savedOrder.getAddedFee());
    result.put("subtotal", subtotal);
    result.put("discountCode", savedOrder.getDiscountCode());
    result.put("discount", savedOrder.getDiscount());
    result.put("finalAmount", savedOrder.getFinalAmount());
    result.put("paidDate", savedOrder.getPaidDate());
    return result;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> getSalesReport(String rawFrom, String rawTo) {
    LocalDate fromDate = parseRequiredReportDate(rawFrom, "from");
    LocalDate toDate = parseRequiredReportDate(rawTo, "to");
    if (fromDate.isAfter(toDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from date must not be after to date");
    }

    SalesReportAggregate agg = orderRepository.aggregateSalesReport(fromDate, toDate);
    long totalPaidOrders = agg != null ? agg.getTotalPaidOrders() : 0L;
    long discountedOrders = agg != null ? agg.getDiscountedOrders() : 0L;
    long totalRevenue = agg != null ? agg.getTotalRevenue() : 0L;
    long discountUsageRate = totalPaidOrders == 0L
        ? 0L
        : Math.round((discountedOrders * 100.0) / totalPaidOrders);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("from", fromDate.toString());
    result.put("to", toDate.toString());
    result.put("totalPaidOrders", totalPaidOrders);
    result.put("discountedOrders", discountedOrders);
    result.put("discountUsageRate", discountUsageRate);
    result.put("totalRevenue", totalRevenue);
    return result;
  }
}
