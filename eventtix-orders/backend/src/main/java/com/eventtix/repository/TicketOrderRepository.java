package com.eventtix.repository;

import com.eventtix.model.OrderStatus;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketOrderRepository extends JpaRepository<TicketOrder, Long> {
  List<TicketOrder> findAllByOrderByIdAsc();

  List<TicketOrder> findByEventIdAndTicketTypeAndStatusIn(Long eventId, TicketType ticketType, List<OrderStatus> statuses);
}
