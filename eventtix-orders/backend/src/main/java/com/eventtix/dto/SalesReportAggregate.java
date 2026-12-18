package com.eventtix.dto;

public interface SalesReportAggregate {
  long getTotalPaidOrders();

  long getDiscountedOrders();

  long getTotalRevenue();
}
