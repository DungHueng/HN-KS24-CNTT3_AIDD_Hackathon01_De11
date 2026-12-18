package com.eventtix.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "ticket_orders")
public class TicketOrder {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "event_id", nullable = false)
  private Event event;

  @Column(name = "customer_name", nullable = false, length = 100)
  private String customerName;

  @Enumerated(EnumType.STRING)
  @Column(name = "ticket_type", nullable = false, length = 10)
  private TicketType ticketType;

  @Column(nullable = false)
  private int quantity;

  @Column(name = "ticket_amount", nullable = false)
  private int ticketAmount;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private OrderStatus status = OrderStatus.PENDING;

  @Column(name = "add_count", nullable = false)
  private int addCount = 0;

  @Column(name = "added_fee", nullable = false)
  private int addedFee = 0;

  @Column(name = "discount_code", length = 20)
  private String discountCode;

  @Column(nullable = false)
  private int discount = 0;

  @Column(name = "final_amount", nullable = false)
  private int finalAmount = 0;

  @Column(name = "paid_date")
  private LocalDate paidDate;

  @Column(name = "refund_amount", nullable = false)
  private int refundAmount = 0;

  @Column(name = "refunded_date")
  private LocalDate refundedDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Event getEvent() { return event; }
  public void setEvent(Event event) { this.event = event; }

  public String getCustomerName() { return customerName; }
  public void setCustomerName(String customerName) { this.customerName = customerName; }

  public TicketType getTicketType() { return ticketType; }
  public void setTicketType(TicketType ticketType) { this.ticketType = ticketType; }

  public int getQuantity() { return quantity; }
  public void setQuantity(int quantity) { this.quantity = quantity; }

  public int getTicketAmount() { return ticketAmount; }
  public void setTicketAmount(int ticketAmount) { this.ticketAmount = ticketAmount; }

  public OrderStatus getStatus() { return status; }
  public void setStatus(OrderStatus status) { this.status = status; }

  public int getAddCount() { return addCount; }
  public void setAddCount(int addCount) { this.addCount = addCount; }

  public int getAddedFee() { return addedFee; }
  public void setAddedFee(int addedFee) { this.addedFee = addedFee; }

  public String getDiscountCode() { return discountCode; }
  public void setDiscountCode(String discountCode) { this.discountCode = discountCode; }

  public int getDiscount() { return discount; }
  public void setDiscount(int discount) { this.discount = discount; }

  public int getFinalAmount() { return finalAmount; }
  public void setFinalAmount(int finalAmount) { this.finalAmount = finalAmount; }

  public LocalDate getPaidDate() { return paidDate; }
  public void setPaidDate(LocalDate paidDate) { this.paidDate = paidDate; }

  public int getRefundAmount() { return refundAmount; }
  public void setRefundAmount(int refundAmount) { this.refundAmount = refundAmount; }

  public LocalDate getRefundedDate() { return refundedDate; }
  public void setRefundedDate(LocalDate refundedDate) { this.refundedDate = refundedDate; }
}
