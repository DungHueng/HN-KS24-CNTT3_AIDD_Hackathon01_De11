package com.eventtix.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(
    name = "order_refund_history",
    indexes = {
      @Index(name = "idx_refund_history_order_id", columnList = "order_id")
    })
public class OrderRefundHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "order_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_refund_history_order"))
  private TicketOrder order;

  @Column(name = "order_id", nullable = false, insertable = false, updatable = false)
  private Long orderId;

  @Column(name = "refund_amount", nullable = false)
  private int refundAmount;

  @Column(name = "refunded_date", nullable = false)
  private LocalDate refundedDate;

  @Column(nullable = false, length = 100)
  private String reason;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public TicketOrder getOrder() {
    return order;
  }

  public void setOrder(TicketOrder order) {
    this.order = order;
    this.orderId = order != null ? order.getId() : null;
  }

  public Long getOrderId() {
    return orderId;
  }

  public void setOrderId(Long orderId) {
    this.orderId = orderId;
  }

  public int getRefundAmount() {
    return refundAmount;
  }

  public void setRefundAmount(int refundAmount) {
    this.refundAmount = refundAmount;
  }

  public LocalDate getRefundedDate() {
    return refundedDate;
  }

  public void setRefundedDate(LocalDate refundedDate) {
    this.refundedDate = refundedDate;
  }

  public String getReason() {
    return reason;
  }

  public void setReason(String reason) {
    this.reason = reason;
  }
}
