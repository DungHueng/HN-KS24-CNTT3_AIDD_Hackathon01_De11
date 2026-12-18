package com.eventtix.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eventtix.exception.ApiException;
import com.eventtix.exception.GlobalExceptionHandler;
import com.eventtix.model.OrderStatus;
import com.eventtix.model.OrderTicketAdditionHistory;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import com.eventtix.service.TicketOrderService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
  TicketOrderController.class,
  EventController.class,
  HealthController.class,
  ReportController.class
})
@Import(GlobalExceptionHandler.class)
class TicketOrderControllerTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private TicketOrderService orderService;

  @Test
  void healthEndpointReturnsConfiguredToday() throws Exception {
    when(orderService.getToday()).thenReturn(LocalDate.of(2026, 12, 19));

    mockMvc.perform(get("/api/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ok").value(true))
        .andExpect(jsonPath("$.today").value("2026-12-19"));
  }

  @Test
  void listOrdersDelegatesFiltersAndPaging() throws Exception {
    when(orderService.listOrders("PENDING", "VIP", "1", "5"))
        .thenReturn(Map.of("orders", List.of(), "page", 1L, "size", 5, "totalItems", 0L, "totalPages", 0L));

    mockMvc.perform(get("/api/orders")
            .param("status", "PENDING")
            .param("ticketType", "VIP")
            .param("page", "1")
            .param("size", "5"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.page").value(1))
        .andExpect(jsonPath("$.size").value(5))
        .andExpect(jsonPath("$.totalPages").value(0));
  }

  @Test
  void cancelOrderReturnsOkAndErrorPayloadsCorrectly() throws Exception {
    TicketOrder cancelled = new TicketOrder();
    cancelled.setId(1L);
    cancelled.setStatus(OrderStatus.CANCELLED);
    cancelled.setTicketType(TicketType.STANDARD);
    when(orderService.cancelOrder(1L)).thenReturn(cancelled);
    when(orderService.cancelOrder(999L)).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Order not found"));

    mockMvc.perform(post("/api/orders/1/cancel"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.id").value(1))
        .andExpect(jsonPath("$.order.status").value("CANCELLED"));

    mockMvc.perform(post("/api/orders/999/cancel"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("Order not found"));

    mockMvc.perform(post("/api/orders/abc/cancel"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid parameter: id"));
  }

  @Test
  void createOrderMalformedJsonReturns400() throws Exception {
    mockMvc.perform(post("/api/orders")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{broken"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid JSON payload"));
  }

  @Test
  void addTicketsAndHistoryEndpointsReturnExpectedJson() throws Exception {
    TicketOrder updated = new TicketOrder();
    updated.setId(7L);
    updated.setQuantity(10);
    updated.setTicketAmount(3_000_000);
    updated.setAddedFee(1_850_000);
    updated.setAddCount(1);
    updated.setStatus(OrderStatus.PENDING);

    OrderTicketAdditionHistory entry = new OrderTicketAdditionHistory();
    entry.setId(1L);
    entry.setOrderId(7L);
    entry.setPreviousQuantity(6);
    entry.setNewQuantity(10);
    entry.setAddedTickets(4);
    entry.setFee(1_850_000);
    entry.setAddedDate(LocalDate.of(2026, 12, 19));

    when(orderService.addTickets(eq(7L), any()))
        .thenReturn(Map.of("order", updated, "fee", 1_850_000, "history", List.of(entry)));
    when(orderService.getTicketAdditionHistory(7L))
        .thenReturn(Map.of("orderId", 7L, "history", List.of(entry)));

    mockMvc.perform(post("/api/orders/7/add-tickets")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"addedTickets\":4}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.quantity").value(10))
        .andExpect(jsonPath("$.order.addedFee").value(1850000))
        .andExpect(jsonPath("$.fee").value(1850000))
        .andExpect(jsonPath("$.history[0].addedTickets").value(4));

    mockMvc.perform(get("/api/orders/7/ticket-addition-history"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orderId").value(7))
        .andExpect(jsonPath("$.history[0].previousQuantity").value(6))
        .andExpect(jsonPath("$.history[0].newQuantity").value(10));

    mockMvc.perform(post("/api/orders/7/add-tickets")
            .contentType(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Request body must use application/json"));
  }

  @Test
  void payOrderAndSalesReportEndpointsReturnExpectedJson() throws Exception {
    TicketOrder paid = new TicketOrder();
    paid.setId(20L);
    paid.setStatus(OrderStatus.PAID);
    paid.setTicketAmount(400_000);
    paid.setAddedFee(400_000);
    paid.setDiscountCode("TIX10");
    paid.setDiscount(80_000);
    paid.setFinalAmount(720_000);
    paid.setPaidDate(LocalDate.of(2026, 12, 19));

    when(orderService.payOrder(eq(20L), any()))
        .thenReturn(Map.of(
            "order", paid,
            "ticketAmount", 400_000,
            "addedFee", 400_000,
            "subtotal", 800_000,
            "discountCode", "TIX10",
            "discount", 80_000,
            "finalAmount", 720_000,
            "paidDate", LocalDate.of(2026, 12, 19)));

    mockMvc.perform(post("/api/orders/20/pay")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"discountCode\":\"TIX10\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.status").value("PAID"))
        .andExpect(jsonPath("$.subtotal").value(800000))
        .andExpect(jsonPath("$.discount").value(80000))
        .andExpect(jsonPath("$.finalAmount").value(720000));

    when(orderService.getSalesReport("2026-12-01", "2026-12-31"))
        .thenReturn(Map.of(
            "from", "2026-12-01",
            "to", "2026-12-31",
            "totalPaidOrders", 8L,
            "discountedOrders", 4L,
            "discountUsageRate", 50L,
            "totalRevenue", 9_385_000L));

    mockMvc.perform(get("/api/reports/sales")
            .param("from", "2026-12-01")
            .param("to", "2026-12-31"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalPaidOrders").value(8))
        .andExpect(jsonPath("$.discountedOrders").value(4))
        .andExpect(jsonPath("$.discountUsageRate").value(50))
        .andExpect(jsonPath("$.totalRevenue").value(9385000));
  }
}
