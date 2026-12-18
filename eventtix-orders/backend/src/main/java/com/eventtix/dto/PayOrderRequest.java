package com.eventtix.dto;

import com.fasterxml.jackson.databind.JsonNode;

public class PayOrderRequest {
  private JsonNode discountCode;

  public JsonNode getDiscountCode() {
    return discountCode;
  }

  public void setDiscountCode(JsonNode discountCode) {
    this.discountCode = discountCode;
  }
}
