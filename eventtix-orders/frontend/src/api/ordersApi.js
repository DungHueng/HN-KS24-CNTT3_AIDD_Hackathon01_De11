async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchEvents() {
  return parseResponse(await fetch("/api/events"));
}

export async function fetchOrders({ status = "", ticketType = "", page = 1, size = 10 } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (ticketType) params.set("ticketType", ticketType);
  params.set("page", String(page));
  params.set("size", String(size));
  return parseResponse(await fetch(`/api/orders?${params.toString()}`));
}

export async function createOrder(payload) {
  return parseResponse(
    await fetch("/api/orders", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function cancelOrder(orderId) {
  return parseResponse(
    await fetch(`/api/orders/${orderId}/cancel`, {
      method: "POST",
    })
  );
}

export async function addTicketsToOrder(orderId, addedTickets) {
  return parseResponse(
    await fetch(`/api/orders/${orderId}/add-tickets`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ addedTickets }),
    })
  );
}

export async function fetchTicketAdditionHistory(orderId) {
  return parseResponse(await fetch(`/api/orders/${orderId}/ticket-addition-history`));
}

export async function payOrder(orderId, discountCode) {
  const body = discountCode && discountCode.trim() !== "" ? { discountCode } : {};
  return parseResponse(
    await fetch(`/api/orders/${orderId}/pay`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    })
  );
}

export async function fetchSalesReport(from, to) {
  const params = new URLSearchParams({ from, to });
  return parseResponse(await fetch(`/api/reports/sales?${params.toString()}`));
}
