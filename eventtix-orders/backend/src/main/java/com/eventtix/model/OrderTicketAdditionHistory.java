package com.eventtix.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(
    name = "order_ticket_addition_history",
    indexes = {
      @Index(name = "idx_addition_history_order_id", columnList = "order_id")
    })
public class OrderTicketAdditionHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "order_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_addition_history_order"))
  private TicketOrder order;

  @Column(name = "order_id", nullable = false, insertable = false, updatable = false)
  private Long orderId;

  @Column(name = "previous_quantity", nullable = false)
  private int previousQuantity;

  @Column(name = "new_quantity", nullable = false)
  private int newQuantity;

  @Column(name = "added_tickets", nullable = false)
  private int addedTickets;

  @Column(nullable = false)
  private int fee;

  @Column(name = "added_date", nullable = false)
  private LocalDate addedDate;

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

  public int getPreviousQuantity() {
    return previousQuantity;
  }

  public void setPreviousQuantity(int previousQuantity) {
    this.previousQuantity = previousQuantity;
  }

  public int getNewQuantity() {
    return newQuantity;
  }

  public void setNewQuantity(int newQuantity) {
    this.newQuantity = newQuantity;
  }

  public int getAddedTickets() {
    return addedTickets;
  }

  public void setAddedTickets(int addedTickets) {
    this.addedTickets = addedTickets;
  }

  public int getFee() {
    return fee;
  }

  public void setFee(int fee) {
    this.fee = fee;
  }

  public LocalDate getAddedDate() {
    return addedDate;
  }

  public void setAddedDate(LocalDate addedDate) {
    this.addedDate = addedDate;
  }
}
