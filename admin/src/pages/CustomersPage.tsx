import React, { useMemo, useState } from "react";
import {
  Ban,
  CheckCircle2,
  RotateCcw,
  Search,
  Shield,
  Trash2,
  X,
} from "lucide-react";
import {
  bookingStatusLabel,
  formatDateTimeEs,
  formatEur,
} from "../lib/adminAnalytics";
import { AdminSnapshot, SanitizedUser } from "../types/admin";

interface CustomersPageProps {
  snapshot: AdminSnapshot;
  onSetSuspension: (
    targetUid: string,
    suspended: boolean,
    reason: string
  ) => Promise<void>;
  onDeleteGdpr: (targetUid: string) => Promise<void>;
}

export const CustomersPage: React.FC<CustomersPageProps> = ({
  snapshot,
  onSetSuspension,
  onDeleteGdpr,
}) => {
  const [statusFilter, setStatusFilter] = useState<"ALL" | "ACTIVE" | "SUSPENDED">("ALL");
  const [search, setSearch] = useState("");
  const [selectedUid, setSelectedUid] = useState<string | null>(null);

  const [suspendModal, setSuspendModal] = useState<{
    user: SanitizedUser;
    suspend: boolean;
  } | null>(null);
  const [suspendReason, setSuspendReason] = useState("");

  const [gdprModalUser, setGdprModalUser] = useState<SanitizedUser | null>(null);
  const [gdprConfirmText, setGdprConfirmText] = useState("");
  const [busy, setBusy] = useState(false);

  const customers = useMemo(
    () => snapshot.users.filter((u) => u.role === "CUSTOMER"),
    [snapshot.users]
  );

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return customers.filter((u) => {
      if (statusFilter === "ACTIVE" && !u.active) return false;
      if (statusFilter === "SUSPENDED" && u.active) return false;
      if (q) {
        const hay = `${u.displayName} ${u.email || ""} ${u.uid}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [customers, statusFilter, search]);

  const selectedUser = useMemo(
    () => customers.find((u) => u.uid === selectedUid) ?? null,
    [customers, selectedUid]
  );

  const userBookings = useMemo(
    () =>
      selectedUser
        ? snapshot.bookings.filter((b) => b.customerId === selectedUser.uid)
        : [],
    [snapshot.bookings, selectedUser]
  );

  const userTickets = useMemo(
    () =>
      selectedUser
        ? snapshot.tickets.filter((t) => t.userId === selectedUser.uid)
        : [],
    [snapshot.tickets, selectedUser]
  );

  const handleConfirmSuspend = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!suspendModal) return;
    setBusy(true);
    try {
      await onSetSuspension(
        suspendModal.user.uid,
        suspendModal.suspend,
        suspendReason.trim()
      );
      setSuspendModal(null);
      setSuspendReason("");
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmGdpr = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!gdprModalUser || gdprConfirmText.trim().toUpperCase() !== "ELIMINAR") return;
    setBusy(true);
    try {
      await onDeleteGdpr(gdprModalUser.uid);
      setGdprModalUser(null);
      setGdprConfirmText("");
      setSelectedUid(null);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <div className="card card-gold" style={{ padding: 14, display: "flex", alignItems: "center", gap: 10 }}>
        <Shield size={18} color="var(--gold)" />
        <span style={{ fontSize: 12.5, color: "var(--text-secondary)" }}>
          <strong>Protección de privacidad RGPD:</strong> Esta vista nunca almacena ni
          muestra contraseñas, códigos SMS/OTP ni numeraciones completas de tarjetas.
        </span>
      </div>

      <div className="card">
        <div className="toolbar" style={{ marginBottom: 16 }}>
          <div className="filter-group">
            {(["ALL", "ACTIVE", "SUSPENDED"] as const).map((st) => (
              <button
                key={st}
                type="button"
                className={`chip ${statusFilter === st ? "active" : ""}`}
                onClick={() => setStatusFilter(st)}
              >
                {st === "ALL"
                  ? `Todos (${customers.length})`
                  : st === "ACTIVE"
                  ? `Activos (${customers.filter((u) => u.active).length})`
                  : `Suspendidos (${customers.filter((u) => !u.active).length})`}
              </button>
            ))}
          </div>

          <div className="search-box">
            <Search size={15} />
            <input
              className="input"
              placeholder="Buscar cliente por nombre, email o UID…"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Cliente</th>
                <th>Contacto (enmascarado)</th>
                <th>Teléfono</th>
                <th>Reservas</th>
                <th>Incidencias</th>
                <th>Estado</th>
                <th>Registro</th>
                <th>Acciones</th>
              </tr>
            </thead>
            <tbody>
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={8}>
                    <div className="empty-state">No hay clientes para mostrar.</div>
                  </td>
                </tr>
              ) : (
                filtered.map((user) => {
                  const bkCount = snapshot.bookings.filter(
                    (b) => b.customerId === user.uid
                  ).length;
                  const tkCount = snapshot.tickets.filter(
                    (t) => t.userId === user.uid
                  ).length;
                  return (
                    <tr key={user.uid}>
                      <td>
                        <div style={{ fontWeight: 700 }}>{user.displayName}</div>
                        <div className="mono" style={{ color: "var(--text-muted)" }}>
                          {user.uid.slice(0, 14)}
                        </div>
                      </td>
                      <td>
                        <div>{user.email || "Sin correo"}</div>
                        <div style={{ fontSize: 12, color: "var(--text-muted)" }}>
                          {user.phoneNumberMasked || "Sin teléfono"}
                        </div>
                      </td>
                      <td>
                        {user.phoneVerified ? (
                          <span className="badge badge-emerald">Verificado</span>
                        ) : (
                          <span className="badge badge-muted">Sin verificar</span>
                        )}
                      </td>
                      <td>{bkCount}</td>
                      <td>
                        {tkCount > 0 ? (
                          <span className="badge badge-amber">{tkCount}</span>
                        ) : (
                          "0"
                        )}
                      </td>
                      <td>
                        {user.active ? (
                          <span className="badge badge-emerald">Activo</span>
                        ) : (
                          <span className="badge badge-crimson">Suspendido</span>
                        )}
                      </td>
                      <td style={{ fontSize: 12, color: "var(--text-secondary)" }}>
                        {formatDateTimeEs(user.createdAtMs)}
                      </td>
                      <td>
                        <button
                          type="button"
                          className="btn btn-sm"
                          onClick={() => setSelectedUid(user.uid)}
                        >
                          Gestionar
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

      {/* Customer Detail Drawer */}
      {selectedUser && (
        <div className="overlay-backdrop" onClick={() => setSelectedUid(null)}>
          <div className="drawer-panel" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-header">
              <div>
                <h2 style={{ margin: 0, fontSize: 18 }}>{selectedUser.displayName}</h2>
                <div style={{ fontSize: 12.5, color: "var(--text-secondary)" }}>
                  {selectedUser.email || "Sin email"} ·{" "}
                  {selectedUser.phoneNumberMasked || "Sin teléfono"}
                </div>
              </div>
              <button
                type="button"
                className="btn btn-sm"
                aria-label="Cerrar ficha cliente"
                onClick={() => setSelectedUid(null)}
              >
                <X size={16} />
              </button>
            </div>

            <div className="drawer-body">
              <div className="card card-gold" style={{ padding: 15 }}>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 12 }}>
                  <span style={{ fontSize: 13, fontWeight: 700 }}>
                    Acciones administrativas y RGPD
                  </span>
                  <span className={`badge ${selectedUser.active ? "badge-emerald" : "badge-crimson"}`}>
                    {selectedUser.active ? "Cuenta activa" : "Cuenta suspendida"}
                  </span>
                </div>
                <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
                  <button
                    type="button"
                    className={`btn btn-sm ${selectedUser.active ? "btn-amber" : "btn-emerald"}`}
                    onClick={() =>
                      setSuspendModal({
                        user: selectedUser,
                        suspend: selectedUser.active,
                      })
                    }
                  >
                    {selectedUser.active ? <Ban size={14} /> : <RotateCcw size={14} />}
                    {selectedUser.active ? "Suspender cuenta" : "Reactivar cuenta"}
                  </button>

                  <button
                    type="button"
                    className="btn btn-sm btn-crimson"
                    onClick={() => setGdprModalUser(selectedUser)}
                  >
                    <Trash2 size={14} />
                    Ejecutar borrado RGPD (Art. 17)
                  </button>
                </div>
              </div>

              <div className="card" style={{ padding: 15 }}>
                <h3 className="card-title" style={{ marginBottom: 10 }}>
                  Historial de reservas ({userBookings.length})
                </h3>
                {userBookings.length === 0 ? (
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                    Este cliente aún no ha realizado reservas.
                  </div>
                ) : (
                  <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                    {userBookings.map((bk) => (
                      <div
                        key={bk.id}
                        style={{
                          display: "flex",
                          justifyContent: "space-between",
                          padding: "9px 11px",
                          borderRadius: 8,
                          background: "var(--bg-slate)",
                          fontSize: 12.5,
                        }}
                      >
                        <div>
                          <div style={{ fontWeight: 600 }}>
                            {bk.serviceNames.join(", ") || bk.id}
                          </div>
                          <div style={{ color: "var(--text-muted)", fontSize: 11.5 }}>
                            {bk.publicAreaLabel} · {formatDateTimeEs(bk.scheduledAtMs)}
                          </div>
                        </div>
                        <div style={{ textAlign: "right" }}>
                          <div style={{ fontWeight: 700, color: "var(--gold)" }}>
                            {formatEur(bk.totalCents)}
                          </div>
                          <span className="badge badge-muted">
                            {bookingStatusLabel(bk.status)}
                          </span>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              <div className="card" style={{ padding: 15 }}>
                <h3 className="card-title" style={{ marginBottom: 10 }}>
                  Incidencias reportadas ({userTickets.length})
                </h3>
                {userTickets.length === 0 ? (
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                    <CheckCircle2 size={14} style={{ verticalAlign: "middle", marginRight: 6 }} />
                    Sin incidencias abiertas o históricas.
                  </div>
                ) : (
                  <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                    {userTickets.map((tk) => (
                      <div
                        key={tk.id}
                        style={{
                          padding: 10,
                          borderRadius: 8,
                          background: "var(--bg-slate)",
                          fontSize: 12.5,
                        }}
                      >
                        <div style={{ display: "flex", justifyContent: "space-between", marginBottom: 4 }}>
                          <strong>{tk.subject}</strong>
                          <span className="badge badge-amber">{tk.status}</span>
                        </div>
                        <div style={{ color: "var(--text-secondary)" }}>
                          {tk.description}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Suspend / Reactivate Modal */}
      {suspendModal && (
        <div className="modal-backdrop" onClick={() => setSuspendModal(null)}>
          <form
            className="modal-box"
            onClick={(e) => e.stopPropagation()}
            onSubmit={handleConfirmSuspend}
          >
            <h3 style={{ margin: 0, fontSize: 17 }}>
              {suspendModal.suspend ? "Suspender cuenta de cliente" : "Reactivar cuenta"}
            </h3>
            <p style={{ margin: 0, fontSize: 13, color: "var(--text-secondary)" }}>
              Usuario: <strong>{suspendModal.user.displayName}</strong>. Esta acción
              actualiza Firebase Auth (`disabled`), revoca sesiones activas y se registra
              en auditoría.
            </p>
            <div className="field">
              <label htmlFor="cust-suspend-reason">Justificación (mín. 5 caracteres)</label>
              <textarea
                id="cust-suspend-reason"
                className="textarea"
                required
                minLength={5}
                placeholder="Motivo de la suspensión o reactivación…"
                value={suspendReason}
                onChange={(e) => setSuspendReason(e.target.value)}
              />
            </div>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
              <button
                type="button"
                className="btn"
                onClick={() => setSuspendModal(null)}
              >
                Cancelar
              </button>
              <button
                type="submit"
                className={`btn ${suspendModal.suspend ? "btn-crimson" : "btn-emerald"}`}
                disabled={busy}
              >
                {busy ? "Aplicando…" : "Confirmar"}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* GDPR Erasure Confirmation Modal */}
      {gdprModalUser && (
        <div className="modal-backdrop" onClick={() => setGdprModalUser(null)}>
          <form
            className="modal-box"
            onClick={(e) => e.stopPropagation()}
            onSubmit={handleConfirmGdpr}
          >
            <h3 style={{ margin: 0, fontSize: 17, color: "#fca5a5" }}>
              Eliminación definitiva de datos RGPD (Art. 17)
            </h3>
            <p style={{ margin: 0, fontSize: 13, color: "var(--text-secondary)", lineHeight: 1.5 }}>
              Se eliminará permanentemente la cuenta de{" "}
              <strong>{gdprModalUser.displayName}</strong>, sus archivos en Storage,
              direcciones privadas y perfil de Firebase Auth (bloqueado si tiene reservas
              activas). Esta acción es irreversible y queda auditada.
            </p>
            <div className="field">
              <label htmlFor="gdpr-confirm">Escribe ELIMINAR para confirmar</label>
              <input
                id="gdpr-confirm"
                className="input"
                required
                placeholder="ELIMINAR"
                value={gdprConfirmText}
                onChange={(e) => setGdprConfirmText(e.target.value)}
              />
            </div>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
              <button
                type="button"
                className="btn"
                onClick={() => setGdprModalUser(null)}
              >
                Cancelar
              </button>
              <button
                type="submit"
                className="btn btn-crimson"
                disabled={busy || gdprConfirmText.trim().toUpperCase() !== "ELIMINAR"}
              >
                {busy ? "Eliminando…" : "Ejecutar borrado RGPD"}
              </button>
            </div>
          </form>
        </div>
      )}
    </>
  );
};
