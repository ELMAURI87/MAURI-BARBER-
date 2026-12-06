import React, { useMemo, useState } from "react";
import {
  CheckCircle2,
  ExternalLink,
  FileCheck2,
  Image as ImageIcon,
  PauseCircle,
  RotateCcw,
  Search,
  Star,
  X,
  XCircle,
} from "lucide-react";
import {
  bookingStatusLabel,
  formatDateTimeEs,
  formatEur,
} from "../lib/adminAnalytics";
import {
  AdminSnapshot,
  BarberApprovalStatus,
  BarberProfile,
  BarberVerificationDocument,
} from "../types/admin";

interface BarbersPageProps {
  snapshot: AdminSnapshot;
  onBarberDecision: (
    barberId: string,
    decision: "APPROVED" | "REJECTED" | "SUSPENDED",
    reason?: string
  ) => Promise<void>;
  onLoadBarberDocs: (barberId: string) => Promise<BarberVerificationDocument[]>;
}

const STATUS_BADGE: Record<BarberApprovalStatus, { label: string; cls: string }> = {
  PENDING: { label: "Pendiente", cls: "badge-amber" },
  APPROVED: { label: "Aprobado", cls: "badge-emerald" },
  REJECTED: { label: "Rechazado", cls: "badge-crimson" },
  SUSPENDED: { label: "Suspendido", cls: "badge-crimson" },
};

export const BarbersPage: React.FC<BarbersPageProps> = ({
  snapshot,
  onBarberDecision,
  onLoadBarberDocs,
}) => {
  const [statusFilter, setStatusFilter] = useState<"ALL" | BarberApprovalStatus>("ALL");
  const [cityFilter, setCityFilter] = useState<string>("ALL");
  const [search, setSearch] = useState("");
  const [selectedBarberId, setSelectedBarberId] = useState<string | null>(null);

  const [docsLoading, setDocsLoading] = useState(false);
  const [docsByBarber, setDocsByBarber] = useState<
    Record<string, BarberVerificationDocument[]>
  >({});

  const [decisionModal, setDecisionModal] = useState<{
    barber: BarberProfile;
    decision: "APPROVED" | "REJECTED" | "SUSPENDED";
  } | null>(null);
  const [decisionReason, setDecisionReason] = useState("");
  const [busy, setBusy] = useState(false);

  const cities = useMemo(() => {
    const set = new Set<string>();
    for (const b of snapshot.barbers) {
      if (b.city) set.add(b.city);
    }
    return Array.from(set).sort();
  }, [snapshot.barbers]);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return snapshot.barbers.filter((b) => {
      if (statusFilter !== "ALL" && b.approvalStatus !== statusFilter) return false;
      if (cityFilter !== "ALL" && b.city !== cityFilter) return false;
      if (q) {
        const hay = `${b.displayName} ${b.businessName || ""} ${b.city || ""} ${
          b.workZone || ""
        } ${b.id}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [snapshot.barbers, statusFilter, cityFilter, search]);

  const selectedBarber = useMemo(
    () => snapshot.barbers.find((b) => b.id === selectedBarberId) ?? null,
    [snapshot.barbers, selectedBarberId]
  );

  const serviceMap = useMemo(() => {
    const map = new Map(snapshot.services.map((s) => [s.id, s]));
    return map;
  }, [snapshot.services]);

  const barberReviews = useMemo(
    () =>
      selectedBarber
        ? snapshot.reviews.filter((r) => r.barberId === selectedBarber.id)
        : [],
    [snapshot.reviews, selectedBarber]
  );

  const barberBookings = useMemo(
    () =>
      selectedBarber
        ? snapshot.bookings.filter((bk) => bk.barberId === selectedBarber.id)
        : [],
    [snapshot.bookings, selectedBarber]
  );

  const handleLoadDocs = async (barberId: string) => {
    setDocsLoading(true);
    try {
      const list = await onLoadBarberDocs(barberId);
      setDocsByBarber((prev) => ({ ...prev, [barberId]: list }));
    } finally {
      setDocsLoading(false);
    }
  };

  const handleConfirmDecision = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!decisionModal) return;
    setBusy(true);
    try {
      await onBarberDecision(
        decisionModal.barber.id,
        decisionModal.decision,
        decisionReason.trim() || undefined
      );
      setDecisionModal(null);
      setDecisionReason("");
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <div className="card">
        <div className="toolbar" style={{ marginBottom: 16 }}>
          <div className="filter-group">
            {(["ALL", "PENDING", "APPROVED", "REJECTED", "SUSPENDED"] as const).map(
              (st) => (
                <button
                  key={st}
                  type="button"
                  className={`chip ${statusFilter === st ? "active" : ""}`}
                  onClick={() => setStatusFilter(st)}
                >
                  {st === "ALL"
                    ? `Todos (${snapshot.barbers.length})`
                    : `${STATUS_BADGE[st].label} (${
                        snapshot.barbers.filter((b) => b.approvalStatus === st).length
                      })`}
                </button>
              )
            )}
          </div>

          <div className="filter-group">
            <select
              className="select"
              aria-label="Filtrar por ciudad"
              value={cityFilter}
              onChange={(e) => setCityFilter(e.target.value)}
            >
              <option value="ALL">Todas las ciudades</option>
              {cities.map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </select>

            <div className="search-box">
              <Search size={15} />
              <input
                className="input"
                placeholder="Buscar barbero, negocio o zona…"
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
                <th>Profesional</th>
                <th>Ciudad y Zona</th>
                <th>Modalidad / Radio</th>
                <th>Estado</th>
                <th>Conexión</th>
                <th>Valoración</th>
                <th>Stripe</th>
                <th>Acciones</th>
              </tr>
            </thead>
            <tbody>
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={8}>
                    <div className="empty-state">
                      No hay barberos que coincidan con el filtro actual.
                    </div>
                  </td>
                </tr>
              ) : (
                filtered.map((barber) => {
                  const stMeta = STATUS_BADGE[barber.approvalStatus];
                  const live = snapshot.liveLocations[barber.id];
                  const isOnline = live ? live.online : barber.online;
                  return (
                    <tr key={barber.id}>
                      <td>
                        <div style={{ fontWeight: 700 }}>{barber.displayName}</div>
                        <div style={{ fontSize: 12, color: "var(--text-secondary)" }}>
                          {barber.businessName || "Autónomo"}
                        </div>
                      </td>
                      <td>
                        <div>{barber.city || "—"}</div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>
                          {barber.workZone || "Sin zona definida"}
                        </div>
                      </td>
                      <td>
                        <div style={{ display: "flex", gap: 4, flexWrap: "wrap" }}>
                          {barber.serviceModes.map((m) => (
                            <span key={m} className="badge badge-muted">
                              {m === "HOME" ? "Domicilio" : "Local"}
                            </span>
                          ))}
                        </div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)", marginTop: 3 }}>
                          Radio: {barber.maxRadiusKm} km
                        </div>
                      </td>
                      <td>
                        <span className={`badge ${stMeta.cls}`}>{stMeta.label}</span>
                      </td>
                      <td>
                        {isOnline ? (
                          <span className="badge badge-emerald">
                            {barber.activeBookingId ? "En servicio" : "Disponible"}
                          </span>
                        ) : (
                          <span className="badge badge-muted">Desconectado</span>
                        )}
                      </td>
                      <td>
                        <span style={{ display: "inline-flex", alignItems: "center", gap: 4, fontWeight: 700 }}>
                          <Star size={14} color="var(--gold)" fill="var(--gold)" />
                          {barber.ratingAvg.toFixed(2)}
                        </span>
                        <span style={{ fontSize: 11.5, color: "var(--text-muted)", marginLeft: 4 }}>
                          ({barber.ratingCount})
                        </span>
                      </td>
                      <td>
                        {barber.stripePayoutsEnabled ? (
                          <span className="badge badge-emerald">Cobros activos</span>
                        ) : barber.stripeOnboardingComplete ? (
                          <span className="badge badge-amber">En verificación</span>
                        ) : (
                          <span className="badge badge-muted">Pendiente</span>
                        )}
                      </td>
                      <td>
                        <div style={{ display: "flex", gap: 6, flexWrap: "wrap" }}>
                          <button
                            type="button"
                            className="btn btn-sm"
                            onClick={() => setSelectedBarberId(barber.id)}
                          >
                            Expediente
                          </button>
                          {barber.approvalStatus === "PENDING" && (
                            <button
                              type="button"
                              className="btn btn-sm btn-emerald"
                              onClick={() =>
                                setDecisionModal({ barber, decision: "APPROVED" })
                              }
                            >
                              Aprobar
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
        </div>
      </div>

      {/* Barber Detail Slide-Over Drawer */}
      {selectedBarber && (
        <div
          className="overlay-backdrop"
          onClick={() => setSelectedBarberId(null)}
        >
          <div className="drawer-panel" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-header">
              <div>
                <h2 style={{ margin: 0, fontSize: 18, color: "var(--ivory)" }}>
                  {selectedBarber.displayName}
                </h2>
                <div style={{ fontSize: 12.5, color: "var(--text-secondary)" }}>
                  {selectedBarber.businessName || "Profesional independiente"} ·{" "}
                  <span className="mono">{selectedBarber.id}</span>
                </div>
              </div>
              <button
                type="button"
                className="btn btn-sm"
                aria-label="Cerrar ficha"
                onClick={() => setSelectedBarberId(null)}
              >
                <X size={16} />
              </button>
            </div>

            <div className="drawer-body">
              {/* Moderation Controls */}
              <div className="card card-gold" style={{ padding: 15 }}>
                <div
                  style={{
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "space-between",
                    marginBottom: 12,
                  }}
                >
                  <span style={{ fontSize: 13, fontWeight: 700 }}>
                    Control de cuenta profesional (Servidor + Auditoría)
                  </span>
                  <span
                    className={`badge ${STATUS_BADGE[selectedBarber.approvalStatus].cls}`}
                  >
                    {STATUS_BADGE[selectedBarber.approvalStatus].label}
                  </span>
                </div>

                <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
                  {selectedBarber.approvalStatus !== "APPROVED" && (
                    <button
                      type="button"
                      className="btn btn-sm btn-emerald"
                      onClick={() =>
                        setDecisionModal({
                          barber: selectedBarber,
                          decision: "APPROVED",
                        })
                      }
                    >
                      {selectedBarber.approvalStatus === "SUSPENDED" ? (
                        <RotateCcw size={14} />
                      ) : (
                        <CheckCircle2 size={14} />
                      )}
                      {selectedBarber.approvalStatus === "SUSPENDED"
                        ? "Reactivar"
                        : "Aprobar"}
                    </button>
                  )}

                  {selectedBarber.approvalStatus === "PENDING" && (
                    <button
                      type="button"
                      className="btn btn-sm btn-crimson"
                      onClick={() =>
                        setDecisionModal({
                          barber: selectedBarber,
                          decision: "REJECTED",
                        })
                      }
                    >
                      <XCircle size={14} />
                      Rechazar solicitud
                    </button>
                  )}

                  {selectedBarber.approvalStatus === "APPROVED" && (
                    <button
                      type="button"
                      className="btn btn-sm btn-crimson"
                      onClick={() =>
                        setDecisionModal({
                          barber: selectedBarber,
                          decision: "SUSPENDED",
                        })
                      }
                    >
                      <PauseCircle size={14} />
                      Suspender cuenta
                    </button>
                  )}
                </div>
              </div>

              {/* Bio & Verification Note */}
              <div className="card" style={{ padding: 15 }}>
                <h3 className="card-title" style={{ marginBottom: 10 }}>
                  Perfil y nota administrativa
                </h3>
                <p style={{ margin: "0 0 10px", fontSize: 13, color: "var(--text-secondary)", lineHeight: 1.5 }}>
                  {selectedBarber.bio || "Sin descripción profesional."}
                </p>
                <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 10, fontSize: 12.5 }}>
                  <div>
                    <span style={{ color: "var(--text-muted)" }}>Ciudad:</span>{" "}
                    <strong>{selectedBarber.city || "—"}</strong>
                  </div>
                  <div>
                    <span style={{ color: "var(--text-muted)" }}>Zona:</span>{" "}
                    <strong>{selectedBarber.workZone || "—"}</strong>
                  </div>
                  <div>
                    <span style={{ color: "var(--text-muted)" }}>Experiencia:</span>{" "}
                    <strong>
                      {selectedBarber.yearsExperience !== null
                        ? `${selectedBarber.yearsExperience} años`
                        : "—"}
                    </strong>
                  </div>
                  <div>
                    <span style={{ color: "var(--text-muted)" }}>Alta:</span>{" "}
                    <strong>{formatDateTimeEs(selectedBarber.createdAtMs)}</strong>
                  </div>
                </div>
                {selectedBarber.verificationNote && (
                  <div
                    style={{
                      marginTop: 10,
                      padding: 10,
                      borderRadius: 8,
                      background: "var(--bg-slate)",
                      fontSize: 12.5,
                      color: "var(--ivory)",
                    }}
                  >
                    <strong>Verificación administrativa:</strong>{" "}
                    {selectedBarber.verificationNote}
                  </div>
                )}
              </div>

              {/* Verification Documents */}
              <div className="card" style={{ padding: 15 }}>
                <div className="card-header" style={{ marginBottom: 10 }}>
                  <h3 className="card-title">
                    <FileCheck2 size={16} color="var(--gold)" />
                    Documentos privados de verificación
                  </h3>
                  <button
                    type="button"
                    className="btn btn-sm"
                    disabled={docsLoading}
                    onClick={() => handleLoadDocs(selectedBarber.id)}
                  >
                    {docsLoading ? "Generando enlaces…" : "Consultar documentos"}
                  </button>
                </div>

                {docsByBarber[selectedBarber.id] ? (
                  docsByBarber[selectedBarber.id].length === 0 ? (
                    <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                      No se encontraron archivos en{" "}
                      <span className="mono">
                        barbers/{selectedBarber.id}/verification/
                      </span>
                      .
                    </div>
                  ) : (
                    <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                      {docsByBarber[selectedBarber.id].map((docItem) => (
                        <a
                          key={docItem.name}
                          href={docItem.signedUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          style={{
                            display: "flex",
                            alignItems: "center",
                            justifyContent: "space-between",
                            padding: "9px 12px",
                            borderRadius: 8,
                            background: "var(--bg-slate)",
                            border: "1px solid var(--border-subtle)",
                            fontSize: 12.5,
                          }}
                        >
                          <span>{docItem.name}</span>
                          <ExternalLink size={14} />
                        </a>
                      ))}
                    </div>
                  )
                ) : (
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                    Los enlaces firmados (caducidad 15 min) se solicitan al backend y quedan
                    registrados en auditoría.
                  </div>
                )}
              </div>

              {/* Portfolio Photos */}
              <div className="card" style={{ padding: 15 }}>
                <h3 className="card-title" style={{ marginBottom: 10 }}>
                  <ImageIcon size={16} color="var(--gold)" />
                  Fotografías de trabajos ({selectedBarber.portfolioUrls.length})
                </h3>
                {selectedBarber.portfolioUrls.length === 0 ? (
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                    Sin fotografías de portafolio cargadas.
                  </div>
                ) : (
                  <div className="photo-grid">
                    {selectedBarber.portfolioUrls.map((url, idx) => (
                      <a
                        key={`${url}_${idx}`}
                        href={url}
                        target="_blank"
                        rel="noopener noreferrer"
                      >
                        <img
                          src={url}
                          alt={`Trabajo ${idx + 1} de ${selectedBarber.displayName}`}
                          className="photo-thumb"
                        />
                      </a>
                    ))}
                  </div>
                )}
              </div>

              {/* Services & Tariffs */}
              <div className="card" style={{ padding: 15 }}>
                <h3 className="card-title" style={{ marginBottom: 10 }}>
                  Servicios y tarifas ({selectedBarber.serviceIds.length})
                </h3>
                {selectedBarber.serviceIds.length === 0 ? (
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                    Sin servicios configurados.
                  </div>
                ) : (
                  <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                    {selectedBarber.serviceIds.map((sid) => {
                      const catalog = serviceMap.get(sid);
                      const price =
                        selectedBarber.customServicePrices[sid] ??
                        catalog?.basePriceCents ??
                        0;
                      const dur =
                        selectedBarber.customServiceDurations[sid] ??
                        catalog?.durationMinutes ??
                        30;
                      return (
                        <div
                          key={sid}
                          style={{
                            display: "flex",
                            justifyContent: "space-between",
                            padding: "8px 10px",
                            borderRadius: 8,
                            background: "var(--bg-slate)",
                            fontSize: 13,
                          }}
                        >
                          <span>{catalog?.name || sid}</span>
                          <span style={{ color: "var(--gold)", fontWeight: 700 }}>
                            {formatEur(price)} · {dur} min
                          </span>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>

              {/* Reviews */}
              <div className="card" style={{ padding: 15 }}>
                <h3 className="card-title" style={{ marginBottom: 10 }}>
                  Valoraciones recibidas ({barberReviews.length})
                </h3>
                {barberReviews.length === 0 ? (
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                    Aún no tiene valoraciones verificadas.
                  </div>
                ) : (
                  <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                    {barberReviews.slice(0, 6).map((rev) => (
                      <div
                        key={rev.id}
                        style={{
                          padding: 10,
                          borderRadius: 8,
                          background: "var(--bg-slate)",
                          fontSize: 12.5,
                        }}
                      >
                        <div style={{ display: "flex", justifyContent: "space-between", marginBottom: 4 }}>
                          <strong style={{ color: "var(--gold)" }}>
                            {"★".repeat(rev.rating)} ({rev.rating}/5)
                          </strong>
                          <span style={{ color: "var(--text-muted)" }}>
                            {formatDateTimeEs(rev.createdAtMs)}
                          </span>
                        </div>
                        <div style={{ color: "var(--text-secondary)" }}>
                          {rev.comment || "Sin comentario."}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Booking History */}
              <div className="card" style={{ padding: 15 }}>
                <h3 className="card-title" style={{ marginBottom: 10 }}>
                  Historial de reservas ({barberBookings.length})
                </h3>
                {barberBookings.length === 0 ? (
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                    Sin reservas registradas para este profesional.
                  </div>
                ) : (
                  <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                    {barberBookings.slice(0, 8).map((bk) => (
                      <div
                        key={bk.id}
                        style={{
                          display: "flex",
                          justifyContent: "space-between",
                          alignItems: "center",
                          padding: "8px 10px",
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
            </div>
          </div>
        </div>
      )}

      {/* Decision Confirmation Modal */}
      {decisionModal && (
        <div className="modal-backdrop" onClick={() => setDecisionModal(null)}>
          <form
            className="modal-box"
            onClick={(e) => e.stopPropagation()}
            onSubmit={handleConfirmDecision}
          >
            <h3 style={{ margin: 0, fontSize: 17 }}>
              Confirmar acción:{" "}
              <span style={{ color: "var(--gold)" }}>
                {decisionModal.decision === "APPROVED"
                  ? "Aprobar / Reactivar barbero"
                  : decisionModal.decision === "REJECTED"
                  ? "Rechazar solicitud"
                  : "Suspender barbero"}
              </span>
            </h3>
            <p style={{ margin: 0, fontSize: 13, color: "var(--text-secondary)" }}>
              Profesional: <strong>{decisionModal.barber.displayName}</strong>. El cambio
              sincronizará los Custom Claims de Firebase Auth, notificará al profesional y
              quedará en la auditoría.
            </p>
            <div className="field">
              <label htmlFor="barber-reason">
                Motivo administrativo{" "}
                {decisionModal.decision !== "APPROVED" ? "(obligatorio)" : "(opcional)"}
              </label>
              <textarea
                id="barber-reason"
                className="textarea"
                required={decisionModal.decision !== "APPROVED"}
                minLength={decisionModal.decision !== "APPROVED" ? 6 : 0}
                placeholder="Ej: Documentación RETA verificada / Incumplimiento reiterado de citas…"
                value={decisionReason}
                onChange={(e) => setDecisionReason(e.target.value)}
              />
            </div>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
              <button
                type="button"
                className="btn"
                onClick={() => setDecisionModal(null)}
              >
                Cancelar
              </button>
              <button
                type="submit"
                className={`btn ${
                  decisionModal.decision === "APPROVED" ? "btn-gold" : "btn-crimson"
                }`}
                disabled={busy}
              >
                {busy ? "Procesando…" : "Confirmar en servidor"}
              </button>
            </div>
          </form>
        </div>
      )}
    </>
  );
};
