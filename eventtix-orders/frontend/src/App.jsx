import { useEffect, useState } from "react";
import {
  addTicketsToOrder,
  cancelOrder,
  createOrder,
  fetchEvents,
  fetchHealth,
  fetchOrders,
  fetchSalesReport,
  fetchTicketAdditionHistory,
  payOrder,
} from "./api/ordersApi";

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
const MAX_TIX10_DISCOUNT = 150000;

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

function parseIsoDateUtc(dateText) {
  if (!dateText || !/^\d{4}-\d{2}-\d{2}$/.test(dateText)) {
    return null;
  }
  const [year, month, day] = dateText.split("-").map(Number);
  const dt = new Date(Date.UTC(year, month - 1, day));
  if (dt.getUTCFullYear() !== year || dt.getUTCMonth() !== month - 1 || dt.getUTCDate() !== day) {
    return null;
  }
  return dt.getTime();
}

function canCancelOrder(order, today) {
  if (!order || order.status === "CANCELLED") {
    return false;
  }
  if (order.status === "PAID" && !order.event?.rescheduled) {
    return false;
  }
  if (order.status !== "PENDING" && order.status !== "PAID") {
    return false;
  }
  const todayUtc = parseIsoDateUtc(today);
  const eventUtc = parseIsoDateUtc(order.event?.eventDate);
  if (todayUtc === null || eventUtc === null) {
    return false;
  }
  return (eventUtc - todayUtc) / MS_PER_DAY >= 3;
}

function getTicketUnitPrice(order) {
  if (!order?.event) return 0;
  return order.ticketType === "VIP" ? order.event.vipPrice : order.event.standardPrice;
}

function estimateAdditionFee(unitPrice, addedTickets) {
  const fullCount = Math.min(addedTickets, 2);
  const discountCount = Math.max(addedTickets - 2, 0);
  const discountedUnit = Math.floor((unitPrice * 85) / 100);
  return fullCount * unitPrice + discountCount * discountedUnit;
}

function estimatePaymentDiscount(order, rawCode) {
  if (!order || !rawCode || rawCode.trim() === "") {
    return { eligible: true, discount: 0, note: "" };
  }
  if (rawCode !== "TIX10") {
    return { eligible: false, discount: 0, note: "Mã giảm giá hợp lệ duy nhất là TIX10 (phân biệt hoa/thường)." };
  }
  if (order.quantity < 2) {
    return { eligible: false, discount: 0, note: "Mã TIX10 yêu cầu đơn có ít nhất 2 vé." };
  }
  const subtotal = (order.ticketAmount || 0) + (order.addedFee || 0);
  const discount = Math.min(Math.floor((subtotal * 10) / 100), MAX_TIX10_DISCOUNT);
  return { eligible: true, discount, note: "Áp dụng dự kiến TIX10: giảm 10% tối đa 150.000 VND." };
}

export default function App() {
  const [today, setToday] = useState("...");
  const [events, setEvents] = useState([]);
  const [orders, setOrders] = useState([]);
  const [paging, setPaging] = useState({ page: 1, totalPages: 0, totalItems: 0 });
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", ticketType: "", page: 1, size: 10 });
  const [banner, setBanner] = useState(null);

  const [addOrder, setAddOrder] = useState(null);
  const [addedTicketsInput, setAddedTicketsInput] = useState("1");
  const [addError, setAddError] = useState("");
  const [addSubmitting, setAddSubmitting] = useState(false);

  const [payTargetOrder, setPayTargetOrder] = useState(null);
  const [discountCodeInput, setDiscountCodeInput] = useState("");
  const [payError, setPayError] = useState("");
  const [paySubmitting, setPaySubmitting] = useState(false);

  const [historyOrder, setHistoryOrder] = useState(null);
  const [historyItems, setHistoryItems] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState("");

  const [reportRange, setReportRange] = useState({ from: "", to: "" });
  const [reportData, setReportData] = useState(null);
  const [reportLoading, setReportLoading] = useState(false);
  const [reportError, setReportError] = useState("");

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, ordersData] = await Promise.all([fetchHealth(), fetchOrders(nextFilters)]);
      setToday(healthData.today);
      setReportRange((prev) =>
        prev.from || prev.to || !/^\d{4}-\d{2}-\d{2}$/.test(healthData.today)
          ? prev
          : { from: `${healthData.today.slice(0, 7)}-01`, to: healthData.today }
      );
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
    const confirmText = order.status === "PAID"
      ? `Sự kiện "${order.event?.name}" đã đổi giờ. Xác nhận huỷ đơn PAID #${order.id} và hoàn ${money(order.finalAmount)}?`
      : `Bạn có chắc chắn muốn huỷ đơn #${order.id} của khách "${order.customerName}"?`;
    if (!window.confirm(confirmText)) {
      return;
    }
    try {
      const data = await cancelOrder(order.id);
      const cancelled = data.order;
      if (cancelled.refundAmount > 0) {
        setBanner({
          type: "ok",
          text: `Đã huỷ đơn #${cancelled.id} · Hoàn tiền: ${money(cancelled.refundAmount)} · Ngày hoàn: ${cancelled.refundedDate}`,
        });
      } else {
        setBanner({ type: "ok", text: `Đã huỷ đơn #${cancelled.id}` });
      }
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openAddTicketsModal(order) {
    setAddOrder(order);
    setAddedTicketsInput("1");
    setAddError("");
  }

  function closeAddTicketsModal() {
    setAddOrder(null);
    setAddedTicketsInput("1");
    setAddError("");
  }

  function openPayModal(order) {
    setPayTargetOrder(order);
    setDiscountCodeInput("");
    setPayError("");
  }

  function closePayModal() {
    setPayTargetOrder(null);
    setDiscountCodeInput("");
    setPayError("");
  }

  async function handlePaySubmit(event) {
    event.preventDefault();
    if (!payTargetOrder) return;
    setPaySubmitting(true);
    setPayError("");
    try {
      const data = await payOrder(payTargetOrder.id, discountCodeInput);
      setBanner({
        type: "ok",
        text: `Đã thanh toán đơn #${data.order.id} · Tổng trả: ${money(data.finalAmount)} (Giảm: ${money(data.discount)}) · Ngày: ${data.paidDate}`,
      });
      closePayModal();
      await refreshList();
    } catch (err) {
      setPayError(err.message);
      setBanner({ type: "err", text: err.message });
    } finally {
      setPaySubmitting(false);
    }
  }

  async function loadHistory(order) {
    setHistoryOrder(order);
    setHistoryLoading(true);
    setHistoryError("");
    try {
      const data = await fetchTicketAdditionHistory(order.id);
      setHistoryItems(data.history || []);
    } catch (err) {
      setHistoryItems([]);
      setHistoryError(err.message);
    } finally {
      setHistoryLoading(false);
    }
  }

  function closeHistoryPanel() {
    setHistoryOrder(null);
    setHistoryItems([]);
    setHistoryError("");
  }

  async function handleAddTicketsSubmit(event) {
    event.preventDefault();
    if (!addOrder) return;

    const raw = addedTicketsInput.trim();
    if (!/^\d+$/.test(raw)) {
      setAddError("Số vé thêm phải là số nguyên từ 1 đến 6.");
      return;
    }
    const parsedCount = Number(raw);
    if (parsedCount < 1 || parsedCount > 6) {
      setAddError("Số vé thêm phải là số nguyên từ 1 đến 6.");
      return;
    }

    setAddSubmitting(true);
    setAddError("");
    try {
      const data = await addTicketsToOrder(addOrder.id, parsedCount);
      setBanner({
        type: "ok",
        text: `Đã thêm ${parsedCount} vé cho đơn #${data.order.id} · Phí lần thêm: ${money(data.fee)}`,
      });
      closeAddTicketsModal();
      await refreshList();
      if (historyOrder && historyOrder.id === data.order.id) {
        setHistoryOrder(data.order);
        await loadHistory(data.order);
      }
    } catch (err) {
      setAddError(err.message);
      setBanner({ type: "err", text: err.message });
    } finally {
      setAddSubmitting(false);
    }
  }

  async function handleViewReport(event) {
    event.preventDefault();
    setReportError("");

    const fromUtc = parseIsoDateUtc(reportRange.from);
    const toUtc = parseIsoDateUtc(reportRange.to);
    if (fromUtc === null || toUtc === null) {
      setReportError("Vui lòng chọn đầy đủ ngày bắt đầu và ngày kết thúc hợp lệ (YYYY-MM-DD).");
      return;
    }
    if (fromUtc > toUtc) {
      setReportError("Ngày bắt đầu (from) không được lớn hơn ngày kết thúc (to).");
      return;
    }

    setReportLoading(true);
    try {
      const data = await fetchSalesReport(reportRange.from, reportRange.to);
      setReportData(data);
    } catch (err) {
      setReportData(null);
      setReportError(err.message);
    } finally {
      setReportLoading(false);
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value, page: field === "page" ? value : 1 };
    setFilters(next);
    refreshList(next);
  }

  const parsedPreviewTickets = /^\d+$/.test(addedTicketsInput.trim()) ? Number(addedTicketsInput.trim()) : null;
  const previewValid = parsedPreviewTickets !== null && parsedPreviewTickets >= 1 && parsedPreviewTickets <= 6;
  const addUnitPrice = addOrder ? getTicketUnitPrice(addOrder) : 0;
  const estimatedFee = addOrder && previewValid ? estimateAdditionFee(addUnitPrice, parsedPreviewTickets) : null;

  const paySubtotal = payTargetOrder ? (payTargetOrder.ticketAmount || 0) + (payTargetOrder.addedFee || 0) : 0;
  const payPreview = payTargetOrder ? estimatePaymentDiscount(payTargetOrder, discountCodeInput) : null;
  const payEstimatedFinal = payPreview ? Math.max(paySubtotal - payPreview.discount, 0) : paySubtotal;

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
              <th>ID</th>
              <th>Sự kiện</th>
              <th>Ngày</th>
              <th>Khách</th>
              <th>Loại vé</th>
              <th>Số vé</th>
              <th>Tạm tính</th>
              <th>Thanh toán / Hoàn</th>
              <th>Trạng thái</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {orders.length === 0 ? (
              <tr>
                <td colSpan={10} className="empty">Không có đơn vé phù hợp.</td>
              </tr>
            ) : (
              orders.map((order) => {
                const subtotal = (order.ticketAmount || 0) + (order.addedFee || 0);
                return (
                  <tr key={order.id}>
                    <td>{order.id}</td>
                    <td>
                      {order.event?.name}
                      {order.event?.rescheduled && <div className="sub-note">Đã đổi giờ</div>}
                    </td>
                    <td>{order.event?.eventDate}</td>
                    <td>{order.customerName}</td>
                    <td>{order.ticketType}</td>
                    <td>
                      {order.quantity}
                      <div className="sub-note">Thêm: {order.addCount}/2</div>
                    </td>
                    <td>
                      {money(subtotal)}
                      {order.addedFee > 0 && <div className="sub-note">Phí thêm: {money(order.addedFee)}</div>}
                    </td>
                    <td>
                      {order.status === "PAID" && (
                        <div>
                          <strong>{money(order.finalAmount)}</strong>
                          <div className="sub-note">
                            {order.discount > 0 ? `${order.discountCode} (-${money(order.discount)})` : "Không mã"} · {order.paidDate}
                          </div>
                        </div>
                      )}
                      {order.status === "CANCELLED" && order.refundAmount > 0 && (
                        <div className="refund-note">
                          Hoàn: {money(order.refundAmount)}
                          <div className="sub-note">Ngày hoàn: {order.refundedDate || "—"}</div>
                        </div>
                      )}
                      {order.status === "PENDING" && <span className="muted">—</span>}
                      {order.status === "CANCELLED" && order.refundAmount === 0 && <span className="muted">—</span>}
                    </td>
                    <td>{STATUS_LABELS[order.status] || order.status}</td>
                    <td>
                      <div className="actions-cell">
                        {order.status === "PENDING" && (
                          <>
                            <button type="button" className="small" onClick={() => openPayModal(order)}>
                              Thanh toán
                            </button>
                            <button type="button" className="small" onClick={() => openAddTicketsModal(order)}>
                              Thêm vé
                            </button>
                          </>
                        )}
                        <button type="button" className="secondary small" onClick={() => loadHistory(order)}>
                          Lịch sử
                        </button>
                        {canCancelOrder(order, today) && (
                          <button type="button" className="danger small" onClick={() => handleCancel(order)}>
                            Huỷ
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })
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

      <div className="card">
        <h3>Báo cáo bán vé theo ngày thanh toán</h3>
        <form className="filter-row" onSubmit={handleViewReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              aria-label="Từ ngày"
              value={reportRange.from}
              onChange={(e) => {
                setReportRange({ ...reportRange, from: e.target.value });
                setReportError("");
              }}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              aria-label="Đến ngày"
              value={reportRange.to}
              onChange={(e) => {
                setReportRange({ ...reportRange, to: e.target.value });
                setReportError("");
              }}
            />
          </label>
          <button type="submit" disabled={reportLoading}>
            {reportLoading ? "Đang tải..." : "Xem báo cáo"}
          </button>
        </form>
        {reportError && <div className="banner err">{reportError}</div>}
        {reportLoading && <div className="muted">Đang tải dữ liệu báo cáo...</div>}
        {!reportLoading && reportData && (
          <>
            {reportData.totalPaidOrders === 0 && (
              <div className="muted" style={{ marginBottom: "10px" }}>
                Không có đơn đã thanh toán trong khoảng {reportData.from} → {reportData.to}.
              </div>
            )}
            <div className="report-grid">
              <div className="stat-box">
                <div className="stat-label">Tổng đơn đã thanh toán</div>
                <div className="stat-value">{reportData.totalPaidOrders}</div>
              </div>
              <div className="stat-box">
                <div className="stat-label">Số đơn dùng mã giảm giá</div>
                <div className="stat-value">{reportData.discountedOrders}</div>
              </div>
              <div className="stat-box">
                <div className="stat-label">Tỷ lệ dùng mã</div>
                <div className="stat-value">{reportData.discountUsageRate}%</div>
              </div>
              <div className="stat-box">
                <div className="stat-label">Tổng doanh thu</div>
                <div className="stat-value">{money(reportData.totalRevenue)}</div>
              </div>
            </div>
          </>
        )}
      </div>

      {payTargetOrder && (
        <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Thanh toán đơn vé">
          <div className="modal-card">
            <div className="modal-header">
              <h3>Thanh toán – Đơn #{payTargetOrder.id}</h3>
              <button type="button" className="secondary small" onClick={closePayModal}>Đóng</button>
            </div>
            <div className="detail-grid">
              <div><strong>Sự kiện:</strong> {payTargetOrder.event?.name} ({payTargetOrder.event?.eventDate})</div>
              <div><strong>Khách hàng:</strong> {payTargetOrder.customerName}</div>
              <div><strong>Loại vé / SL:</strong> {payTargetOrder.ticketType} × {payTargetOrder.quantity}</div>
              <div><strong>Tiền vé gốc:</strong> {money(payTargetOrder.ticketAmount)}</div>
              <div><strong>Phí thêm vé:</strong> {money(payTargetOrder.addedFee)}</div>
              <div><strong>Tạm tính (Subtotal):</strong> {money(paySubtotal)}</div>
            </div>
            {payError && <div className="banner err">{payError}</div>}
            <form onSubmit={handlePaySubmit} className="modal-form">
              <label>
                Mã giảm giá (tuỳ chọn)
                <input
                  placeholder="Nhập TIX10 hoặc để trống"
                  value={discountCodeInput}
                  onChange={(e) => {
                    setDiscountCodeInput(e.target.value);
                    setPayError("");
                  }}
                />
              </label>
              <div className="estimate-box">
                <div><strong>Giảm giá dự kiến:</strong> {money(payPreview?.discount || 0)}</div>
                <div><strong>Thành tiền dự kiến (finalAmount):</strong> {money(payEstimatedFinal)}</div>
                {payPreview?.note && (
                  <div className={payPreview.eligible ? "hint" : "hint err-text"}>{payPreview.note}</div>
                )}
              </div>
              <div className="modal-actions">
                <button type="button" className="secondary" onClick={closePayModal}>Huỷ bỏ</button>
                <button type="submit" disabled={paySubmitting}>
                  {paySubmitting ? "Đang thanh toán..." : "Xác nhận thanh toán"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {addOrder && (
        <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Thêm vé vào đơn">
          <div className="modal-card">
            <div className="modal-header">
              <h3>Thêm vé – Đơn #{addOrder.id}</h3>
              <button type="button" className="secondary small" onClick={closeAddTicketsModal}>Đóng</button>
            </div>
            <div className="detail-grid">
              <div><strong>Sự kiện:</strong> {addOrder.event?.name} ({addOrder.event?.eventDate})</div>
              <div><strong>Khách hàng:</strong> {addOrder.customerName}</div>
              <div><strong>Loại vé:</strong> {addOrder.ticketType}</div>
              <div><strong>Giá vé hiện tại:</strong> {money(addUnitPrice)}</div>
              <div><strong>Số vé hiện tại:</strong> {addOrder.quantity}</div>
              <div><strong>Số lần đã thêm:</strong> {addOrder.addCount}/2</div>
            </div>
            {addError && <div className="banner err">{addError}</div>}
            <form onSubmit={handleAddTicketsSubmit} className="modal-form">
              <label>
                Số vé muốn thêm (1–6)
                <input
                  type="number"
                  step="any"
                  value={addedTicketsInput}
                  onChange={(e) => {
                    setAddedTicketsInput(e.target.value);
                    setAddError("");
                  }}
                />
              </label>
              <div className="estimate-box">
                <strong>Phí dự kiến:</strong> {estimatedFee !== null ? money(estimatedFee) : "—"}
                <div className="hint">2 vé đầu 100% giá vé, từ vé thứ 3 giảm 15% (tham khảo; Backend tính chính thức).</div>
              </div>
              <div className="modal-actions">
                <button type="button" className="secondary" onClick={closeAddTicketsModal}>Huỷ bỏ</button>
                <button type="submit" disabled={addSubmitting}>
                  {addSubmitting ? "Đang xử lý..." : "Xác nhận thêm vé"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {historyOrder && (
        <div className="card">
          <div className="modal-header">
            <h3>Lịch sử thêm vé – Đơn #{historyOrder.id} ({historyOrder.customerName})</h3>
            <div className="actions-cell">
              <button type="button" className="secondary small" onClick={() => loadHistory(historyOrder)}>Tải lại</button>
              <button type="button" className="secondary small" onClick={closeHistoryPanel}>Đóng</button>
            </div>
          </div>
          {historyError && <div className="banner err">{historyError}</div>}
          {historyLoading ? (
            <div className="muted">Đang tải lịch sử thêm vé...</div>
          ) : historyItems.length === 0 ? (
            <div className="muted">Đơn #{historyOrder.id} chưa có lịch sử thêm vé nào được ghi nhận.</div>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th>
                  <th>Ngày thêm</th>
                  <th>Số vé trước</th>
                  <th>Số vé thêm</th>
                  <th>Số vé sau</th>
                  <th>Phí lần thêm</th>
                </tr>
              </thead>
              <tbody>
                {historyItems.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.addedDate}</td>
                    <td>{item.previousQuantity}</td>
                    <td>+{item.addedTickets}</td>
                    <td>{item.newQuantity}</td>
                    <td>{money(item.fee)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </div>
  );
}
