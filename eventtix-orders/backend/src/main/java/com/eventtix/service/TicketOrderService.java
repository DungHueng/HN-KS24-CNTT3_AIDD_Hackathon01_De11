package com.eventtix.service;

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
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketOrderService {
  public static final int MAX_TICKETS_PER_ORDER = 6;
  public static final int MAX_CUSTOMER_NAME_LENGTH = 100;
  public static final int DEFAULT_PAGE = 1;
  public static final int DEFAULT_PAGE_SIZE = 10;
  public static final int MAX_PAGE_SIZE = 50;
  public static final int MIN_DAYS_BEFORE_CANCEL = 3;
  private static final List<OrderStatus> HOLDING_STATUSES = List.of(OrderStatus.PENDING, OrderStatus.PAID);

  private final TicketOrderRepository orderRepository;
  private final EventRepository eventRepository;
  private final SystemDateProvider systemDateProvider;

  public TicketOrderService(
      TicketOrderRepository orderRepository,
      EventRepository eventRepository,
      SystemDateProvider systemDateProvider) {
    this.orderRepository = orderRepository;
    this.eventRepository = eventRepository;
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

  @Transactional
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

  @Transactional
  public TicketOrder cancelOrder(Long orderId) {
    Long eventId = orderRepository.findEventIdById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));

    // Acquire locks in consistent order (Event -> TicketOrder) to prevent deadlocks and race conditions.
    eventRepository.findByIdForUpdate(eventId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));
    TicketOrder order = orderRepository.findByIdForUpdate(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));

    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can be cancelled");
    }
    long daysBeforeEvent = ChronoUnit.DAYS.between(getToday(), order.getEvent().getEventDate());
    if (daysBeforeEvent < MIN_DAYS_BEFORE_CANCEL) {
      throw new ApiException(HttpStatus.CONFLICT, "Orders can only be cancelled at least 3 days before the event");
    }

    order.setStatus(OrderStatus.CANCELLED);
    return orderRepository.save(order);
  }
}
