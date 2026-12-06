export type UserRole = "CUSTOMER" | "BARBER" | "ADMIN";
export type BarberApprovalStatus = "PENDING" | "APPROVED" | "REJECTED" | "SUSPENDED";
export type ServiceCategory = "HAIRCUT" | "BEARD" | "SHAVE" | "TREATMENT" | "COMBO";
export type ServiceMode = "HOME" | "SHOP";
export type PaymentMethod = "CARD" | "CASH";

export type BookingStatus =
  | "requested"
  | "searching"
  | "offered"
  | "accepted"
  | "barber_en_route"
  | "arrived"
  | "in_service"
  | "completed"
  | "cancelled"
  | "expired";

export type PaymentStatus =
  | "UNPAID"
  | "AUTHORIZED"
  | "PAID"
  | "REFUNDED"
  | "FAILED";

export type PaymentRecordStatus =
  | "PENDING"
  | "REQUIRES_ACTION"
  | "SUCCEEDED"
  | "CASH_PENDING"
  | "CASH_CONFIRMED"
  | "REFUNDED"
  | "PARTIALLY_REFUNDED"
  | "FAILED";

export type NotificationType =
  | "BOOKING_OFFER"
  | "BOOKING_STATUS"
  | "PAYMENT"
  | "BARBER_APPROVAL"
  | "SUPPORT"
  | "SYSTEM";

export interface StatusHistoryEntry {
  status: BookingStatus;
  changedBy: string;
  actorRole: UserRole | "SYSTEM";
  note?: string;
  timestampIso: string;
}

export interface PlatformSettings {
  platformCommissionBps: number;
  homeServiceFeeCents: number;
  offerTimeoutSeconds: number;
  maxDispatchAttempts: number;
  staleLocationMaxAgeSeconds: number;
  defaultCurrency: "EUR";
  supportEmail?: string;
}

export const DEFAULT_PLATFORM_SETTINGS: PlatformSettings = {
  platformCommissionBps: 1500, // 15%
  homeServiceFeeCents: 500, // 5.00 EUR
  offerTimeoutSeconds: 45,
  maxDispatchAttempts: 5,
  staleLocationMaxAgeSeconds: 120,
  defaultCurrency: "EUR",
  supportEmail: "soporte@mauribarber.es",
};

export interface BarberLocationRecord {
  barberId: string;
  lat: number;
  lng: number;
  geohash: string;
  online: boolean;
  available: boolean;
  approvalStatus: BarberApprovalStatus;
  maxRadiusKm: number;
  serviceModes: ServiceMode[];
  serviceIds: string[];
  updatedAt: number;
  ratingAvg?: number;
  shopId?: string | null;
  activeBookingId?: string | null;
}

export interface ExistingBookingSlot {
  bookingId: string;
  status: BookingStatus;
  scheduledAtMs: number;
  estimatedDurationMinutes: number;
}

export interface NearbyBarberQuery {
  lat: number;
  lng: number;
  serviceIds: string[];
  serviceMode: ServiceMode;
  scheduledAtMs: number;
  estimatedDurationMinutes: number;
  shopId?: string | null;
  preferredBarberId?: string | null;
  excludedBarberIds?: string[];
  maxResults?: number;
}

export interface RankedBarberCandidate {
  barberId: string;
  distanceKm: number;
  etaMinutes: number;
  distanceSource: "google_routes" | "geodesic_fallback";
  ratingAvg: number;
  maxRadiusKm: number;
  lat: number;
  lng: number;
}

export interface PricingBreakdown {
  subtotalCents: number;
  homeFeeCents: number;
  commissionCents: number;
  totalCents: number;
  barberNetCents: number;
  currency: "EUR";
}
