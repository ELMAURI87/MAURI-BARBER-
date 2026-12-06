import React, { useMemo, useState } from "react";
import {
  AlertTriangle,
  History,
  Search,
  ShieldAlert,
  X,
} from "lucide-react";
import {
  bookingStatusLabel,
  formatDateTimeEs,
  formatEur,
  isAuditedOverrideRequired,
} from "../lib/adminAnalytics";
import { AdminSnapshot, BookingRecord, BookingStatus } from "../types/admin";

interface BookingsPageProps {
  snapshot: AdminSnapshot;
  onAdminUpdateBooking: (
    bookingId: string,
    newStatus: BookingStatus | undefined,
    reason: string
  ) => Promise<void>;
}

const ALL_STATUSES: BookingStatus[] = [
  "requested",
  "searching",
  "offered",
  "accepted",
  "barber_en_route",
  "arrived",
  "in_service",
  "completed",
  "cancelled",
  "expired",
];

function statusBadgeClass(status: BookingStatus): string {
  if (status === "completed") return "badge-emerald";
  if (status === "cancelled" || status === "expired") return "badge-crimson";
  if (status === "in_service" || status === "arrived" || status === "barber_en_route") {
    return "badge-gold";
  }
  return "badge-sky";
}

export const BookingsPage: React.FC<BookingsPageProps> = ({
  snapshot,
  onAdminUpdateBooking,
}) => {
  const [statusFilter, setStatusFilter] = useState<"ALL" | BookingStatus>("ALL");
  const [modeFilter, setModeFilter] = useState<"ALL" | "HOME" | "SHOP">("ALL");
  const [paymentFilter, setPaymentFilter] = useState<"ALL" | "CARD" | "CASH">("ALL");
  const [search, setSearch] = useState("");
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const [overrideModal, setOverrideModal] = useState<BookingRecord | null>(null);
  const [targetStatus, setTargetStatus] = useState<BookingStatus>("cancelled");
  const [overrideReason, setOverrideReason] = useState("");
  const [busy, setBusy] = useState(false);

  const userNames = useMemo(
    () => new Map(snapshot.users.map((u) => [u.uid, u.displayName])),
    [snapshot.users]
  );
  const barberNames = useMemo(
    () => new Map(snapshot.barbers.map((b) => [b.id, b.displayName])),
    [snapshot.barbers]
  );

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return snapshot.bookings.filter((b) => {
      if (statusFilter !== "ALL" && b.status !== statusFilter) return false;
      if (modeFilter !== "ALL" && b.serviceMode !== modeFilter) return false;
      if (paymentFilter !== "ALL" && b.paymentMethod !== paymentFilter) return false;
      if (q) {
        const cust = b.customerName || userNames.get(b.customerId) || b.customerId;
        const barb =
          b.barberName || (b.barberId ? barberNames.get(b.barberId) : "") || "";
        const hay = `${b.id} ${cust} ${barb} ${b.publicAreaLabel} ${b.serviceNames.join(
          " "
        )}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [snapshot.bookings, statusFilter, modeFilter, paymentFilter, search, userNames, barberNames]);

  const selected = useMemo(
    () => snapshot.bookings.find((b) => b.id === selectedId) ?? null,
    [snapshot.bookings, selectedId]
  );

  const handleOpenOverride = (bk: BookingRecord) => {
    setOverrideModal(bk);
    setTargetStatus(bk.status === "completed" ? "completed" : "cancelled");
    setOverrideReason("");
  };

  const handleSubmitOverride = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!overrideModal) return;
    setBusy(true);
    try {
      await onAdminUpdateBooking(
        overrideModal.id,
        targetStatus,
        overrideReason.trim()
      );
      setOverrideModal(null);
      setOverrideReason("");
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <div className="card">
        <div className="toolbar" style={{ marginBottom: 16 }}>
          <div className="filter-group">
            <select
              className="select"
              aria-label="Filtrar por estado"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as "ALL" | BookingStatus)}
            >
              <option value="ALL">Todos los estados</option>
              {ALL_STATUSES.map((s) => (
                <option key={s} value={s}>
                  {bookingStatusLabel(s)}
                </option>
              ))}
            </select>

            <select
              className="select"
              aria-label="Filtrar por modalidad"
              value={modeFilter}
              onChange={(e) => setModeFilter(e.target.value as "ALL" | "HOME" | "SHOP")}
            >
              <option value="ALL">Todas las modalidades</option>
              <option value="HOME">Domicilio</option>
              <option value="SHOP">Local</option>
            </select>

            <select
              className="select"
              aria-label="Filtrar por método de pago"
              value={paymentFilter}
              onChange={(e) =>
                setPaymentFilter(e.target.value as "ALL" | "CARD" | "CASH")
              }
            >
              <option value="ALL">Todos los pagos</option>
              <option value="CARD">Tarjeta / Online</option>
              <option value="CASH">Efectivo</option>
            </select>
          </div>

          <div className="search-box">
            <Search size={15} />
            <input
              className="input"
              placeholder="Buscar ID, cliente, barbero o zona…"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>ID</th>
                <th>Cliente</th>
                <th>Barbero</th>
                <th>Servicio</th>
                <th>Modalidad</th>
                <th>Fecha</th>
                <th>Importe</th>
                <th>Estado</th>
                <th>Pago</th>
                <th>Detalle</th>
              </tr>
            </thead>
            <tbody>
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={10}>
                    <div className="empty-state">
                      No existen reservas que coincidan con estos filtros.
                    </div>
                  </td>
                </tr>
              ) : (
                filtered.map((bk) => {
                  const custName =
                    bk.customerName || userNames.get(bk.customerId) || bk.customerId.slice(0, 10);
                  const barbName =
                    bk.barberName ||
                    (bk.barberId ? barberNames.get(bk.barberId) || bk.barberId.slice(0, 10) : "Sin asignar");
                  return (
                    <tr key={bk.id}>
                      <td className="mono" style={{ color: "var(--gold)" }}>
                        {bk.id.slice(0, 12)}
                      </td>
                      <td>
                        <div style={{ fontWeight: 600 }}>{custName}</div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>
                          {bk.publicAreaLabel}
                        </div>
                      </td>
                      <td>{barbName}</td>
                      <td>{bk.serviceNames.join(", ") || bk.serviceIds.join(", ")}</td>
                      <td>
                        <span className="badge badge-muted">
                          {bk.serviceMode === "HOME" ? "Domicilio" : "Local"}
                        </span>
                      </td>
                      <td style={{ fontSize: 12, whiteSpace: "nowrap" }}>
                        {formatDateTimeEs(bk.scheduledAtMs)}
                      </td>
                      <td style={{ fontWeight: 700, color: "var(--ivory)" }}>
                        {formatEur(bk.totalCents)}
                      </td>
                      <td>
                        <span className={`badge ${statusBadgeClass(bk.status)}`}>
                          {bookingStatusLabel(bk.status)}
                        </span>
                      </td>
                      <td>
                        <span
                          className={`badge ${
                            bk.paymentMethod === "CARD" ? "badge-sky" : "badge-amber"
                          }`}
                        >
                          {bk.paymentMethod === "CARD" ? "Online" : "Efectivo"} ·{" "}
                          {bk.paymentStatus}
                        </span>
                      </td>
                      <td>
                        <button
                          type="button"
                          className="btn btn-sm"
                          onClick={() => setSelectedId(bk.id)}
                        >
                          Ver historial
                        </button>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Booking Detail Drawer */}
      {selected && (
        <div className="overlay-backdrop" onClick={() => setSelectedId(null)}>
          <div className="drawer-panel" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-header">
              <div>
                <h2 style={{ margin: 0, fontSize: 17 }}>
                  Reserva <span className="mono" style={{ color: "var(--gold)" }}>{selected.id}</span>
                </h2>
                <div style={{ fontSize: 12.5, color: "var(--text-secondary)" }}>
                  {selected.publicAreaLabel} · {formatDateTimeEs(selected.scheduledAtMs)}
                </div>
              </div>
              <button
                type="button"
                className="btn btn-sm"
                aria-label="Cerrar reserva"
                onClick={() => setSelectedId(null)}
              >
                <X size={16} />
              </button>
            </div>

            <div className="drawer-body">
              <div className="card card-gold" style={{ padding: 15 }}>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 10 }}>
                  <span className={`badge ${statusBadgeClass(selected.status)}`}>
                    {bookingStatusLabel(selected.status)}
                  </span>
                  <button
                    type="button"
                    className="btn btn-sm btn-amber"
                    onClick={() => handleOpenOverride(selected)}
                  >
                    <ShieldAlert size={14} />
                    Intervención auditada
                  </button>
                </div>

                <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 10, fontSize: 13 }}>
                  <div>
                    <span style={{ color: "var(--text-muted)" }}>Subtotal:</span>{" "}
                    <strong>{formatEur(selected.subtotalCents)}</strong>
                  </div>
                  <div>
                    <span style={{ color: "var(--text-muted)" }}>Desplazamiento:</span>{" "}
                    <strong>{formatEur(selected.homeFeeCents)}</strong>
                  </div>
                  <div>
                    <span style={{ color: "var(--text-muted)" }}>Comisión plataforma:</span>{" "}
                    <strong>{formatEur(selected.commissionCents)}</strong>
                  </div>
                  <div>
                    <span style={{ color: "var(--text-muted)" }}>Total cobro:</span>{" "}
                    <strong style={{ color: "var(--gold)" }}>
                      {formatEur(selected.totalCents)}
                    </strong>
                  </div>
                </div>

                {selected.cancellationReason && (
                  <div
                    style={{
                      marginTop: 10,
                      padding: 10,
                      borderRadius: 8,
                      background: "var(--crimson-bg)",
                      color: "#fecaca",
                      fontSize: 12.5,
                    }}
                  >
                    <strong>Motivo de cancelación:</strong> {selected.cancellationReason}
                  </div>
                )}
              </div>

              <div className="card" style={{ padding: 15 }}>
                <h3 className="card-title" style={{ marginBottom: 14 }}>
                  <History size={16} color="var(--gold)" />
                  Historial inmutable de eventos ({selected.statusHistory.length})
                </h3>
                {selected.statusHistory.length === 0 ? (
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                    Sin eventos detallados adicionales registrados en statusHistory.
                  </div>
                ) : (
                  <div className="timeline">
                    {selected.statusHistory.map((ev, idx) => (
                      <div key={`${ev.timestampIso}_${idx}`} className="timeline-item">
                        <div style={{ fontWeight: 700, fontSize: 13 }}>
                          {bookingStatusLabel(ev.status)}{" "}
                          <span className="badge badge-muted" style={{ marginLeft: 6 }}>
                            {ev.actorRole}
                          </span>
                        </div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)", marginTop: 2 }}>
                          {formatDateTimeEs(Date.parse(ev.timestampIso))} ·{" "}
                          <span className="mono">{ev.changedBy}</span>
                        </div>
                        {ev.note && (
                          <div style={{ fontSize: 12.5, color: "var(--text-secondary)", marginTop: 4 }}>
                            {ev.note}
                          </div>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Audited Override Modal */}
      {overrideModal && (
        <div className="modal-backdrop" onClick={() => setOverrideModal(null)}>
          <form
            className="modal-box"
            onClick={(e) => e.stopPropagation()}
            onSubmit={handleSubmitOverride}
          >
            <h3 style={{ margin: 0, fontSize: 17 }}>
              Intervención administrativa auditada
            </h3>

            {isAuditedOverrideRequired(overrideModal) && (
              <div
                style={{
                  padding: 12,
                  borderRadius: 10,
                  background: "var(--amber-bg)",
                  border: "1px solid rgba(245,158,11,0.45)",
                  color: "#fde68a",
                  fontSize: 12.5,
                  display: "flex",
                  gap: 8,
                }}
              >
                <AlertTriangle size={18} style={{ flexShrink: 0 }} />
                <span>
                  Esta reserva ya está <strong>finalizada o pagada</strong>. Cualquier
                  ajuste exige justificación obligatoria y genera una entrada inmutable{" "}
                  <span className="mono">COMPLETED_BOOKING_AUDITED_OVERRIDE</span> en{" "}
                  <span className="mono">audit_logs</span>.
                </span>
              </div>
            )}

            <div className="field">
              <label htmlFor="override-status">Estado destino</label>
              <select
                id="override-status"
                className="select"
                value={targetStatus}
                onChange={(e) => setTargetStatus(e.target.value as BookingStatus)}
              >
                {ALL_STATUSES.map((st) => (
                  <option key={st} value={st}>
                    {bookingStatusLabel(st)}
                  </option>
                ))}
              </select>
            </div>

            <div className="field">
              <label htmlFor="override-reason">
                Motivo obligatorio para auditoría (mín. 10 caracteres)
              </label>
              <textarea
                id="override-reason"
                className="textarea"
                required
                minLength={10}
                placeholder="Describe el motivo verificado de la intervención administrativa…"
                value={overrideReason}
                onChange={(e) => setOverrideReason(e.target.value)}
              />
            </div>

            <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
              <button
                type="button"
                className="btn"
                onClick={() => setOverrideModal(null)}
              >
                Cancelar
              </button>
              <button type="submit" className="btn btn-gold" disabled={busy}>
                {busy ? "Registrando…" : "Aplicar y auditar"}
              </button>
            </div>
          </form>
        </div>
      )}
    </>
  );
};
