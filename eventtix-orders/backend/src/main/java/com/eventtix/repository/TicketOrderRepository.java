package com.eventtix.repository;

import com.eventtix.dto.SalesReportAggregate;
import com.eventtix.model.OrderStatus;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketOrderRepository extends JpaRepository<TicketOrder, Long> {
  List<TicketOrder> findAllByOrderByIdAsc();

  List<TicketOrder> findByEventIdAndTicketTypeAndStatusIn(Long eventId, TicketType ticketType, List<OrderStatus> statuses);

  @Query("""
      select coalesce(sum(o.quantity), 0) from TicketOrder o
      where o.event.id = :eventId
        and o.ticketType = :ticketType
        and o.status in :statuses
      """)
  int sumQuantityByEventIdAndTicketTypeAndStatusIn(
      @Param("eventId") Long eventId,
      @Param("ticketType") TicketType ticketType,
      @Param("statuses") List<OrderStatus> statuses);

  @Query("""
      select count(o) from TicketOrder o
      where (:status is null or o.status = :status)
        and (:ticketType is null or o.ticketType = :ticketType)
      """)
  long countFiltered(
      @Param("status") OrderStatus status,
      @Param("ticketType") TicketType ticketType);

  @Query("""
      select o from TicketOrder o
      where (:status is null or o.status = :status)
        and (:ticketType is null or o.ticketType = :ticketType)
      order by o.id asc
      """)
  Page<TicketOrder> findFiltered(
      @Param("status") OrderStatus status,
      @Param("ticketType") TicketType ticketType,
      Pageable pageable);

  @Query("select o.event.id from TicketOrder o where o.id = :id")
  Optional<Long> findEventIdById(@Param("id") Long id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from TicketOrder o where o.id = :id")
  Optional<TicketOrder> findByIdForUpdate(@Param("id") Long id);

  @Query("""
      select count(o) as totalPaidOrders,
             coalesce(sum(case when o.discount > 0 then 1L else 0L end), 0L) as discountedOrders,
             coalesce(sum(o.finalAmount), 0L) as totalRevenue
      from TicketOrder o
      where o.status = com.eventtix.model.OrderStatus.PAID
        and o.paidDate is not null
        and o.paidDate >= :fromDate
        and o.paidDate <= :toDate
      """)
  SalesReportAggregate aggregateSalesReport(
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate);
}
