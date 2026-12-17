import { useEffect, useRef, useState } from "react";
import {
  cancelStay,
  createStay,
  fetchHealth,
  fetchStayHistory,
  fetchStays,
  rescheduleStay,
} from "./api/staysApi";
import { acquireLock, createRequestGate, releaseLock } from "./utils/inFlightLock";

const INITIAL_FORM = {
  petName: "",
  ownerName: "",
  kennelType: "SMALL",
  checkInDate: "2026-12-24",
  nights: 2,
};

export default function App() {
  const [today, setToday] = useState("...");
  const [stays, setStays] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [statusFilter, setStatusFilter] = useState("");
  const [petNameFilter, setPetNameFilter] = useState("");
  const cancellingRef = useRef(new Set());
  const [cancellingIds, setCancellingIds] = useState(() => new Set());
  const [reschedulingStay, setReschedulingStay] = useState(null);
  const [rescheduleDate, setRescheduleDate] = useState("");
  const isReschedulingRef = useRef(false);
  const [isRescheduling, setIsRescheduling] = useState(false);
  const historyGateRef = useRef(null);
  if (historyGateRef.current === null) {
    historyGateRef.current = createRequestGate();
  }
  const [loadingHistoryId, setLoadingHistoryId] = useState(null);
  const [historyPanel, setHistoryPanel] = useState(null);
  const [banner, setBanner] = useState(null);

  async function refreshList(nextStatus = statusFilter, nextPetName = petNameFilter) {
    try {
      const [healthData, staysData] = await Promise.all([
        fetchHealth(),
        fetchStays({ status: nextStatus, petName: nextPetName }),
      ]);
      setToday(healthData.today);
      setStays(staysData.stays);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createStay({ ...form, nights: Number(form.nights) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.stay.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleFilter(event) {
    event.preventDefault();
    await refreshList(statusFilter, petNameFilter);
  }

  async function handleCancel(stayId) {
    if (!acquireLock(cancellingRef.current, stayId)) {
      return;
    }
    setCancellingIds(new Set(cancellingRef.current));
    try {
      const data = await cancelStay(stayId);
      setBanner({ type: "ok", text: `Đã huỷ đơn #${data.stay.id}` });
      setReschedulingStay((prev) => (prev?.id === stayId ? null : prev));
      setHistoryPanel((prev) => (prev?.stay?.id === stayId ? { ...prev, stay: data.stay } : prev));
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      releaseLock(cancellingRef.current, stayId);
      setCancellingIds(new Set(cancellingRef.current));
    }
  }

  function openReschedule(stay) {
    if (isReschedulingRef.current || cancellingRef.current.has(stay.id)) {
      return;
    }
    setReschedulingStay(stay);
    setRescheduleDate(stay.checkInDate);
  }

  async function handleRescheduleSubmit(event) {
    event.preventDefault();
    if (!reschedulingStay || isReschedulingRef.current) {
      return;
    }
    isReschedulingRef.current = true;
    setIsRescheduling(true);
    try {
      const data = await rescheduleStay(reschedulingStay.id, rescheduleDate);
      setBanner({
        type: "ok",
        text: `Đã đổi lịch đơn #${data.stay.id} sang ${data.stay.checkInDate} (phí ${data.fee.toLocaleString("vi-VN")} VND)`,
      });
      setReschedulingStay(null);
      historyGateRef.current.invalidate();
      setLoadingHistoryId(null);
      setHistoryPanel({ stay: data.stay, history: data.history });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      isReschedulingRef.current = false;
      setIsRescheduling(false);
    }
  }

  async function handleViewHistory(stayId) {
    const token = historyGateRef.current.issue();
    setLoadingHistoryId(stayId);
    try {
      const data = await fetchStayHistory(stayId);
      if (historyGateRef.current.isCurrent(token)) {
        setHistoryPanel(data);
      }
    } catch (err) {
      if (historyGateRef.current.isCurrent(token)) {
        setBanner({ type: "err", text: err.message });
      }
    } finally {
      if (historyGateRef.current.isCurrent(token)) {
        setLoadingHistoryId(null);
      }
    }
  }

  function closeHistoryPanel() {
    historyGateRef.current.invalidate();
    setLoadingHistoryId(null);
    setHistoryPanel(null);
  }

  return (
    <div>
      <h1>PawCare - Quản lý lịch lưu trú thú cưng</h1>
      <div className="meta">Ngày hệ thống (TODAY): {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn lưu trú mới</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <input
            placeholder="Tên thú cưng"
            value={form.petName}
            onChange={(e) => setForm({ ...form, petName: e.target.value })}
            required
          />
          <input
            placeholder="Tên chủ nuôi"
            value={form.ownerName}
            onChange={(e) => setForm({ ...form, ownerName: e.target.value })}
            required
          />
          <select
            value={form.kennelType}
            onChange={(e) => setForm({ ...form, kennelType: e.target.value })}
          >
            <option value="SMALL">Chuồng SMALL (200.000/đêm)</option>
            <option value="LARGE">Chuồng LARGE (250.000/đêm)</option>
          </select>
          <input
            type="date"
            value={form.checkInDate}
            onChange={(e) => setForm({ ...form, checkInDate: e.target.value })}
            required
          />
          <input
            type="number"
            min="1"
            max="30"
            value={form.nights}
            onChange={(e) => setForm({ ...form, nights: e.target.value })}
            required
          />
          <button type="submit">Đặt lịch</button>
        </form>
      </div>

      <div className="card">
        <h3>Danh sách đơn lưu trú</h3>
        <form className="filter-row" onSubmit={handleFilter}>
          <input
            type="text"
            placeholder="Tìm theo tên thú cưng"
            value={petNameFilter}
            onChange={(e) => setPetNameFilter(e.target.value)}
          />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            <option value="BOOKED">BOOKED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="COMPLETED">COMPLETED</option>
          </select>
          <button type="submit">Lọc</button>
        </form>

        <table>
          <thead>
            <tr>
              <th>ID</th>
              <th>Thú cưng</th>
              <th>Chủ nuôi</th>
              <th>Chuồng</th>
              <th>Ngày nhận</th>
              <th>Số đêm</th>
              <th>Tổng tiền</th>
              <th>Phí đổi</th>
              <th>Số lần đổi</th>
              <th>Trạng thái</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {stays.map((stay) => (
              <tr key={stay.id}>
                <td>{stay.id}</td>
                <td>{stay.petName}</td>
                <td>{stay.ownerName}</td>
                <td>{stay.kennelType}</td>
                <td>{stay.checkInDate}</td>
                <td>{stay.nights}</td>
                <td>{stay.totalPrice.toLocaleString("vi-VN")}</td>
                <td>{(stay.totalFee || 0).toLocaleString("vi-VN")}</td>
                <td>{stay.rescheduleCount || 0}</td>
                <td>{stay.status}</td>
                <td>
                  <div className="action-buttons">
                    {stay.status === "BOOKED" && (
                      <>
                        <button
                          type="button"
                          disabled={isRescheduling || cancellingIds.has(stay.id)}
                          onClick={() => openReschedule(stay)}
                        >
                          Đổi ngày
                        </button>
                        <button
                          type="button"
                          className="secondary"
                          disabled={cancellingIds.has(stay.id) || (isRescheduling && reschedulingStay?.id === stay.id)}
                          onClick={() => handleCancel(stay.id)}
                        >
                          Huỷ
                        </button>
                      </>
                    )}
                    <button
                      type="button"
                      className="secondary"
                      disabled={loadingHistoryId === stay.id}
                      onClick={() => handleViewHistory(stay.id)}
                    >
                      Lịch sử
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {reschedulingStay && (
        <div className="card">
          <h3>
            Đổi ngày nhận chuồng — Đơn #{reschedulingStay.id} ({reschedulingStay.petName})
          </h3>
          <div className="meta">
            Ngày nhận hiện tại: {reschedulingStay.checkInDate} · Đã đổi:{" "}
            {reschedulingStay.rescheduleCount || 0}/2 lần · Tổng tiền:{" "}
            {reschedulingStay.totalPrice.toLocaleString("vi-VN")} VND
          </div>
          <form className="filter-row" onSubmit={handleRescheduleSubmit}>
            <input
              type="date"
              value={rescheduleDate}
              onChange={(e) => setRescheduleDate(e.target.value)}
              required
            />
            <button type="submit" disabled={isRescheduling}>
              Xác nhận đổi
            </button>
            <button
              type="button"
              className="secondary"
              disabled={isRescheduling}
              onClick={() => setReschedulingStay(null)}
            >
              Đóng
            </button>
          </form>
        </div>
      )}

      {historyPanel && (
        <div className="card">
          <div className="panel-header">
            <h3>
              Lịch sử đổi lịch — Đơn #{historyPanel.stay.id} ({historyPanel.stay.petName})
            </h3>
            <button
              type="button"
              className="secondary"
              onClick={closeHistoryPanel}
            >
              Đóng
            </button>
          </div>
          <div className="meta">
            Trạng thái: {historyPanel.stay.status} · Số lần đổi:{" "}
            {historyPanel.stay.rescheduleCount || 0} · Tổng phí đổi:{" "}
            {(historyPanel.stay.totalFee || 0).toLocaleString("vi-VN")} VND
          </div>
          {historyPanel.history.length === 0 ? (
            <p className="empty-note">
              Chưa có bản ghi lịch sử đổi lịch nào được lưu trong hệ thống.
              {(historyPanel.stay.rescheduleCount || 0) > 0 &&
                " (Đơn này có lượt đổi lịch từ dữ liệu mẫu ban đầu.)"}
            </p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th>
                  <th>Ngày cũ</th>
                  <th>Ngày mới</th>
                  <th>Báo trước (ngày)</th>
                  <th>Phí đổi</th>
                  <th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {historyPanel.history.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.oldCheckInDate}</td>
                    <td>{item.newCheckInDate}</td>
                    <td>{item.noticeDays}</td>
                    <td>{item.fee.toLocaleString("vi-VN")} VND</td>
                    <td>{item.rescheduledDate}</td>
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
