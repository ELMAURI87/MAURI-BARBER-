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

export type PaymentStatus = "UNPAID" | "AUTHORIZED" | "PAID" | "REFUNDED" | "FAILED";

export type PaymentRecordStatus =
  | "PENDING"
  | "REQUIRES_ACTION"
  | "SUCCEEDED"
  | "CASH_PENDING"
  | "CASH_CONFIRMED"
  | "REFUNDED"
  | "PARTIALLY_REFUNDED"
  | "FAILED";

export type TicketCategory = "BOOKING" | "PAYMENT" | "SAFETY" | "ACCOUNT" | "OTHER";
export type TicketStatus = "OPEN" | "IN_PROGRESS" | "RESOLVED" | "CLOSED";
export type TicketPriority = "LOW" | "MEDIUM" | "HIGH" | "URGENT";

export type AdminSection =
  | "dashboard"
  | "barbers"
  | "customers"
  | "map"
  | "bookings"
  | "finance"
  | "settings"
  | "support"
  | "audit";

export interface SanitizedUser {
  uid: string;
  displayName: string;
  email: string | null;
  phoneNumberMasked: string | null;
  phoneVerified: boolean;
  photoUrl: string | null;
  role: UserRole;
  active: boolean;
  locale: string;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface BarberProfile {
  id: string;
  userId: string;
  displayName: string;
  businessName: string | null;
  photoUrl: string | null;
  approvalStatus: BarberApprovalStatus;
  bio: string | null;
  city: string | null;
  workZone: string | null;
  verificationNote: string | null;
  yearsExperience: number | null;
  serviceIds: string[];
  serviceModes: ServiceMode[];
  shopId: string | null;
  available: boolean;
  online: boolean;
  availabilityPaused: boolean;
  maxRadiusKm: number;
  baseLat: number | null;
  baseLng: number | null;
  ratingAvg: number;
  ratingCount: number;
  stripeOnboardingComplete: boolean;
  stripePayoutsEnabled: boolean;
  activeBookingId: string | null;
  portfolioUrls: string[];
  startingPriceCents: number | null;
  customServicePrices: Record<string, number>;
  customServiceDurations: Record<string, number>;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface LiveBarberLocation {
  barberId: string;
  lat: number;
  lng: number;
  online: boolean;
  available: boolean;
  approvalStatus: BarberApprovalStatus;
  activeBookingId: string | null;
  updatedAtMs: number;
  accuracyMeters: number | null;
  speedMps: number | null;
}

export interface ShopRecord {
  id: string;
  ownerBarberId: string;
  name: string;
  address: string;
  city: string;
  postalCode: string;
  latitude: number;
  longitude: number;
  active: boolean;
  verified: boolean;
}

export interface ServiceCatalogItem {
  id: string;
  name: string;
  category: ServiceCategory;
  description: string | null;
  durationMinutes: number;
  basePriceCents: number;
  currency: "EUR";
  allowedModes: ServiceMode[];
  active: boolean;
}

export interface StatusHistoryEntry {
  status: BookingStatus;
  changedBy: string;
  actorRole: string;
  note?: string;
  timestampIso: string;
}

export interface BookingRecord {
  id: string;
  customerId: string;
  customerName?: string | null;
  barberId: string | null;
  barberName?: string | null;
  currentOfferBarberId: string | null;
  serviceIds: string[];
  serviceNames: string[];
  serviceMode: ServiceMode;
  status: BookingStatus;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus;
  subtotalCents: number;
  homeFeeCents: number;
  commissionCents: number;
  totalCents: number;
  currency: "EUR";
  publicAreaLabel: string;
  city: string;
  approximateLat: number | null;
  approximateLng: number | null;
  estimatedDurationMinutes: number;
  scheduledAtMs: number;
  createdAtMs: number;
  updatedAtMs: number;
  cancellationReason: string | null;
  statusHistory: StatusHistoryEntry[];
}

export interface PaymentRecord {
  id: string;
  bookingId: string;
  customerId: string;
  barberId: string | null;
  method: PaymentMethod;
  status: PaymentRecordStatus;
  amountCents: number;
  commissionCents: number;
  barberNetCents: number;
  refundedAmountCents: number;
  currency: "EUR";
  stripePaymentIntentIdMasked: string | null;
  refundReason: string | null;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface ReviewRecord {
  id: string;
  bookingId: string;
  customerId: string;
  barberId: string;
  rating: number;
  comment: string | null;
  publicVisible: boolean;
  createdAtMs: number;
}

export interface SupportTicket {
  id: string;
  userId: string;
  bookingId: string | null;
  category: TicketCategory;
  issueSubtype: string | null;
  subject: string;
  description: string;
  status: TicketStatus;
  priority: TicketPriority;
  assignedTo: string | null;
  adminNotes: string | null;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface AuditLogEntry {
  id: string;
  actorId: string;
  actorRole: string;
  action: string;
  resourceType: string;
  resourceId: string;
  metadata: Record<string, unknown>;
  timestampMs: number;
}

export interface PromotionConfig {
  id: string;
  code: string;
  description: string;
  discountPercent: number;
  active: boolean;
}

export interface PlatformSettingsConfig {
  platformCommissionBps: number;
  homeServiceFeeCents: number;
  minServicePriceCents: number;
  maxRadiusKm: number;
  offerTimeoutSeconds: number;
  maxDispatchAttempts: number;
  staleLocationMaxAgeSeconds: number;
  defaultCurrency: "EUR";
  supportEmail: string;
  availableCities: string[];
  coverageZones: string[];
  operatingHours: string;
  cancellationPolicyText: string;
  bookingPolicyText: string;
  legalTermsText: string;
  privacyPolicyText: string;
  promotions: PromotionConfig[];
  notificationTemplates: Record<string, string>;
}

export interface BarberVerificationDocument {
  name: string;
  contentType: string;
  sizeBytes: number;
  updatedAt: string | null;
  signedUrl: string;
}

export interface StripeConnectAccountSummary {
  barberId: string;
  displayName: string;
  businessName: string | null;
  city: string | null;
  approvalStatus: string;
  maskedStripeAccountId: string | null;
  detailsSubmitted: boolean;
  chargesEnabled: boolean;
  payoutsEnabled: boolean;
}

export interface AdminSnapshot {
  users: SanitizedUser[];
  barbers: BarberProfile[];
  liveLocations: Record<string, LiveBarberLocation>;
  shops: ShopRecord[];
  services: ServiceCatalogItem[];
  bookings: BookingRecord[];
  payments: PaymentRecord[];
  reviews: ReviewRecord[];
  tickets: SupportTicket[];
  auditLogs: AuditLogEntry[];
  settings: PlatformSettingsConfig;
  stripeAccounts: StripeConnectAccountSummary[];
}

export const DEFAULT_ADMIN_SETTINGS: PlatformSettingsConfig = {
  platformCommissionBps: 1500,
  homeServiceFeeCents: 500,
  minServicePriceCents: 1200,
  maxRadiusKm: 25,
  offerTimeoutSeconds: 45,
  maxDispatchAttempts: 5,
  staleLocationMaxAgeSeconds: 120,
  defaultCurrency: "EUR",
  supportEmail: "soporte@mauribarber.es",
  availableCities: ["Madrid", "Barcelona", "Valencia", "Sevilla", "Málaga", "Bilbao"],
  coverageZones: ["Centro", "Chamberí", "Salamanca", "Eixample", "Ruzafa", "Triana"],
  operatingHours: "Lunes a Domingo · 08:00 – 22:30 (CET)",
  cancellationPolicyText:
    "Cancelación gratuita hasta 2 horas antes de la cita. Las cancelaciones con el barbero en camino pueden conllevar cargo de desplazamiento.",
  bookingPolicyText:
    "La dirección exacta del domicilio solo se muestra al profesional asignado tras la aceptación atómica de la reserva.",
  legalTermsText:
    "MAURI BARBER actúa como plataforma de intermediación para barberos autónomos verificados en España (EUR).",
  privacyPolicyText:
    "Cumplimiento íntegro RGPD (UE 2016/679) y LOPDGDD. El usuario puede solicitar supresión total de datos desde la app o mediante soporte.",
  promotions: [],
  notificationTemplates: {
    barber_approved: "¡Tu cuenta profesional en MAURI BARBER ha sido aprobada! Ya puedes activar tu disponibilidad.",
    booking_cancelled: "Tu reserva ha sido cancelada conforme a la política de MAURI BARBER.",
    refund_issued: "Se ha tramitado tu reembolso en EUR. Verás el abono en 3–5 días laborables.",
  },
};
