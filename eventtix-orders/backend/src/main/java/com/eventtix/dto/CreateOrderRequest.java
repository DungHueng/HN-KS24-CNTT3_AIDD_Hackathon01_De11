package com.eventtix.dto;

public class CreateOrderRequest {
  private Long eventId;
  private String customerName;
  private String ticketType;
  private Integer quantity;

  public Long getEventId() { return eventId; }
  public void setEventId(Long eventId) { this.eventId = eventId; }

  public String getCustomerName() { return customerName; }
  public void setCustomerName(String customerName) { this.customerName = customerName; }

  public String getTicketType() { return ticketType; }
  public void setTicketType(String ticketType) { this.ticketType = ticketType; }

  public Integer getQuantity() { return quantity; }
  public void setQuantity(Integer quantity) { this.quantity = quantity; }
}
