import {
  AdminSnapshot,
  BookingRecord,
  BookingStatus,
} from "../types/admin";

export const ACTIVE_BOOKING_STATUSES: ReadonlySet<BookingStatus> = new Set([
  "requested",
  "searching",
  "offered",
  "accepted",
  "barber_en_route",
  "arrived",
  "in_service",
]);

export function formatEur(cents: number): string {
  const euros = (Number.isFinite(cents) ? cents : 0) / 100;
  return new Intl.NumberFormat("es-ES", {
    style: "currency",
    currency: "EUR",
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(euros);
}

export function formatDateTimeEs(ms: number): string {
  if (!ms || !Number.isFinite(ms)) return "—";
  return new Intl.DateTimeFormat("es-ES", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(new Date(ms));
}

export function formatShortDateEs(ms: number): string {
  if (!ms || !Number.isFinite(ms)) return "—";
  return new Intl.DateTimeFormat("es-ES", {
    day: "2-digit",
    month: "short",
  }).format(new Date(ms));
}

/**
 * Masks phone numbers for customer tables so full PII is not casually exposed.
 */
export function maskPhoneNumber(raw: string | null | undefined): string | null {
  if (!raw) return null;
  const cleaned = raw.trim();
  if (cleaned.length <= 6) return "••••••";
  return `${cleaned.slice(0, 4)} ••• •${cleaned.slice(-3)}`;
}

/**
 * Masks Stripe PaymentIntent / Account IDs while preserving last 4 chars for reconciliation.
 */
export function maskStripeIdentifier(raw: string | null | undefined): string | null {
  if (!raw) return null;
  const cleaned = raw.trim();
  if (cleaned.length <= 8) return "••••";
  const prefix = cleaned.split("_")[0] || "id";
  return `${prefix}_••••${cleaned.slice(-4)}`;
}

export interface CityStat {
  city: string;
  barbers: number;
  bookings: number;
  revenueCents: number;
}

export interface ActivityDayPoint {
  dateKey: string;
  label: string;
  bookings: number;
  completed: number;
  revenueCents: number;
}

export interface DashboardMetrics {
  totalCustomers: number;
  totalBarbers: number;
  connectedBarbers: number;
  pendingBarbers: number;
  activeBookings: number;
  completedBookings: number;
  cancelledBookings: number;
  grossRevenueCents: number;
  platformCommissionsCents: number;
  cashRevenueCents: number;
  onlineRevenueCents: number;
  openTickets: number;
  cityDistribution: CityStat[];
  activityEvolution: ActivityDayPoint[];
}

export function computeDashboardMetrics(
  snapshot: AdminSnapshot,
  nowMs: number = Date.now()
): DashboardMetrics {
  const totalCustomers = snapshot.users.filter((u) => u.role === "CUSTOMER").length;
  const totalBarbers = snapshot.barbers.length;

  const staleThresholdMs = (snapshot.settings.staleLocationMaxAgeSeconds || 120) * 1000;
  const connectedBarbers = snapshot.barbers.filter((barber) => {
    const live = snapshot.liveLocations[barber.id];
    if (live) {
      const fresh = nowMs - live.updatedAtMs <= staleThresholdMs * 3;
      return live.online && fresh;
    }
    return barber.online;
  }).length;

  const pendingBarbers = snapshot.barbers.filter(
    (b) => b.approvalStatus === "PENDING"
  ).length;

  let activeBookings = 0;
  let completedBookings = 0;
  let cancelledBookings = 0;
  let grossRevenueCents = 0;
  let platformCommissionsCents = 0;
  let cashRevenueCents = 0;
  let onlineRevenueCents = 0;

  for (const booking of snapshot.bookings) {
    if (ACTIVE_BOOKING_STATUSES.has(booking.status)) {
      activeBookings += 1;
    } else if (booking.status === "completed") {
      completedBookings += 1;
      grossRevenueCents += booking.totalCents;
      platformCommissionsCents += booking.commissionCents;
      if (booking.paymentMethod === "CASH") {
        cashRevenueCents += booking.totalCents;
      } else {
        onlineRevenueCents += booking.totalCents;
      }
    } else if (booking.status === "cancelled" || booking.status === "expired") {
      cancelledBookings += 1;
    }
  }

  // Prefer confirmed payment ledger totals if payment records exist
  const confirmedPayments = snapshot.payments.filter(
    (p) => p.status === "SUCCEEDED" || p.status === "CASH_CONFIRMED"
  );
  if (confirmedPayments.length > 0) {
    grossRevenueCents = confirmedPayments.reduce((sum, p) => sum + p.amountCents, 0);
    platformCommissionsCents = confirmedPayments.reduce(
      (sum, p) => sum + p.commissionCents,
      0
    );
    cashRevenueCents = confirmedPayments
      .filter((p) => p.method === "CASH")
      .reduce((sum, p) => sum + p.amountCents, 0);
    onlineRevenueCents = confirmedPayments
      .filter((p) => p.method === "CARD")
      .reduce((sum, p) => sum + p.amountCents, 0);
  }

  const openTickets = snapshot.tickets.filter(
    (t) => t.status === "OPEN" || t.status === "IN_PROGRESS"
  ).length;

  // City distribution across barbers & bookings
  const cityMap = new Map<string, CityStat>();
  const ensureCity = (rawCity: string | null | undefined): CityStat => {
    const key = (rawCity || "Sin ciudad").trim() || "Sin ciudad";
    let entry = cityMap.get(key);
    if (!entry) {
      entry = { city: key, barbers: 0, bookings: 0, revenueCents: 0 };
      cityMap.set(key, entry);
    }
    return entry;
  };

  for (const barber of snapshot.barbers) {
    ensureCity(barber.city).barbers += 1;
  }
  for (const booking of snapshot.bookings) {
    const cityStat = ensureCity(booking.city || extractCityFromArea(booking.publicAreaLabel));
    cityStat.bookings += 1;
    if (booking.status === "completed") {
      cityStat.revenueCents += booking.totalCents;
    }
  }

  const cityDistribution = Array.from(cityMap.values())
    .sort((a, b) => b.bookings - a.bookings || b.barbers - a.barbers)
    .slice(0, 8);

  // 14-day activity evolution
  const dayMs = 24 * 60 * 60 * 1000;
  const startOfToday = new Date(nowMs);
  startOfToday.setHours(0, 0, 0, 0);
  const baseDayMs = startOfToday.getTime();

  const dayBuckets = new Map<string, ActivityDayPoint>();
  for (let offset = 13; offset >= 0; offset -= 1) {
    const ts = baseDayMs - offset * dayMs;
    const d = new Date(ts);
    const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(
      d.getDate()
    ).padStart(2, "0")}`;
    dayBuckets.set(key, {
      dateKey: key,
      label: formatShortDateEs(ts),
      bookings: 0,
      completed: 0,
      revenueCents: 0,
    });
  }

  for (const booking of snapshot.bookings) {
    const d = new Date(booking.createdAtMs);
    const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(
      d.getDate()
    ).padStart(2, "0")}`;
    const bucket = dayBuckets.get(key);
    if (bucket) {
      bucket.bookings += 1;
      if (booking.status === "completed") {
        bucket.completed += 1;
        bucket.revenueCents += booking.totalCents;
      }
    }
  }

  return {
    totalCustomers,
    totalBarbers,
    connectedBarbers,
    pendingBarbers,
    activeBookings,
    completedBookings,
    cancelledBookings,
    grossRevenueCents,
    platformCommissionsCents,
    cashRevenueCents,
    onlineRevenueCents,
    openTickets,
    cityDistribution,
    activityEvolution: Array.from(dayBuckets.values()),
  };
}

export function extractCityFromArea(areaLabel: string | null | undefined): string {
  if (!areaLabel) return "España";
  const parts = areaLabel.split(",").map((p) => p.trim()).filter(Boolean);
  return parts.length > 0 ? parts[parts.length - 1] : "España";
}

export function isAuditedOverrideRequired(booking: BookingRecord): boolean {
  return booking.status === "completed" || booking.paymentStatus === "PAID";
}

export function bookingStatusLabel(status: BookingStatus): string {
  const labels: Record<BookingStatus, string> = {
    requested: "Solicitada",
    searching: "Buscando barbero",
    offered: "Ofertada",
    accepted: "Aceptada",
    barber_en_route: "En camino",
    arrived: "Barbero llegó",
    in_service: "En servicio",
    completed: "Finalizada",
    cancelled: "Cancelada",
    expired: "Expirada",
  };
  return labels[status] ?? status;
}
