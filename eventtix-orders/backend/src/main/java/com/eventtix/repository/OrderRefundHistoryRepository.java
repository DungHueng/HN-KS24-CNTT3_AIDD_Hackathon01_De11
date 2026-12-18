package com.eventtix.repository;

import com.eventtix.model.OrderRefundHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRefundHistoryRepository extends JpaRepository<OrderRefundHistory, Long> {
  List<OrderRefundHistory> findByOrderIdOrderByIdAsc(Long orderId);
}
