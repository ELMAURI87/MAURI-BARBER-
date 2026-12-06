import React, { useState } from "react";
import {
  CalendarCheck2,
  CreditCard,
  FlaskConical,
  LayoutDashboard,
  LifeBuoy,
  LogOut,
  MapPinned,
  Menu,
  RefreshCw,
  Scissors,
  ScrollText,
  Settings,
  ShieldCheck,
  Users,
  X,
} from "lucide-react";
import { AdminSection } from "../types/admin";

interface LayoutProps {
  activeSection: AdminSection;
  onSelectSection: (section: AdminSection) => void;
  isDemoMode: boolean;
  onExitDemo: () => void;
  adminEmail: string | null;
  pendingBarbersCount: number;
  openTicketsCount: number;
  appCheckActive: boolean;
  onRefresh: () => void;
  onSignOut: () => void;
  children: React.ReactNode;
}

const SECTION_META: Record<
  AdminSection,
  { title: string; subtitle: string; icon: React.ComponentType<{ size?: number }> }
> = {
  dashboard: {
    title: "Dashboard Operativo",
    subtitle: "KPIs en tiempo real, facturación EUR y evolución en España",
    icon: LayoutDashboard,
  },
  barbers: {
    title: "Gestión de Barberos",
    subtitle: "Altas, verificación documental, tarifas, valoraciones y control de cuentas",
    icon: Scissors,
  },
  customers: {
    title: "Gestión de Clientes",
    subtitle: "Directorio saneado, reservas, suspensiones y derecho al olvido RGPD",
    icon: Users,
  },
  map: {
    title: "Mapa en Tiempo Real",
    subtitle: "Barberos conectados, en servicio, locales y demanda por ciudad en España",
    icon: MapPinned,
  },
  bookings: {
    title: "Gestión de Reservas",
    subtitle: "Trazabilidad completa, estados, pagos y sobrescrituras auditadas",
    icon: CalendarCheck2,
  },
  finance: {
    title: "Gestión Económica & Stripe Connect",
    subtitle: "Comisiones, tarifas, efectivo vs online, reembolsos y liquidaciones",
    icon: CreditCard,
  },
  settings: {
    title: "Configuración Global",
    subtitle: "Ciudades, zonas, catálogo de servicios, horarios, políticas y textos legales",
    icon: Settings,
  },
  support: {
    title: "Centro de Incidencias",
    subtitle: "Reclamaciones, ausencias, problemas de pago/ubicación y asignación de responsables",
    icon: LifeBuoy,
  },
  audit: {
    title: "Registro de Auditoría",
    subtitle: "Bitácora inmutable de acciones administrativas registradas en servidor",
    icon: ScrollText,
  },
};

export const Layout: React.FC<LayoutProps> = ({
  activeSection,
  onSelectSection,
  isDemoMode,
  onExitDemo,
  adminEmail,
  pendingBarbersCount,
  openTicketsCount,
  appCheckActive,
  onRefresh,
  onSignOut,
  children,
}) => {
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const currentMeta = SECTION_META[activeSection];

  const handleNav = (section: AdminSection) => {
    onSelectSection(section);
    setSidebarOpen(false);
  };

  const renderNavItem = (section: AdminSection, badge?: number, badgeGold?: boolean) => {
    const meta = SECTION_META[section];
    const Icon = meta.icon;
    return (
      <button
        key={section}
        type="button"
        className={`nav-item ${activeSection === section ? "active" : ""}`}
        onClick={() => handleNav(section)}
      >
        <span className="nav-item-left">
          <Icon size={17} />
          <span>{meta.title.replace(" Operativo", "").replace(" & Stripe Connect", "")}</span>
        </span>
        {badge !== undefined && badge > 0 && (
          <span className={`nav-badge ${badgeGold ? "gold" : ""}`}>{badge}</span>
        )}
      </button>
    );
  };

  return (
    <div className="admin-shell">
      <div
        className={`sidebar-backdrop ${sidebarOpen ? "open" : ""}`}
        onClick={() => setSidebarOpen(false)}
      />

      <aside className={`admin-sidebar ${sidebarOpen ? "open" : ""}`}>
        <div className="sidebar-header">
          <div className="brand-mark">
            <div className="brand-emblem">MB</div>
            <div>
              <div className="brand-title">MAURI BARBER</div>
              <div className="brand-sub">Admin Control</div>
            </div>
          </div>
          <button
            type="button"
            className="mobile-menu-btn"
            aria-label="Cerrar menú"
            onClick={() => setSidebarOpen(false)}
          >
            <X size={18} />
          </button>
        </div>

        <nav className="sidebar-nav" aria-label="Navegación principal">
          <div className="nav-section-label">Operaciones</div>
          {renderNavItem("dashboard")}
          {renderNavItem("map")}
          {renderNavItem("bookings")}

          <div className="nav-section-label">Comunidad</div>
          {renderNavItem("barbers", pendingBarbersCount, true)}
          {renderNavItem("customers")}
          {renderNavItem("support", openTicketsCount)}

          <div className="nav-section-label">Negocio y Seguridad</div>
          {renderNavItem("finance")}
          {renderNavItem("settings")}
          {renderNavItem("audit")}
        </nav>

        <div className="sidebar-footer">
          <div
            style={{
              display: "flex",
              alignItems: "center",
              justifyContent: "space-between",
              gap: 8,
              fontSize: 11.5,
              color: "var(--text-secondary)",
            }}
          >
            <span style={{ display: "flex", alignItems: "center", gap: 6 }}>
              <ShieldCheck size={14} color="var(--emerald)" />
              {isDemoMode
                ? "Sandbox DEMO"
                : appCheckActive
                ? "App Check Activo"
                : "RBAC Servidor"}
            </span>
            <span className="badge badge-gold">ES · EUR</span>
          </div>

          <div
            style={{
              fontSize: 12,
              color: "var(--text-muted)",
              whiteSpace: "nowrap",
              overflow: "hidden",
              textOverflow: "ellipsis",
            }}
          >
            {isDemoMode ? "Modo demostración aislado" : adminEmail || "Administrador"}
          </div>

          <button
            type="button"
            className="btn btn-sm"
            style={{ width: "100%" }}
            onClick={isDemoMode ? onExitDemo : onSignOut}
          >
            <LogOut size={14} />
            {isDemoMode ? "Salir de DEMO" : "Cerrar sesión"}
          </button>
        </div>
      </aside>

      <div className="admin-main">
        {isDemoMode && (
          <div className="demo-banner" role="status">
            <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
              <FlaskConical size={18} />
              <span>
                <strong>ENTORNO DEMO:</strong> Visualizando datos de demostración aislados.
                Ninguna acción modifica el proyecto Firebase de producción.
              </span>
            </div>
            <button
              type="button"
              className="btn btn-sm"
              style={{
                background: "rgba(0,0,0,0.3)",
                borderColor: "rgba(254,243,199,0.4)",
                color: "#fef3c7",
              }}
              onClick={onExitDemo}
            >
              Volver a Producción
            </button>
          </div>
        )}

        <header className="admin-topbar">
          <div className="topbar-left">
            <button
              type="button"
              className="mobile-menu-btn"
              aria-label="Abrir menú"
              onClick={() => setSidebarOpen(true)}
            >
              <Menu size={18} />
            </button>
            <div style={{ minWidth: 0 }}>
              <h1 className="topbar-title">{currentMeta.title}</h1>
              <div className="topbar-subtitle">{currentMeta.subtitle}</div>
            </div>
          </div>

          <div className="topbar-actions">
            <span
              className={`badge ${isDemoMode ? "badge-amber" : "badge-emerald"}`}
              title={
                isDemoMode
                  ? "Entorno DEMO sin conexión a datos reales"
                  : "Conectado en tiempo real a Firebase"
              }
            >
              <span
                style={{
                  width: 7,
                  height: 7,
                  borderRadius: 99,
                  background: isDemoMode ? "var(--amber)" : "var(--emerald)",
                }}
              />
              {isDemoMode ? "ENTORNO DEMO" : "PRODUCCIÓN LIVE"}
            </span>

            <button
              type="button"
              className="btn btn-sm"
              onClick={onRefresh}
              title="Actualizar cuentas Stripe y métricas"
            >
              <RefreshCw size={14} />
              Sincronizar
            </button>
          </div>
        </header>

        <main className="admin-content">{children}</main>
      </div>
    </div>
  );
};
