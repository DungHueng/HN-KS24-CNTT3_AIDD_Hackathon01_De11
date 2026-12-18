package com.eventtix.repository;

import com.eventtix.model.OrderTicketAdditionHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderTicketAdditionHistoryRepository extends JpaRepository<OrderTicketAdditionHistory, Long> {
  List<OrderTicketAdditionHistory> findByOrderIdOrderByIdAsc(Long orderId);
}
