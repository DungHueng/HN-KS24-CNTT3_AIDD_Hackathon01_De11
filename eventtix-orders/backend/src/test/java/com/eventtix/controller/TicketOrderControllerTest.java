package com.eventtix.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eventtix.exception.ApiException;
import com.eventtix.exception.GlobalExceptionHandler;
import com.eventtix.model.OrderStatus;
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

@WebMvcTest(controllers = {TicketOrderController.class, EventController.class, HealthController.class})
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
}
