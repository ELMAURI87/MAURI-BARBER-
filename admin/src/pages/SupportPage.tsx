import React, { useMemo, useState } from "react";
import { LifeBuoy, Save, Search, UserCheck, X } from "lucide-react";
import { formatDateTimeEs } from "../lib/adminAnalytics";
import {
  AdminSnapshot,
  SupportTicket,
  TicketCategory,
  TicketPriority,
  TicketStatus,
} from "../types/admin";

interface SupportPageProps {
  snapshot: AdminSnapshot;
  onUpdateTicket: (payload: {
    ticketId: string;
    status: TicketStatus;
    priority: TicketPriority;
    assignedTo: string | null;
    issueSubtype: string | null;
    adminNotes: string | null;
  }) => Promise<void>;
}

const SUBTYPE_LABELS: Record<string, string> = {
  CLAIM: "Reclamación de servicio",
  PAYMENT_ISSUE: "Problema de pago",
  BARBER_NO_SHOW: "Ausencia del profesional",
  CANCELLATION: "Cancelación disputada",
  LOCATION_ISSUE: "Problema de ubicación/GPS",
  REFUND_REQUEST: "Solicitud de devolución",
};

const PRIORITY_BADGE: Record<TicketPriority, string> = {
  LOW: "badge-muted",
  MEDIUM: "badge-sky",
  HIGH: "badge-amber",
  URGENT: "badge-crimson",
};

export const SupportPage: React.FC<SupportPageProps> = ({
  snapshot,
  onUpdateTicket,
}) => {
  const [statusFilter, setStatusFilter] = useState<"ALL" | TicketStatus>("ALL");
  const [categoryFilter, setCategoryFilter] = useState<"ALL" | TicketCategory>("ALL");
  const [search, setSearch] = useState("");
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const [editStatus, setEditStatus] = useState<TicketStatus>("IN_PROGRESS");
  const [editPriority, setEditPriority] = useState<TicketPriority>("MEDIUM");
  const [editSubtype, setEditSubtype] = useState("CLAIM");
  const [editAssignedTo, setEditAssignedTo] = useState("");
  const [editNotes, setEditNotes] = useState("");
  const [busy, setBusy] = useState(false);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return snapshot.tickets.filter((tk) => {
      if (statusFilter !== "ALL" && tk.status !== statusFilter) return false;
      if (categoryFilter !== "ALL" && tk.category !== categoryFilter) return false;
      if (q) {
        const hay = `${tk.id} ${tk.subject} ${tk.description} ${tk.assignedTo || ""} ${
          tk.bookingId || ""
        }`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [snapshot.tickets, statusFilter, categoryFilter, search]);

  const selectedTicket = useMemo(
    () => snapshot.tickets.find((t) => t.id === selectedId) ?? null,
    [snapshot.tickets, selectedId]
  );

  const openTicketDrawer = (tk: SupportTicket) => {
    setSelectedId(tk.id);
    setEditStatus(tk.status);
    setEditPriority(tk.priority);
    setEditSubtype(tk.issueSubtype || "CLAIM");
    setEditAssignedTo(tk.assignedTo || "");
    setEditNotes(tk.adminNotes || "");
  };

  const handleSaveTicket = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedTicket) return;
    setBusy(true);
    try {
      await onUpdateTicket({
        ticketId: selectedTicket.id,
        status: editStatus,
        priority: editPriority,
        assignedTo: editAssignedTo.trim() || null,
        issueSubtype: editSubtype || null,
        adminNotes: editNotes.trim() || null,
      });
      setSelectedId(null);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <div className="card">
        <div className="toolbar" style={{ marginBottom: 16 }}>
          <div className="filter-group">
            {(["ALL", "OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED"] as const).map(
              (st) => (
                <button
                  key={st}
                  type="button"
                  className={`chip ${statusFilter === st ? "active" : ""}`}
                  onClick={() => setStatusFilter(st)}
                >
                  {st === "ALL" ? "Todas" : st}
                </button>
              )
            )}
          </div>

          <div className="filter-group">
            <select
              className="select"
              aria-label="Filtrar categoría"
              value={categoryFilter}
              onChange={(e) =>
                setCategoryFilter(e.target.value as "ALL" | TicketCategory)
              }
            >
              <option value="ALL">Todas las categorías</option>
              <option value="BOOKING">Reservas / Ubicación</option>
              <option value="PAYMENT">Pagos / Devoluciones</option>
              <option value="SAFETY">Ausencia / Seguridad</option>
              <option value="ACCOUNT">Cuenta / RGPD</option>
              <option value="OTHER">Otros</option>
            </select>

            <div className="search-box">
              <Search size={15} />
              <input
                className="input"
                placeholder="Buscar incidencia, reserva o responsable…"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>
          </div>
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Asunto y Tipo</th>
                <th>Categoría</th>
                <th>Prioridad</th>
                <th>Estado</th>
                <th>Responsable</th>
                <th>Actualizado</th>
                <th>Gestión</th>
              </tr>
            </thead>
            <tbody>
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={7}>
                    <div className="empty-state">
                      <LifeBuoy size={26} />
                      <div>Sin incidencias en esta vista.</div>
                    </div>
                  </td>
                </tr>
              ) : (
                filtered.map((tk) => (
                  <tr key={tk.id}>
                    <td>
                      <div style={{ fontWeight: 700 }}>{tk.subject}</div>
                      <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>
                        {tk.issueSubtype ? SUBTYPE_LABELS[tk.issueSubtype] || tk.issueSubtype : "General"}
                        {tk.bookingId ? ` · Reserva ${tk.bookingId.slice(0, 10)}` : ""}
                      </div>
                    </td>
                    <td>
                      <span className="badge badge-muted">{tk.category}</span>
                    </td>
                    <td>
                      <span className={`badge ${PRIORITY_BADGE[tk.priority]}`}>
                        {tk.priority}
                      </span>
                    </td>
                    <td>
                      <span
                        className={`badge ${
                          tk.status === "RESOLVED" || tk.status === "CLOSED"
                            ? "badge-emerald"
                            : tk.status === "IN_PROGRESS"
                            ? "badge-gold"
                            : "badge-amber"
                        }`}
                      >
                        {tk.status}
                      </span>
                    </td>
                    <td style={{ fontSize: 12.5 }}>
                      {tk.assignedTo ? (
                        <span style={{ display: "inline-flex", alignItems: "center", gap: 5 }}>
                          <UserCheck size={13} color="var(--gold)" />
                          {tk.assignedTo}
                        </span>
                      ) : (
                        <span style={{ color: "var(--text-muted)" }}>Sin asignar</span>
                      )}
                    </td>
                    <td style={{ fontSize: 12, whiteSpace: "nowrap" }}>
                      {formatDateTimeEs(tk.updatedAtMs)}
                    </td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-sm btn-gold"
                        onClick={() => openTicketDrawer(tk)}
                      >
                        Resolver
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {selectedTicket && (
        <div className="overlay-backdrop" onClick={() => setSelectedId(null)}>
          <div className="drawer-panel" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-header">
              <div>
                <h2 style={{ margin: 0, fontSize: 17 }}>{selectedTicket.subject}</h2>
                <div className="mono" style={{ color: "var(--text-muted)" }}>
                  Ticket {selectedTicket.id} · Usuario {selectedTicket.userId}
                </div>
              </div>
              <button
                type="button"
                className="btn btn-sm"
                aria-label="Cerrar incidencia"
                onClick={() => setSelectedId(null)}
              >
                <X size={16} />
              </button>
            </div>

            <form className="drawer-body" onSubmit={handleSaveTicket}>
              <div className="card" style={{ padding: 14 }}>
                <div style={{ fontSize: 12, color: "var(--text-muted)", marginBottom: 6 }}>
                  Descripción reportada ({formatDateTimeEs(selectedTicket.createdAtMs)})
                </div>
                <div style={{ fontSize: 13.5, lineHeight: 1.55 }}>
                  {selectedTicket.description}
                </div>
              </div>

              <div className="grid-2">
                <div className="field">
                  <label htmlFor="tk-status">Estado de resolución</label>
                  <select
                    id="tk-status"
                    className="select"
                    value={editStatus}
                    onChange={(e) => setEditStatus(e.target.value as TicketStatus)}
                  >
                    <option value="OPEN">OPEN — Abierta</option>
                    <option value="IN_PROGRESS">IN_PROGRESS — En gestión</option>
                    <option value="RESOLVED">RESOLVED — Resuelta</option>
                    <option value="CLOSED">CLOSED — Cerrada</option>
                  </select>
                </div>

                <div className="field">
                  <label htmlFor="tk-priority">Prioridad</label>
                  <select
                    id="tk-priority"
                    className="select"
                    value={editPriority}
                    onChange={(e) => setEditPriority(e.target.value as TicketPriority)}
                  >
                    <option value="LOW">LOW</option>
                    <option value="MEDIUM">MEDIUM</option>
                    <option value="HIGH">HIGH</option>
                    <option value="URGENT">URGENT</option>
                  </select>
                </div>
              </div>

              <div className="field">
                <label htmlFor="tk-subtype">Tipología de incidencia</label>
                <select
                  id="tk-subtype"
                  className="select"
                  value={editSubtype}
                  onChange={(e) => setEditSubtype(e.target.value)}
                >
                  {Object.entries(SUBTYPE_LABELS).map(([k, label]) => (
                    <option key={k} value={k}>
                      {label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="field">
                <label htmlFor="tk-assignee">Responsable asignado (email o agente)</label>
                <input
                  id="tk-assignee"
                  className="input"
                  placeholder="operaciones@mauribarber.es"
                  value={editAssignedTo}
                  onChange={(e) => setEditAssignedTo(e.target.value)}
                />
              </div>

              <div className="field">
                <label htmlFor="tk-notes">Notas internas y resolución</label>
                <textarea
                  id="tk-notes"
                  className="textarea"
                  placeholder="Detalle de la investigación, contacto con cliente/barbero o devolución…"
                  value={editNotes}
                  onChange={(e) => setEditNotes(e.target.value)}
                />
              </div>

              <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
                <button
                  type="button"
                  className="btn"
                  onClick={() => setSelectedId(null)}
                >
                  Cancelar
                </button>
                <button type="submit" className="btn btn-gold" disabled={busy}>
                  <Save size={14} />
                  {busy ? "Guardando…" : "Guardar resolución auditada"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
};
