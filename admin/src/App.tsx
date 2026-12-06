import React, { useCallback, useEffect, useMemo, useState } from "react";
import { onAuthStateChanged, signOut, User } from "firebase/auth";
import { AlertTriangle, CheckCircle2 } from "lucide-react";
import { AdminAuthGate } from "./components/AdminAuthGate";
import { Layout } from "./components/Layout";
import {
  callAdminIssueRefund,
  callAdminUpdateBookingStatus,
  callAdminUpdatePlatformSettings,
  callAdminUpdateSupportTicket,
  callAdminUpsertService,
  callAdminUpsertShop,
  callAdminVerifyAccess,
  callApproveBarber,
  callDeleteUserAccountGdpr,
  callGetStripeConnectSummary,
  callListBarberDocuments,
  callSetUserSuspension,
  createEmptyAdminSnapshot,
  subscribeAdminLiveData,
} from "./lib/adminApi";
import { createDemoSnapshot } from "./lib/demoDataset";
import { getFirebaseServices } from "./lib/firebase";
import { AuditLogPage } from "./pages/AuditLogPage";
import { BarbersPage } from "./pages/BarbersPage";
import { BookingsPage } from "./pages/BookingsPage";
import { CustomersPage } from "./pages/CustomersPage";
import { DashboardPage } from "./pages/DashboardPage";
import { FinancePage } from "./pages/FinancePage";
import { LiveMapPage } from "./pages/LiveMapPage";
import { SettingsPage } from "./pages/SettingsPage";
import { SupportPage } from "./pages/SupportPage";
import {
  AdminSection,
  AdminSnapshot,
  BarberVerificationDocument,
  BookingStatus,
  PlatformSettingsConfig,
  ServiceCategory,
  ServiceMode,
  TicketPriority,
  TicketStatus,
} from "./types/admin";

interface ToastItem {
  id: number;
  message: string;
  isError?: boolean;
}

export const App: React.FC = () => {
  const firebaseServices = useMemo(() => getFirebaseServices(), []);

  const [authUser, setAuthUser] = useState<User | null>(null);
  const [adminVerified, setAdminVerified] = useState(false);
  const [verifying, setVerifying] = useState(false);
  const [deniedMessage, setDeniedMessage] = useState<string | null>(null);

  const [isDemoMode, setIsDemoMode] = useState(false);
  const [activeSection, setActiveSection] = useState<AdminSection>("dashboard");

  const [liveSnapshot, setLiveSnapshot] = useState<AdminSnapshot>(
    createEmptyAdminSnapshot
  );
  const [demoSnapshot, setDemoSnapshot] = useState<AdminSnapshot>(createDemoSnapshot);
  const [toasts, setToasts] = useState<ToastItem[]>([]);

  const pushToast = useCallback((message: string, isError = false) => {
    const id = Date.now() + Math.floor(Math.random() * 1000);
    setToasts((prev) => [...prev.slice(-3), { id, message, isError }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4500);
  }, []);

  // Verify admin role BOTH via Firebase Auth Custom Claims AND server-side Cloud Function
  useEffect(() => {
    if (!firebaseServices) return;
    const unsub = onAuthStateChanged(firebaseServices.auth, async (user) => {
      setAuthUser(user);
      setAdminVerified(false);
      setDeniedMessage(null);

      if (!user) {
        setVerifying(false);
        return;
      }

      setVerifying(true);
      try {
        // 1. Force token refresh to inspect current custom claims
        let tokenResult = await user.getIdTokenResult(true);
        const hasAdminClaim = tokenResult.claims.role === "ADMIN";

        // 2. Always verify authorization on the server (never trust client checks alone)
        const serverCheck = await callAdminVerifyAccess(firebaseServices);
        if (serverCheck.claimsSynced || !hasAdminClaim) {
          tokenResult = await user.getIdTokenResult(true);
        }

        if (serverCheck.role === "ADMIN" && tokenResult.claims.role === "ADMIN") {
          setAdminVerified(true);
          setIsDemoMode(false);
        } else {
          setDeniedMessage(
            "Tu cuenta no dispone del Custom Claim `role: ADMIN` verificado en servidor."
          );
        }
      } catch (err) {
        const msg = err instanceof Error ? err.message : String(err);
        setDeniedMessage(
          `El servidor rechazó el acceso administrativo (${msg}). Solo administradores autorizados pueden entrar.`
        );
      } finally {
        setVerifying(false);
      }
    });
    return () => unsub();
  }, [firebaseServices]);

  const syncStripeSummaries = useCallback(async () => {
    if (isDemoMode || !firebaseServices || !adminVerified) return;
    try {
      const accounts = await callGetStripeConnectSummary(firebaseServices);
      setLiveSnapshot((prev) => ({ ...prev, stripeAccounts: accounts }));
    } catch {
      // Non-blocking if Cloud Functions are not yet deployed
    }
  }, [isDemoMode, firebaseServices, adminVerified]);

  // Subscribe to live Firebase Firestore + RTDB ONLY after server admin verification succeeds
  useEffect(() => {
    if (isDemoMode || !firebaseServices || !adminVerified) return;
    const unsub = subscribeAdminLiveData(
      firebaseServices,
      setLiveSnapshot,
      (errMsg) => pushToast(errMsg, true)
    );
    syncStripeSummaries();
    return () => unsub();
  }, [isDemoMode, firebaseServices, adminVerified, syncStripeSummaries, pushToast]);

  const activeSnapshot = isDemoMode ? demoSnapshot : liveSnapshot;

  // ===========================================================================
  // ADMIN ACTION HANDLERS (SERVER CALLABLES IN PROD · ISOLATED MEMORY IN DEMO)
  // ===========================================================================

  const handleBarberDecision = async (
    barberId: string,
    decision: "APPROVED" | "REJECTED" | "SUSPENDED",
    reason?: string
  ) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => ({
        ...prev,
        barbers: prev.barbers.map((b) =>
          b.id === barberId
            ? {
                ...b,
                approvalStatus: decision,
                available: decision === "APPROVED" ? b.available : false,
                online: decision === "APPROVED" ? b.online : false,
              }
            : b
        ),
        auditLogs: [
          {
            id: `demo_log_${Date.now()}`,
            actorId: "admin_demo",
            actorRole: "ADMIN",
            action: `BARBER_${decision}`,
            resourceType: "barber",
            resourceId: barberId,
            metadata: { reason: reason || null, env: "DEMO" },
            timestampMs: Date.now(),
          },
          ...prev.auditLogs,
        ],
      }));
      pushToast(`[DEMO] Barbero actualizado a ${decision}`);
      return;
    }

    if (!firebaseServices) return;
    try {
      await callApproveBarber(firebaseServices, { barberId, decision, reason });
      pushToast(`Estado del barbero actualizado a ${decision} y auditado.`);
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Error actualizando barbero", true);
    }
  };

  const handleLoadBarberDocs = async (
    barberId: string
  ): Promise<BarberVerificationDocument[]> => {
    if (isDemoMode) {
      pushToast("[DEMO] En producción genera enlaces firmados desde Firebase Storage.");
      return [];
    }
    if (!firebaseServices) return [];
    try {
      return await callListBarberDocuments(firebaseServices, barberId);
    } catch (err) {
      pushToast(
        err instanceof Error ? err.message : "Error cargando documentos de verificación",
        true
      );
      return [];
    }
  };

  const handleSetUserSuspension = async (
    targetUid: string,
    suspended: boolean,
    reason: string
  ) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => ({
        ...prev,
        users: prev.users.map((u) =>
          u.uid === targetUid ? { ...u, active: !suspended } : u
        ),
        auditLogs: [
          {
            id: `demo_log_${Date.now()}`,
            actorId: "admin_demo",
            actorRole: "ADMIN",
            action: suspended ? "USER_SUSPENDED" : "USER_REACTIVATED",
            resourceType: "user",
            resourceId: targetUid,
            metadata: { reason, env: "DEMO" },
            timestampMs: Date.now(),
          },
          ...prev.auditLogs,
        ],
      }));
      pushToast(`[DEMO] Usuario ${suspended ? "suspendido" : "reactivado"}.`);
      return;
    }
    if (!firebaseServices) return;
    try {
      await callSetUserSuspension(firebaseServices, { targetUid, suspended, reason });
      pushToast(`Cuenta ${suspended ? "suspendida" : "reactivada"} en servidor.`);
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Error modificando usuario", true);
    }
  };

  const handleDeleteGdpr = async (targetUid: string) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => ({
        ...prev,
        users: prev.users.filter((u) => u.uid !== targetUid),
        auditLogs: [
          {
            id: `demo_log_${Date.now()}`,
            actorId: "admin_demo",
            actorRole: "ADMIN",
            action: "USER_ACCOUNT_DELETED_GDPR",
            resourceType: "user",
            resourceId: targetUid,
            metadata: { env: "DEMO" },
            timestampMs: Date.now(),
          },
          ...prev.auditLogs,
        ],
      }));
      pushToast("[DEMO] Eliminación RGPD ejecutada en entorno de prueba.");
      return;
    }
    if (!firebaseServices) return;
    try {
      await callDeleteUserAccountGdpr(firebaseServices, targetUid);
      pushToast("Eliminación RGPD completada y auditada en servidor.");
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Error ejecutando borrado RGPD", true);
    }
  };

  const handleAdminUpdateBooking = async (
    bookingId: string,
    newStatus: BookingStatus | undefined,
    reason: string
  ) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => ({
        ...prev,
        bookings: prev.bookings.map((b) =>
          b.id === bookingId
            ? {
                ...b,
                status: newStatus ?? b.status,
                statusHistory: [
                  ...b.statusHistory,
                  {
                    status: newStatus ?? b.status,
                    changedBy: "admin_demo",
                    actorRole: "ADMIN",
                    note: `[ADMIN DEMO] ${reason}`,
                    timestampIso: new Date().toISOString(),
                  },
                ],
              }
            : b
        ),
        auditLogs: [
          {
            id: `demo_log_${Date.now()}`,
            actorId: "admin_demo",
            actorRole: "ADMIN",
            action: "BOOKING_ADMIN_UPDATED",
            resourceType: "booking",
            resourceId: bookingId,
            metadata: { newStatus, reason, env: "DEMO" },
            timestampMs: Date.now(),
          },
          ...prev.auditLogs,
        ],
      }));
      pushToast("[DEMO] Intervención de reserva registrada en auditoría.");
      return;
    }
    if (!firebaseServices) return;
    try {
      await callAdminUpdateBookingStatus(firebaseServices, {
        bookingId,
        newStatus,
        reason,
      });
      pushToast("Reserva actualizada con registro de auditoría inmutable.");
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Error actualizando reserva", true);
    }
  };

  const handleIssueRefund = async (
    paymentId: string,
    amountCents: number | undefined,
    reason: string
  ) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => ({
        ...prev,
        payments: prev.payments.map((p) =>
          p.id === paymentId
            ? {
                ...p,
                status:
                  amountCents && amountCents < p.amountCents
                    ? "PARTIALLY_REFUNDED"
                    : "REFUNDED",
                refundedAmountCents: amountCents ?? p.amountCents,
                refundReason: reason,
              }
            : p
        ),
        auditLogs: [
          {
            id: `demo_log_${Date.now()}`,
            actorId: "admin_demo",
            actorRole: "ADMIN",
            action: "ADMIN_REFUND_ISSUED",
            resourceType: "payment",
            resourceId: paymentId,
            metadata: { amountCents: amountCents ?? "FULL", reason, env: "DEMO" },
            timestampMs: Date.now(),
          },
          ...prev.auditLogs,
        ],
      }));
      pushToast("[DEMO] Reembolso simulado y registrado en auditoría.");
      return;
    }
    if (!firebaseServices) return;
    try {
      await callAdminIssueRefund(firebaseServices, { paymentId, amountCents, reason });
      pushToast("Reembolso procesado y registrado en auditoría.");
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Error procesando reembolso", true);
    }
  };

  const handleSaveSettings = async (next: PlatformSettingsConfig) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => ({
        ...prev,
        settings: next,
        auditLogs: [
          {
            id: `demo_log_${Date.now()}`,
            actorId: "admin_demo",
            actorRole: "ADMIN",
            action: "PLATFORM_SETTINGS_UPDATED",
            resourceType: "settings",
            resourceId: "global",
            metadata: {
              commissionBps: next.platformCommissionBps,
              env: "DEMO",
            },
            timestampMs: Date.now(),
          },
          ...prev.auditLogs,
        ],
      }));
      pushToast("[DEMO] Configuración global guardada en entorno de prueba.");
      return;
    }
    if (!firebaseServices) return;
    try {
      await callAdminUpdatePlatformSettings(firebaseServices, next);
      pushToast("Configuración global actualizada y auditada en servidor.");
    } catch (err) {
      pushToast(
        err instanceof Error ? err.message : "Error guardando configuración",
        true
      );
    }
  };

  const handleUpsertService = async (service: {
    serviceId: string;
    name: string;
    category: ServiceCategory;
    description: string | null;
    durationMinutes: number;
    basePriceCents: number;
    allowedModes: ServiceMode[];
    active: boolean;
  }) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => {
        const exists = prev.services.some((s) => s.id === service.serviceId);
        const mapped = {
          id: service.serviceId,
          name: service.name,
          category: service.category,
          description: service.description,
          durationMinutes: service.durationMinutes,
          basePriceCents: service.basePriceCents,
          currency: "EUR" as const,
          allowedModes: service.allowedModes,
          active: service.active,
        };
        return {
          ...prev,
          services: exists
            ? prev.services.map((s) => (s.id === service.serviceId ? mapped : s))
            : [...prev.services, mapped],
        };
      });
      pushToast(`[DEMO] Servicio "${service.name}" guardado.`);
      return;
    }
    if (!firebaseServices) return;
    try {
      await callAdminUpsertService(firebaseServices, service);
      pushToast(`Servicio "${service.name}" actualizado en catálogo.`);
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Error guardando servicio", true);
    }
  };

  const handleUpsertShop = async (shop: {
    shopId: string;
    ownerBarberId?: string | null;
    name: string;
    address: string;
    city: string;
    postalCode: string;
    latitude: number;
    longitude: number;
    active: boolean;
    verified: boolean;
  }) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => {
        const exists = prev.shops.some((x) => x.id === shop.shopId);
        const mapped = {
          id: shop.shopId,
          ownerBarberId: shop.ownerBarberId || "admin_demo",
          name: shop.name,
          address: shop.address,
          city: shop.city,
          postalCode: shop.postalCode,
          latitude: shop.latitude,
          longitude: shop.longitude,
          active: shop.active,
          verified: shop.verified,
        };
        return {
          ...prev,
          shops: exists
            ? prev.shops.map((x) => (x.id === shop.shopId ? mapped : x))
            : [...prev.shops, mapped],
          auditLogs: [
            {
              id: `demo_log_${Date.now()}`,
              actorId: "admin_demo",
              actorRole: "ADMIN",
              action: exists ? "SHOP_UPDATED" : "SHOP_CREATED",
              resourceType: "shop",
              resourceId: shop.shopId,
              metadata: { name: shop.name, city: shop.city, env: "DEMO" },
              timestampMs: Date.now(),
            },
            ...prev.auditLogs,
          ],
        };
      });
      pushToast(`[DEMO] Establecimiento "${shop.name}" guardado.`);
      return;
    }
    if (!firebaseServices) return;
    try {
      await callAdminUpsertShop(firebaseServices, shop);
      pushToast(`Establecimiento "${shop.name}" guardado y auditado en servidor.`);
    } catch (err) {
      pushToast(
        err instanceof Error ? err.message : "Error guardando establecimiento",
        true
      );
    }
  };

  const handleUpdateTicket = async (payload: {
    ticketId: string;
    status: TicketStatus;
    priority: TicketPriority;
    assignedTo: string | null;
    issueSubtype: string | null;
    adminNotes: string | null;
  }) => {
    if (isDemoMode) {
      setDemoSnapshot((prev) => ({
        ...prev,
        tickets: prev.tickets.map((t) =>
          t.id === payload.ticketId
            ? {
                ...t,
                status: payload.status,
                priority: payload.priority,
                assignedTo: payload.assignedTo,
                issueSubtype: payload.issueSubtype,
                adminNotes: payload.adminNotes,
                updatedAtMs: Date.now(),
              }
            : t
        ),
      }));
      pushToast("[DEMO] Incidencia actualizada.");
      return;
    }
    if (!firebaseServices) return;
    try {
      await callAdminUpdateSupportTicket(firebaseServices, payload);
      pushToast("Incidencia actualizada y auditada en servidor.");
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Error actualizando incidencia", true);
    }
  };

  const handleSignOut = async () => {
    if (firebaseServices) {
      await signOut(firebaseServices.auth);
    }
    setAdminVerified(false);
    setDeniedMessage(null);
  };

  // Render Auth Gate unless server-verified ADMIN or explicitly inside DEMO sandbox
  if (!adminVerified && !isDemoMode) {
    return (
      <AdminAuthGate
        firebaseServices={firebaseServices}
        verifying={verifying}
        deniedMessage={deniedMessage}
        onEnterDemo={() => {
          setDemoSnapshot(createDemoSnapshot());
          setIsDemoMode(true);
        }}
        onSignOutDenied={handleSignOut}
      />
    );
  }

  const pendingBarbersCount = activeSnapshot.barbers.filter(
    (b) => b.approvalStatus === "PENDING"
  ).length;
  const openTicketsCount = activeSnapshot.tickets.filter(
    (t) => t.status === "OPEN" || t.status === "IN_PROGRESS"
  ).length;

  return (
    <>
      <Layout
        activeSection={activeSection}
        onSelectSection={setActiveSection}
        isDemoMode={isDemoMode}
        onExitDemo={() => setIsDemoMode(false)}
        adminEmail={authUser?.email ?? null}
        pendingBarbersCount={pendingBarbersCount}
        openTicketsCount={openTicketsCount}
        appCheckActive={firebaseServices?.appCheckActive ?? false}
        onRefresh={() => {
          if (isDemoMode) {
            setDemoSnapshot(createDemoSnapshot());
            pushToast("[DEMO] Datos de demostración reiniciados.");
          } else {
            syncStripeSummaries();
            pushToast("Datos en vivo sincronizados con Firebase.");
          }
        }}
        onSignOut={handleSignOut}
      >
        {activeSection === "dashboard" && (
          <DashboardPage
            snapshot={activeSnapshot}
            isDemoMode={isDemoMode}
            onNavigate={setActiveSection}
          />
        )}
        {activeSection === "barbers" && (
          <BarbersPage
            snapshot={activeSnapshot}
            onBarberDecision={handleBarberDecision}
            onLoadBarberDocs={handleLoadBarberDocs}
          />
        )}
        {activeSection === "customers" && (
          <CustomersPage
            snapshot={activeSnapshot}
            onSetSuspension={handleSetUserSuspension}
            onDeleteGdpr={handleDeleteGdpr}
          />
        )}
        {activeSection === "map" && <LiveMapPage snapshot={activeSnapshot} />}
        {activeSection === "bookings" && (
          <BookingsPage
            snapshot={activeSnapshot}
            onAdminUpdateBooking={handleAdminUpdateBooking}
          />
        )}
        {activeSection === "finance" && (
          <FinancePage
            snapshot={activeSnapshot}
            onSaveSettings={handleSaveSettings}
            onIssueRefund={handleIssueRefund}
          />
        )}
        {activeSection === "settings" && (
          <SettingsPage
            snapshot={activeSnapshot}
            onSaveSettings={handleSaveSettings}
            onUpsertService={handleUpsertService}
            onUpsertShop={handleUpsertShop}
          />
        )}
        {activeSection === "support" && (
          <SupportPage
            snapshot={activeSnapshot}
            onUpdateTicket={handleUpdateTicket}
          />
        )}
        {activeSection === "audit" && <AuditLogPage snapshot={activeSnapshot} />}
      </Layout>

      {/* Toast Feedback */}
      <div className="toast-container" aria-live="polite">
        {toasts.map((toast) => (
          <div
            key={toast.id}
            className={`toast ${toast.isError ? "error" : ""}`}
          >
            {toast.isError ? (
              <AlertTriangle size={16} color="var(--crimson)" />
            ) : (
              <CheckCircle2 size={16} color="var(--emerald)" />
            )}
            <span>{toast.message}</span>
          </div>
        ))}
      </div>
    </>
  );
};
