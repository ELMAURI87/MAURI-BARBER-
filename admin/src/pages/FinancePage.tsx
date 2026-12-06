import React, { useMemo, useState } from "react";
import {
  Banknote,
  CreditCard,
  Euro,
  Landmark,
  Percent,
  Plus,
  RotateCcw,
  Save,
  Shield,
  Tag,
  Trash2,
} from "lucide-react";
import {
  computeDashboardMetrics,
  formatDateTimeEs,
  formatEur,
} from "../lib/adminAnalytics";
import {
  AdminSnapshot,
  PaymentRecord,
  PlatformSettingsConfig,
  PromotionConfig,
} from "../types/admin";

interface FinancePageProps {
  snapshot: AdminSnapshot;
  onSaveSettings: (next: PlatformSettingsConfig) => Promise<void>;
  onIssueRefund: (
    paymentId: string,
    amountCents: number | undefined,
    reason: string
  ) => Promise<void>;
}

export const FinancePage: React.FC<FinancePageProps> = ({
  snapshot,
  onSaveSettings,
  onIssueRefund,
}) => {
  const metrics = useMemo(() => computeDashboardMetrics(snapshot), [snapshot]);

  const [commissionPct, setCommissionPct] = useState(
    (snapshot.settings.platformCommissionBps / 100).toFixed(1)
  );
  const [homeFeeEur, setHomeFeeEur] = useState(
    (snapshot.settings.homeServiceFeeCents / 100).toFixed(2)
  );
  const [minPriceEur, setMinPriceEur] = useState(
    (snapshot.settings.minServicePriceCents / 100).toFixed(2)
  );
  const [promotions, setPromotions] = useState<PromotionConfig[]>(
    snapshot.settings.promotions
  );
  const [newPromoCode, setNewPromoCode] = useState("");
  const [newPromoDesc, setNewPromoDesc] = useState("");
  const [newPromoDiscount, setNewPromoDiscount] = useState("10");

  const [methodFilter, setMethodFilter] = useState<"ALL" | "CARD" | "CASH" | "REFUNDED">(
    "ALL"
  );
  const [refundTarget, setRefundTarget] = useState<PaymentRecord | null>(null);
  const [refundAmountEur, setRefundAmountEur] = useState("");
  const [refundReason, setRefundReason] = useState("");
  const [busy, setBusy] = useState(false);

  const totalRefundedCents = useMemo(
    () => snapshot.payments.reduce((sum, p) => sum + (p.refundedAmountCents || 0), 0),
    [snapshot.payments]
  );

  const filteredPayments = useMemo(() => {
    return snapshot.payments.filter((p) => {
      if (methodFilter === "CARD") return p.method === "CARD";
      if (methodFilter === "CASH") return p.method === "CASH";
      if (methodFilter === "REFUNDED") {
        return p.status === "REFUNDED" || p.status === "PARTIALLY_REFUNDED";
      }
      return true;
    });
  }, [snapshot.payments, methodFilter]);

  const handleSaveEconomicConfig = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      const bps = Math.round(Math.max(0, Math.min(50, Number(commissionPct) || 0)) * 100);
      const homeCents = Math.round(Math.max(0, Math.min(100, Number(homeFeeEur) || 0)) * 100);
      const minCents = Math.round(Math.max(1, Math.min(500, Number(minPriceEur) || 12)) * 100);
      await onSaveSettings({
        ...snapshot.settings,
        platformCommissionBps: bps,
        homeServiceFeeCents: homeCents,
        minServicePriceCents: minCents,
        promotions,
      });
    } finally {
      setBusy(false);
    }
  };

  const handleAddPromo = () => {
    const code = newPromoCode.trim().toUpperCase();
    const desc = newPromoDesc.trim();
    const pct = Math.max(1, Math.min(80, parseInt(newPromoDiscount, 10) || 10));
    if (code.length < 2 || desc.length < 2) return;
    setPromotions((prev) => [
      ...prev,
      {
        id: `promo_${Date.now()}`,
        code,
        description: desc,
        discountPercent: pct,
        active: true,
      },
    ]);
    setNewPromoCode("");
    setNewPromoDesc("");
  };

  const handleOpenRefund = (p: PaymentRecord) => {
    setRefundTarget(p);
    setRefundAmountEur((p.amountCents / 100).toFixed(2));
    setRefundReason("");
  };

  const handleConfirmRefund = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!refundTarget) return;
    setBusy(true);
    try {
      const cents = Math.round((Number(refundAmountEur) || 0) * 100);
      await onIssueRefund(
        refundTarget.id,
        cents > 0 && cents < refundTarget.amountCents ? cents : undefined,
        refundReason.trim()
      );
      setRefundTarget(null);
      setRefundReason("");
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <section className="kpi-grid">
        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Volumen confirmado</span>
            <span className="kpi-icon">
              <Euro size={17} />
            </span>
          </div>
          <div className="kpi-value">{formatEur(metrics.grossRevenueCents)}</div>
          <div className="kpi-hint">Pagos confirmados en EUR</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Comisiones plataforma</span>
            <span className="kpi-icon emerald">
              <Percent size={17} />
            </span>
          </div>
          <div className="kpi-value">{formatEur(metrics.platformCommissionsCents)}</div>
          <div className="kpi-hint">
            Tasa actual {(snapshot.settings.platformCommissionBps / 100).toFixed(1)}%
          </div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Pasarela Online (Stripe)</span>
            <span className="kpi-icon sky">
              <CreditCard size={17} />
            </span>
          </div>
          <div className="kpi-value">{formatEur(metrics.onlineRevenueCents)}</div>
          <div className="kpi-hint">Desactivada · Modo solo efectivo activo</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Pagos en Efectivo</span>
            <span className="kpi-icon amber">
              <Banknote size={17} />
            </span>
          </div>
          <div className="kpi-value">{formatEur(metrics.cashRevenueCents)}</div>
          <div className="kpi-hint">Liquidaciones directas en servicio</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Reembolsos emitidos</span>
            <span className="kpi-icon crimson">
              <RotateCcw size={17} />
            </span>
          </div>
          <div className="kpi-value">{formatEur(totalRefundedCents)}</div>
          <div className="kpi-hint">Todas las devoluciones auditadas</div>
        </div>
      </section>

      {/* Economic Rules + Promotions */}
      <form className="grid-2" onSubmit={handleSaveEconomicConfig}>
        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">Comisiones, tarifas y mínimos (EUR)</h2>
              <p className="card-subtitle">
                Aplicados en el servidor de cálculo de precios y pagos
              </p>
            </div>
            <button type="submit" className="btn btn-sm btn-gold" disabled={busy}>
              <Save size={14} />
              Guardar tarifas
            </button>
          </div>

          <div style={{ display: "grid", gridTemplateColumns: "repeat(3, 1fr)", gap: 12 }}>
            <div className="field">
              <label htmlFor="econ-comm">Comisión plataforma (%)</label>
              <input
                id="econ-comm"
                type="number"
                step="0.5"
                min="0"
                max="50"
                className="input"
                value={commissionPct}
                onChange={(e) => setCommissionPct(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="econ-home">Tarifa desplazamiento (€)</label>
              <input
                id="econ-home"
                type="number"
                step="0.5"
                min="0"
                max="100"
                className="input"
                value={homeFeeEur}
                onChange={(e) => setHomeFeeEur(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="econ-min">Precio mínimo servicio (€)</label>
              <input
                id="econ-min"
                type="number"
                step="1"
                min="1"
                max="500"
                className="input"
                value={minPriceEur}
                onChange={(e) => setMinPriceEur(e.target.value)}
              />
            </div>
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">
                <Tag size={16} color="var(--gold)" />
                Promociones activas ({promotions.length})
              </h2>
              <p className="card-subtitle">Códigos promocionales de campaña</p>
            </div>
          </div>

          <div style={{ display: "grid", gridTemplateColumns: "1fr 1.5fr 80px auto", gap: 8, marginBottom: 12 }}>
            <input
              className="input"
              placeholder="Código (ej. VERANO15)"
              value={newPromoCode}
              onChange={(e) => setNewPromoCode(e.target.value)}
            />
            <input
              className="input"
              placeholder="Descripción"
              value={newPromoDesc}
              onChange={(e) => setNewPromoDesc(e.target.value)}
            />
            <input
              type="number"
              min="1"
              max="80"
              className="input"
              placeholder="%"
              value={newPromoDiscount}
              onChange={(e) => setNewPromoDiscount(e.target.value)}
            />
            <button type="button" className="btn" onClick={handleAddPromo}>
              <Plus size={15} />
            </button>
          </div>

          {promotions.length === 0 ? (
            <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
              Sin promociones configuradas. Añade un código y pulsa “Guardar tarifas”.
            </div>
          ) : (
            <div style={{ display: "flex", flexDirection: "column", gap: 6 }}>
              {promotions.map((promo) => (
                <div
                  key={promo.id}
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
                    <strong className="mono" style={{ color: "var(--gold)" }}>
                      {promo.code}
                    </strong>{" "}
                    · -{promo.discountPercent}% · {promo.description}
                  </div>
                  <div style={{ display: "flex", gap: 6 }}>
                    <button
                      type="button"
                      className={`btn btn-sm ${promo.active ? "btn-emerald" : ""}`}
                      onClick={() =>
                        setPromotions((prev) =>
                          prev.map((x) =>
                            x.id === promo.id ? { ...x, active: !x.active } : x
                          )
                        )
                      }
                    >
                      {promo.active ? "Activa" : "Pausada"}
                    </button>
                    <button
                      type="button"
                      className="btn btn-sm btn-crimson"
                      aria-label="Eliminar promoción"
                      onClick={() =>
                        setPromotions((prev) => prev.filter((x) => x.id !== promo.id))
                      }
                    >
                      <Trash2 size={13} />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </form>

      {/* Payments & Refunds Ledger */}
      <div className="card">
        <div className="card-header">
          <div>
            <h2 className="card-title">Movimientos de pago y reembolsos</h2>
            <p className="card-subtitle">
              Libro confirmado del servidor — los reembolsos siempre generan registro en
              auditoría
            </p>
          </div>
          <div className="filter-group">
            {(["ALL", "CARD", "CASH", "REFUNDED"] as const).map((f) => (
              <button
                key={f}
                type="button"
                className={`chip ${methodFilter === f ? "active" : ""}`}
                onClick={() => setMethodFilter(f)}
              >
                {f === "ALL"
                  ? "Todos"
                  : f === "CARD"
                  ? "Online"
                  : f === "CASH"
                  ? "Efectivo"
                  : "Reembolsados"}
              </button>
            ))}
          </div>
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Pago / Ref. Stripe</th>
                <th>Reserva</th>
                <th>Método</th>
                <th>Importe</th>
                <th>Comisión</th>
                <th>Neto barbero</th>
                <th>Estado</th>
                <th>Fecha</th>
                <th>Acción</th>
              </tr>
            </thead>
            <tbody>
              {filteredPayments.length === 0 ? (
                <tr>
                  <td colSpan={9}>
                    <div className="empty-state">Sin movimientos de pago registrados.</div>
                  </td>
                </tr>
              ) : (
                filteredPayments.map((p) => (
                  <tr key={p.id}>
                    <td>
                      <div className="mono">{p.id.slice(0, 12)}</div>
                      {p.stripePaymentIntentIdMasked && (
                        <div className="mono" style={{ color: "var(--text-muted)", fontSize: 11 }}>
                          {p.stripePaymentIntentIdMasked}
                        </div>
                      )}
                    </td>
                    <td className="mono" style={{ color: "var(--gold)" }}>
                      {p.bookingId.slice(0, 12)}
                    </td>
                    <td>
                      <span
                        className={`badge ${
                          p.method === "CARD" ? "badge-sky" : "badge-amber"
                        }`}
                      >
                        {p.method === "CARD" ? "Online" : "Efectivo"}
                      </span>
                    </td>
                    <td style={{ fontWeight: 700 }}>{formatEur(p.amountCents)}</td>
                    <td style={{ color: "var(--emerald)" }}>
                      {formatEur(p.commissionCents)}
                    </td>
                    <td>{formatEur(p.barberNetCents)}</td>
                    <td>
                      <span
                        className={`badge ${
                          p.status === "SUCCEEDED" || p.status === "CASH_CONFIRMED"
                            ? "badge-emerald"
                            : p.status === "REFUNDED" ||
                              p.status === "PARTIALLY_REFUNDED"
                            ? "badge-crimson"
                            : "badge-muted"
                        }`}
                      >
                        {p.status}
                      </span>
                    </td>
                    <td style={{ fontSize: 12, whiteSpace: "nowrap" }}>
                      {formatDateTimeEs(p.createdAtMs)}
                    </td>
                    <td>
                      {p.status !== "REFUNDED" && p.status !== "FAILED" ? (
                        <button
                          type="button"
                          className="btn btn-sm btn-crimson"
                          onClick={() => handleOpenRefund(p)}
                        >
                          Reembolsar
                        </button>
                      ) : (
                        <span style={{ fontSize: 11.5, color: "var(--text-muted)" }}>
                          {p.refundReason ? "Reembolsado" : "—"}
                        </span>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Stripe Connect Settlement Status (Inactive in Cash-Only Mode) */}
      <div className="card">
        <div className="card-header">
          <div>
            <h2 className="card-title">
              <Landmark size={17} color="var(--gold)" />
              Stripe Connect — Estado (desactivado en modo solo efectivo)
            </h2>
            <p className="card-subtitle">
              La plataforma opera actualmente exclusivamente con pagos en efectivo; las
              liquidaciones en EUR se calculan automáticamente sin pasarela externa
            </p>
          </div>
          <span className="badge badge-amber">
            <Shield size={13} /> Solo Efectivo Activo
          </span>
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Barbero</th>
                <th>Ciudad</th>
                <th>Cuenta Stripe (enmascarada)</th>
                <th>Alta KYC</th>
                <th>Cobros</th>
                <th>Liquidaciones</th>
              </tr>
            </thead>
            <tbody>
              {snapshot.stripeAccounts.length === 0 ? (
                <tr>
                  <td colSpan={6}>
                    <div className="empty-state">
                      Sin cuentas Stripe Connect sincronizadas todavía. Pulsa “Sincronizar”
                      en la barra superior.
                    </div>
                  </td>
                </tr>
              ) : (
                snapshot.stripeAccounts.map((acc) => (
                  <tr key={acc.barberId}>
                    <td>
                      <div style={{ fontWeight: 700 }}>{acc.displayName}</div>
                      <div style={{ fontSize: 12, color: "var(--text-muted)" }}>
                        {acc.businessName || "Profesional"}
                      </div>
                    </td>
                    <td>{acc.city || "—"}</td>
                    <td className="mono">{acc.maskedStripeAccountId || "Sin vincular"}</td>
                    <td>
                      <span
                        className={`badge ${
                          acc.detailsSubmitted ? "badge-emerald" : "badge-amber"
                        }`}
                      >
                        {acc.detailsSubmitted ? "Completado" : "Pendiente"}
                      </span>
                    </td>
                    <td>
                      <span
                        className={`badge ${
                          acc.chargesEnabled ? "badge-emerald" : "badge-muted"
                        }`}
                      >
                        {acc.chargesEnabled ? "Activos" : "Inactivos"}
                      </span>
                    </td>
                    <td>
                      <span
                        className={`badge ${
                          acc.payoutsEnabled ? "badge-emerald" : "badge-amber"
                        }`}
                      >
                        {acc.payoutsEnabled ? "Habilitadas" : "En revisión"}
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Audited Refund Modal */}
      {refundTarget && (
        <div className="modal-backdrop" onClick={() => setRefundTarget(null)}>
          <form
            className="modal-box"
            onClick={(e) => e.stopPropagation()}
            onSubmit={handleConfirmRefund}
          >
            <h3 style={{ margin: 0, fontSize: 17 }}>
              Emitir reembolso auditado ({refundTarget.method})
            </h3>
            <p style={{ margin: 0, fontSize: 13, color: "var(--text-secondary)" }}>
              Reserva <span className="mono">{refundTarget.bookingId}</span> · Total
              original: <strong>{formatEur(refundTarget.amountCents)}</strong>. Para pagos
              con tarjeta se ejecuta vía Stripe Refunds API con idempotencia y auditoría.
            </p>
            <div className="field">
              <label htmlFor="ref-amount">Importe a reembolsar (€)</label>
              <input
                id="ref-amount"
                type="number"
                step="0.01"
                min="0.50"
                max={(refundTarget.amountCents / 100).toFixed(2)}
                required
                className="input"
                value={refundAmountEur}
                onChange={(e) => setRefundAmountEur(e.target.value)}
              />
            </div>
            <div className="field">
              <label htmlFor="ref-reason">Motivo obligatorio (mín. 10 caracteres)</label>
              <textarea
                id="ref-reason"
                className="textarea"
                required
                minLength={10}
                placeholder="Ej: Reembolso aprobado por incidencia #tk_102…"
                value={refundReason}
                onChange={(e) => setRefundReason(e.target.value)}
              />
            </div>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
              <button
                type="button"
                className="btn"
                onClick={() => setRefundTarget(null)}
              >
                Cancelar
              </button>
              <button type="submit" className="btn btn-crimson" disabled={busy}>
                {busy ? "Procesando…" : "Confirmar reembolso"}
              </button>
            </div>
          </form>
        </div>
      )}
    </>
  );
};
