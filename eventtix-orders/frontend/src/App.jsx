import { useEffect, useState } from "react";
import { cancelOrder, createOrder, fetchEvents, fetchHealth, fetchOrders } from "./api/ordersApi";

const INITIAL_FORM = {
  eventId: "",
  customerName: "",
  ticketType: "STANDARD",
  quantity: "1",
};

const STATUS_LABELS = {
  PENDING: "Chờ thanh toán",
  PAID: "Đã thanh toán",
  CANCELLED: "Đã huỷ",
};

const TICKET_TYPE_LABELS = {
  STANDARD: "STANDARD",
  VIP: "VIP",
};

const MS_PER_DAY = 24 * 60 * 60 * 1000;

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

function parseIsoDateUtc(dateText) {
  if (!dateText || !/^\d{4}-\d{2}-\d{2}$/.test(dateText)) {
    return null;
  }
  const [year, month, day] = dateText.split("-").map(Number);
  return Date.UTC(year, month - 1, day);
}

function canCancelOrder(order, today) {
  if (!order || order.status !== "PENDING") {
    return false;
  }
  const todayUtc = parseIsoDateUtc(today);
  const eventUtc = parseIsoDateUtc(order.event?.eventDate);
  if (todayUtc === null || eventUtc === null) {
    return false;
  }
  const daysBeforeEvent = (eventUtc - todayUtc) / MS_PER_DAY;
  return daysBeforeEvent >= 3;
}

export default function App() {
  const [today, setToday] = useState("...");
  const [events, setEvents] = useState([]);
  const [orders, setOrders] = useState([]);
  const [paging, setPaging] = useState({ page: 1, totalPages: 0, totalItems: 0 });
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", ticketType: "", page: 1, size: 10 });
  const [banner, setBanner] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, ordersData] = await Promise.all([fetchHealth(), fetchOrders(nextFilters)]);
      setToday(healthData.today);
      setOrders(ordersData.orders);
      setPaging({ page: ordersData.page, totalPages: ordersData.totalPages, totalItems: ordersData.totalItems });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchEvents()
      .then((data) => {
        setEvents(data.events);
        if (data.events.length > 0) {
          setForm((prev) => ({
            ...prev,
            eventId: prev.eventId && data.events.some((ev) => String(ev.id) === String(prev.eventId))
              ? prev.eventId
              : String(data.events[0].id),
          }));
        }
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createOrder({ ...form, eventId: Number(form.eventId), quantity: Number(form.quantity) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.order.id}` });
      setForm({
        ...INITIAL_FORM,
        eventId: events.length > 0 ? String(events[0].id) : "",
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleCancel(order) {
    const confirmed = window.confirm(`Bạn có chắc chắn muốn huỷ đơn #${order.id} của khách "${order.customerName}"?`);
    if (!confirmed) {
      return;
    }
    try {
      await cancelOrder(order.id);
      setBanner({ type: "ok", text: `Đã huỷ đơn #${order.id}` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value, page: field === "page" ? value : 1 };
    setFilters(next);
    refreshList(next);
  }

  return (
    <div>
      <h1>EventTix</h1>
      <div className="meta">Quản lý đơn vé sự kiện · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn vé</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.eventId} onChange={(e) => setForm({ ...form, eventId: e.target.value })}>
            {events.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name} ({item.eventDate})
              </option>
            ))}
          </select>
          <input
            placeholder="Tên khách"
            value={form.customerName}
            onChange={(e) => setForm({ ...form, customerName: e.target.value })}
          />
          <span />
          <select value={form.ticketType} onChange={(e) => setForm({ ...form, ticketType: e.target.value })}>
            <option value="STANDARD">STANDARD</option>
            <option value="VIP">VIP</option>
          </select>
          <label>
            Số vé <input type="number" min="1" max="6" value={form.quantity} onChange={(e) => setForm({ ...form, quantity: e.target.value })} />
          </label>
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select aria-label="Lọc trạng thái" value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select aria-label="Lọc loại vé" value={filters.ticketType} onChange={(e) => changeFilter("ticketType", e.target.value)}>
            <option value="">Tất cả loại vé</option>
            {Object.entries(TICKET_TYPE_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <label>
            Số đơn mỗi trang{" "}
            <select value={filters.size} onChange={(e) => changeFilter("size", Number(e.target.value))}>
              <option value={5}>5</option>
              <option value={10}>10</option>
              <option value={20}>20</option>
              <option value={50}>50</option>
            </select>
          </label>
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Sự kiện</th><th>Ngày</th><th>Khách</th><th>Loại vé</th><th>Số vé</th><th>Tạm tính</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {orders.length === 0 ? (
              <tr>
                <td colSpan={9} className="empty">Không có đơn vé phù hợp.</td>
              </tr>
            ) : (
              orders.map((order) => (
                <tr key={order.id}>
                  <td>{order.id}</td>
                  <td>{order.event?.name}</td>
                  <td>{order.event?.eventDate}</td>
                  <td>{order.customerName}</td>
                  <td>{order.ticketType}</td>
                  <td>{order.quantity}</td>
                  <td>{money(order.ticketAmount + order.addedFee)}</td>
                  <td>{STATUS_LABELS[order.status] || order.status}</td>
                  <td>
                    {canCancelOrder(order, today) ? (
                      <button type="button" className="danger" onClick={() => handleCancel(order)}>
                        Huỷ
                      </button>
                    ) : (
                      <span className="muted">—</span>
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
        <div className="filter-row pager">
          <button className="secondary" disabled={paging.page <= 1} onClick={() => changeFilter("page", paging.page - 1)}>
            Trang trước
          </button>
          <span>
            Trang {paging.page}/{paging.totalPages} · {paging.totalItems} đơn
          </span>
          <button className="secondary" disabled={paging.page >= paging.totalPages} onClick={() => changeFilter("page", paging.page + 1)}>
            Trang sau
          </button>
        </div>
      </div>
    </div>
  );
}
