import React, { useMemo } from "react";
import {
  Activity,
  AlertCircle,
  CalendarCheck,
  CheckCircle2,
  Clock,
  Euro,
  MapPin,
  Percent,
  Radio,
  Scissors,
  Users,
  XCircle,
} from "lucide-react";
import {
  computeDashboardMetrics,
  formatDateTimeEs,
  formatEur,
} from "../lib/adminAnalytics";
import { AdminSection, AdminSnapshot } from "../types/admin";

interface DashboardPageProps {
  snapshot: AdminSnapshot;
  isDemoMode: boolean;
  onNavigate: (section: AdminSection) => void;
}

export const DashboardPage: React.FC<DashboardPageProps> = ({
  snapshot,
  isDemoMode,
  onNavigate,
}) => {
  const metrics = useMemo(() => computeDashboardMetrics(snapshot), [snapshot]);

  const pendingBarbers = useMemo(
    () => snapshot.barbers.filter((b) => b.approvalStatus === "PENDING").slice(0, 5),
    [snapshot.barbers]
  );

  const maxDailyBookings = Math.max(
    1,
    ...metrics.activityEvolution.map((d) => d.bookings)
  );
  const maxCityWeight = Math.max(
    1,
    ...metrics.cityDistribution.map((c) => Math.max(c.bookings, c.barbers))
  );

  return (
    <>
      {!isDemoMode &&
        snapshot.users.length === 0 &&
        snapshot.barbers.length === 0 &&
        snapshot.bookings.length === 0 && (
          <div className="card card-gold" style={{ display: "flex", alignItems: "center", gap: 12 }}>
            <Activity size={20} color="var(--gold)" />
            <div style={{ fontSize: 13.5, color: "var(--text-secondary)" }}>
              Conectado a Firebase Producción. Aún no hay registros en la base de datos
              compartida; todas las estadísticas reflejan datos reales en cero sin valores
              inventados.
            </div>
          </div>
        )}

      {/* Primary KPI Grid */}
      <section className="kpi-grid" aria-label="Indicadores principales">
        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Total de clientes</span>
            <span className="kpi-icon sky">
              <Users size={17} />
            </span>
          </div>
          <div className="kpi-value">{metrics.totalCustomers}</div>
          <div className="kpi-hint">Cuentas rol CUSTOMER registradas</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Total de barberos</span>
            <span className="kpi-icon">
              <Scissors size={17} />
            </span>
          </div>
          <div className="kpi-value">{metrics.totalBarbers}</div>
          <div className="kpi-hint">Profesionales registrados en España</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Barberos conectados</span>
            <span className="kpi-icon emerald">
              <Radio size={17} />
            </span>
          </div>
          <div className="kpi-value">{metrics.connectedBarbers}</div>
          <div className="kpi-hint">Activos en tiempo real (RTDB)</div>
        </div>

        <div
          className="kpi-card"
          style={{ cursor: "pointer" }}
          onClick={() => onNavigate("barbers")}
        >
          <div className="kpi-top">
            <span className="kpi-label">Pendientes de aprobación</span>
            <span className="kpi-icon amber">
              <Clock size={17} />
            </span>
          </div>
          <div className="kpi-value">{metrics.pendingBarbers}</div>
          <div className="kpi-hint">Solicitudes esperando revisión admin</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Reservas activas</span>
            <span className="kpi-icon sky">
              <CalendarCheck size={17} />
            </span>
          </div>
          <div className="kpi-value">{metrics.activeBookings}</div>
          <div className="kpi-hint">Solicitadas, en camino o en curso</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Reservas finalizadas</span>
            <span className="kpi-icon emerald">
              <CheckCircle2 size={17} />
            </span>
          </div>
          <div className="kpi-value">{metrics.completedBookings}</div>
          <div className="kpi-hint">Servicios completados verificados</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Reservas canceladas</span>
            <span className="kpi-icon crimson">
              <XCircle size={17} />
            </span>
          </div>
          <div className="kpi-value">{metrics.cancelledBookings}</div>
          <div className="kpi-hint">Cancelaciones y ofertas expiradas</div>
        </div>

        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Facturación bruta</span>
            <span className="kpi-icon">
              <Euro size={17} />
            </span>
          </div>
          <div className="kpi-value">{formatEur(metrics.grossRevenueCents)}</div>
          <div className="kpi-hint">
            Online {formatEur(metrics.onlineRevenueCents)} · Efectivo{" "}
            {formatEur(metrics.cashRevenueCents)}
          </div>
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
            Tasa vigente: {(snapshot.settings.platformCommissionBps / 100).toFixed(1)}%
          </div>
        </div>

        <div
          className="kpi-card"
          style={{ cursor: "pointer" }}
          onClick={() => onNavigate("support")}
        >
          <div className="kpi-top">
            <span className="kpi-label">Incidencias abiertas</span>
            <span className="kpi-icon crimson">
              <AlertCircle size={17} />
            </span>
          </div>
          <div className="kpi-value">{metrics.openTickets}</div>
          <div className="kpi-hint">Soporte y reclamaciones activas</div>
        </div>
      </section>

      {/* Charts Row */}
      <section className="grid-2">
        {/* 14-day Activity Evolution */}
        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">
                <Activity size={17} color="var(--gold)" />
                Evolución de actividad (14 días)
              </h2>
              <p className="card-subtitle">
                Reservas creadas frente a servicios finalizados por día
              </p>
            </div>
            <span className="badge badge-gold">España · EUR</span>
          </div>

          <div style={{ width: "100%", overflowX: "auto" }}>
            <svg
              viewBox="0 0 640 220"
              style={{ width: "100%", minWidth: 440, height: 220, display: "block" }}
              role="img"
              aria-label="Gráfico de evolución de actividad de los últimos 14 días"
            >
              {[0, 0.25, 0.5, 0.75, 1].map((ratio) => {
                const y = 180 - ratio * 150;
                return (
                  <g key={ratio}>
                    <line
                      x1="36"
                      x2="624"
                      y1={y}
                      y2={y}
                      stroke="rgba(255,255,255,0.07)"
                      strokeDasharray="3 4"
                    />
                    <text
                      x="28"
                      y={y + 4}
                      textAnchor="end"
                      fill="#6c768c"
                      fontSize="10"
                    >
                      {Math.round(maxDailyBookings * ratio)}
                    </text>
                  </g>
                );
              })}

              {metrics.activityEvolution.map((point, idx) => {
                const slotWidth = 580 / metrics.activityEvolution.length;
                const x = 44 + idx * slotWidth;
                const barHeight = (point.bookings / maxDailyBookings) * 150;
                const completedHeight = (point.completed / maxDailyBookings) * 150;
                return (
                  <g key={point.dateKey}>
                    <title>
                      {`${point.label}: ${point.bookings} reservas (${point.completed} finalizadas · ${formatEur(point.revenueCents)})`}
                    </title>
                    <rect
                      x={x}
                      y={180 - barHeight}
                      width={13}
                      height={Math.max(2, barHeight)}
                      rx="4"
                      fill="rgba(56, 189, 248, 0.45)"
                    />
                    <rect
                      x={x + 15}
                      y={180 - completedHeight}
                      width={13}
                      height={Math.max(2, completedHeight)}
                      rx="4"
                      fill="#d4af37"
                    />
                    {idx % 2 === 0 && (
                      <text
                        x={x + 14}
                        y="202"
                        textAnchor="middle"
                        fill="#8b95aa"
                        fontSize="10"
                      >
                        {point.label}
                      </text>
                    )}
                  </g>
                );
              })}
            </svg>
          </div>

          <div
            style={{
              display: "flex",
              gap: 18,
              fontSize: 12,
              color: "var(--text-secondary)",
              marginTop: 8,
            }}
          >
            <span style={{ display: "flex", alignItems: "center", gap: 6 }}>
              <span
                style={{
                  width: 10,
                  height: 10,
                  borderRadius: 3,
                  background: "rgba(56,189,248,0.65)",
                }}
              />
              Reservas totales
            </span>
            <span style={{ display: "flex", alignItems: "center", gap: 6 }}>
              <span
                style={{ width: 10, height: 10, borderRadius: 3, background: "#d4af37" }}
              />
              Finalizadas
            </span>
          </div>
        </div>

        {/* City Distribution */}
        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">
                <MapPin size={17} color="var(--gold)" />
                Distribución por ciudades
              </h2>
              <p className="card-subtitle">
                Barberos registrados, reservas y facturación confirmada
              </p>
            </div>
            <button
              type="button"
              className="btn btn-sm"
              onClick={() => onNavigate("map")}
            >
              Ver mapa
            </button>
          </div>

          {metrics.cityDistribution.length === 0 ? (
            <div className="empty-state">
              <MapPin size={28} />
              <div>Sin actividad registrada por ciudades todavía.</div>
            </div>
          ) : (
            <div style={{ display: "flex", flexDirection: "column", gap: 13 }}>
              {metrics.cityDistribution.map((city) => {
                const pct = Math.max(
                  6,
                  Math.round(
                    (Math.max(city.bookings, city.barbers) / maxCityWeight) * 100
                  )
                );
                return (
                  <div key={city.city} style={{ display: "flex", flexDirection: "column", gap: 5 }}>
                    <div
                      style={{
                        display: "flex",
                        justifyContent: "space-between",
                        fontSize: 13,
                        fontWeight: 600,
                      }}
                    >
                      <span>{city.city}</span>
                      <span style={{ color: "var(--text-secondary)", fontWeight: 500 }}>
                        {city.barbers} barberos · {city.bookings} reservas ·{" "}
                        <strong style={{ color: "var(--gold)" }}>
                          {formatEur(city.revenueCents)}
                        </strong>
                      </span>
                    </div>
                    <div
                      style={{
                        height: 8,
                        borderRadius: 99,
                        background: "var(--bg-slate)",
                        overflow: "hidden",
                      }}
                    >
                      <div
                        style={{
                          width: `${pct}%`,
                          height: "100%",
                          borderRadius: 99,
                          background: "linear-gradient(90deg, #c87d4b, #d4af37)",
                        }}
                      />
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </section>

      {/* Operational Queues */}
      <section className="grid-2">
        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">Solicitudes de barberos pendientes</h2>
              <p className="card-subtitle">Requieren validación documental antes de operar</p>
            </div>
            <button
              type="button"
              className="btn btn-sm btn-gold"
              onClick={() => onNavigate("barbers")}
            >
              Revisar todos
            </button>
          </div>

          {pendingBarbers.length === 0 ? (
            <div className="empty-state">
              <CheckCircle2 size={26} color="var(--emerald)" />
              <div>No hay solicitudes pendientes de revisión.</div>
            </div>
          ) : (
            <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
              {pendingBarbers.map((barber) => (
                <div
                  key={barber.id}
                  style={{
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "space-between",
                    gap: 12,
                    padding: "12px 14px",
                    borderRadius: 12,
                    background: "var(--bg-slate)",
                    border: "1px solid var(--border-subtle)",
                  }}
                >
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13.5 }}>
                      {barber.displayName}
                    </div>
                    <div style={{ fontSize: 12, color: "var(--text-secondary)" }}>
                      {barber.businessName || "Profesional independiente"} ·{" "}
                      {barber.city || "España"}
                    </div>
                  </div>
                  <span className="badge badge-amber">PENDIENTE</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">Actividad reciente de auditoría</h2>
              <p className="card-subtitle">Últimas acciones administrativas registradas en servidor</p>
            </div>
            <button
              type="button"
              className="btn btn-sm"
              onClick={() => onNavigate("audit")}
            >
              Ver bitácora
            </button>
          </div>

          {snapshot.auditLogs.length === 0 ? (
            <div className="empty-state">
              <Clock size={26} />
              <div>Aún no se han registrado eventos de auditoría.</div>
            </div>
          ) : (
            <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
              {snapshot.auditLogs.slice(0, 5).map((log) => (
                <div
                  key={log.id}
                  style={{
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "space-between",
                    gap: 12,
                    padding: "10px 12px",
                    borderRadius: 10,
                    background: "var(--bg-slate)",
                    border: "1px solid var(--border-subtle)",
                  }}
                >
                  <div style={{ minWidth: 0 }}>
                    <div className="mono" style={{ color: "var(--gold)", fontWeight: 700 }}>
                      {log.action}
                    </div>
                    <div style={{ fontSize: 12, color: "var(--text-secondary)" }}>
                      {log.resourceType} · <span className="mono">{log.resourceId}</span>
                    </div>
                  </div>
                  <div style={{ fontSize: 11.5, color: "var(--text-muted)", whiteSpace: "nowrap" }}>
                    {formatDateTimeEs(log.timestampMs)}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>
    </>
  );
};
