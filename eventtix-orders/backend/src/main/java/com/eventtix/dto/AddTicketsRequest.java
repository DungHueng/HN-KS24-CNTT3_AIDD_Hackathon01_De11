package com.eventtix.dto;

import com.fasterxml.jackson.databind.JsonNode;

public class AddTicketsRequest {
  private JsonNode addedTickets;

  public JsonNode getAddedTickets() {
    return addedTickets;
  }

  public void setAddedTickets(JsonNode addedTickets) {
    this.addedTickets = addedTickets;
  }
}
