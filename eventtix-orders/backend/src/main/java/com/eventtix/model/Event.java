package com.eventtix.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "events")
public class Event {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 100)
  private String name;

  @Column(name = "event_date", nullable = false)
  private LocalDate eventDate;

  @Column(name = "start_time", nullable = false, length = 5)
  private String startTime;

  @Column(name = "standard_price", nullable = false)
  private int standardPrice;

  @Column(name = "vip_price", nullable = false)
  private int vipPrice;

  @Column(name = "standard_capacity", nullable = false)
  private int standardCapacity;

  @Column(name = "vip_capacity", nullable = false)
  private int vipCapacity;

  @Column(nullable = false)
  private boolean rescheduled;

  public int priceFor(TicketType ticketType) {
    return ticketType == TicketType.VIP ? vipPrice : standardPrice;
  }

  public int capacityFor(TicketType ticketType) {
    return ticketType == TicketType.VIP ? vipCapacity : standardCapacity;
  }

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public String getName() { return name; }
  public void setName(String name) { this.name = name; }

  public LocalDate getEventDate() { return eventDate; }
  public void setEventDate(LocalDate eventDate) { this.eventDate = eventDate; }

  public String getStartTime() { return startTime; }
  public void setStartTime(String startTime) { this.startTime = startTime; }

  public int getStandardPrice() { return standardPrice; }
  public void setStandardPrice(int standardPrice) { this.standardPrice = standardPrice; }

  public int getVipPrice() { return vipPrice; }
  public void setVipPrice(int vipPrice) { this.vipPrice = vipPrice; }

  public int getStandardCapacity() { return standardCapacity; }
  public void setStandardCapacity(int standardCapacity) { this.standardCapacity = standardCapacity; }

  public int getVipCapacity() { return vipCapacity; }
  public void setVipCapacity(int vipCapacity) { this.vipCapacity = vipCapacity; }

  public boolean isRescheduled() { return rescheduled; }
  public void setRescheduled(boolean rescheduled) { this.rescheduled = rescheduled; }
}
