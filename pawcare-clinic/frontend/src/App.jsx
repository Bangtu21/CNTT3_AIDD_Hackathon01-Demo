import { useEffect, useRef, useState } from "react";
import { cancelStay, createStay, fetchHealth, fetchStays } from "./api/staysApi";
import { acquireLock, releaseLock } from "./utils/inFlightLock";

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
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      releaseLock(cancellingRef.current, stayId);
      setCancellingIds(new Set(cancellingRef.current));
    }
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
                  {stay.status === "BOOKED" ? (
                    <button
                      type="button"
                      className="secondary"
                      disabled={cancellingIds.has(stay.id)}
                      onClick={() => handleCancel(stay.id)}
                    >
                      Huỷ
                    </button>
                  ) : (
                    "—"
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
