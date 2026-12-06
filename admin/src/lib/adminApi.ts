import { onValue, ref } from "firebase/database";
import {
  collection,
  doc,
  limit,
  onSnapshot,
  orderBy,
  query,
  Timestamp,
} from "firebase/firestore";
import { httpsCallable } from "firebase/functions";
import {
  AdminSnapshot,
  AuditLogEntry,
  BarberApprovalStatus,
  BarberProfile,
  BarberVerificationDocument,
  BookingRecord,
  BookingStatus,
  DEFAULT_ADMIN_SETTINGS,
  LiveBarberLocation,
  PaymentRecord,
  PlatformSettingsConfig,
  ReviewRecord,
  SanitizedUser,
  ServiceCatalogItem,
  ShopRecord,
  StripeConnectAccountSummary,
  SupportTicket,
  TicketPriority,
  TicketStatus,
} from "../types/admin";
import { maskPhoneNumber, maskStripeIdentifier } from "./adminAnalytics";
import { FirebaseServices } from "./firebase";

function toMillis(value: unknown): number {
  if (!value) return 0;
  if (typeof value === "number") return value;
  if (value instanceof Timestamp) return value.toMillis();
  if (
    typeof value === "object" &&
    value !== null &&
    "seconds" in value &&
    typeof (value as { seconds: unknown }).seconds === "number"
  ) {
    return (value as { seconds: number }).seconds * 1000;
  }
  if (typeof value === "string") {
    const parsed = Date.parse(value);
    return Number.isNaN(parsed) ? 0 : parsed;
  }
  return 0;
}

export function createEmptyAdminSnapshot(): AdminSnapshot {
  return {
    users: [],
    barbers: [],
    liveLocations: {},
    shops: [],
    services: [],
    bookings: [],
    payments: [],
    reviews: [],
    tickets: [],
    auditLogs: [],
    settings: { ...DEFAULT_ADMIN_SETTINGS },
    stripeAccounts: [],
  };
}

/**
 * Subscribes in real time to all shared Firestore collections and RTDB barberLocations.
 * Production mode NEVER fabricates numbers: every metric comes directly from Firebase.
 */
export function subscribeAdminLiveData(
  services: FirebaseServices,
  onChange: (updater: (prev: AdminSnapshot) => AdminSnapshot) => void,
  onError: (message: string) => void
): () => void {
  const { db, rtdb } = services;
  const unsubscribers: Array<() => void> = [];

  const handleErr = (label: string) => (err: unknown) => {
    const msg = err instanceof Error ? err.message : String(err);
    onError(`Error leyendo ${label}: ${msg}`);
  };

  // 1. Users (sanitized: never carries passwords, OTPs, or FCM tokens)
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "users"), limit(300)),
      (snap) => {
        const users: SanitizedUser[] = snap.docs
          .map((d) => {
            const raw = d.data();
            return {
              uid: String(raw.uid ?? d.id),
              displayName: String(raw.displayName ?? "Usuario"),
              email: typeof raw.email === "string" ? raw.email : null,
              phoneNumberMasked: maskPhoneNumber(
                typeof raw.phoneNumber === "string" ? raw.phoneNumber : null
              ),
              phoneVerified: raw.phoneVerified === true,
              photoUrl: typeof raw.photoUrl === "string" ? raw.photoUrl : null,
              role: (raw.role as SanitizedUser["role"]) ?? "CUSTOMER",
              active: raw.active !== false,
              locale: typeof raw.locale === "string" ? raw.locale : "es-ES",
              createdAtMs: toMillis(raw.createdAt),
              updatedAtMs: toMillis(raw.updatedAt),
            };
          })
          .sort((a, b) => b.createdAtMs - a.createdAtMs);
        onChange((prev) => ({ ...prev, users }));
      },
      handleErr("usuarios")
    )
  );

  // 2. Barbers
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "barbers"), limit(300)),
      (snap) => {
        const barbers: BarberProfile[] = snap.docs
          .map((d) => {
            const r = d.data();
            return {
              id: d.id,
              userId: String(r.userId ?? d.id),
              displayName: String(r.displayName ?? "Barbero"),
              businessName: typeof r.businessName === "string" ? r.businessName : null,
              photoUrl: typeof r.photoUrl === "string" ? r.photoUrl : null,
              approvalStatus: (r.approvalStatus as BarberApprovalStatus) ?? "PENDING",
              bio: typeof r.bio === "string" ? r.bio : null,
              city: typeof r.city === "string" ? r.city : null,
              workZone: typeof r.workZone === "string" ? r.workZone : null,
              verificationNote:
                typeof r.verificationNote === "string" ? r.verificationNote : null,
              yearsExperience:
                typeof r.yearsExperience === "number" ? r.yearsExperience : null,
              serviceIds: Array.isArray(r.serviceIds) ? r.serviceIds.map(String) : [],
              serviceModes: Array.isArray(r.serviceModes)
                ? (r.serviceModes as BarberProfile["serviceModes"])
                : (["HOME"] as BarberProfile["serviceModes"]),
              shopId: typeof r.shopId === "string" ? r.shopId : null,
              available: r.available === true,
              online: r.online === true,
              availabilityPaused: r.availabilityPaused === true,
              maxRadiusKm: typeof r.maxRadiusKm === "number" ? r.maxRadiusKm : 10,
              baseLat: typeof r.baseLat === "number" ? r.baseLat : null,
              baseLng: typeof r.baseLng === "number" ? r.baseLng : null,
              ratingAvg: typeof r.ratingAvg === "number" ? r.ratingAvg : 0,
              ratingCount: typeof r.ratingCount === "number" ? r.ratingCount : 0,
              stripeOnboardingComplete: r.stripeOnboardingComplete === true,
              stripePayoutsEnabled: r.stripePayoutsEnabled === true,
              activeBookingId:
                typeof r.activeBookingId === "string" ? r.activeBookingId : null,
              portfolioUrls: Array.isArray(r.portfolioUrls)
                ? r.portfolioUrls.map(String)
                : [],
              startingPriceCents:
                typeof r.startingPriceCents === "number" ? r.startingPriceCents : null,
              customServicePrices:
                r.customServicePrices && typeof r.customServicePrices === "object"
                  ? (r.customServicePrices as Record<string, number>)
                  : {},
              customServiceDurations:
                r.customServiceDurations && typeof r.customServiceDurations === "object"
                  ? (r.customServiceDurations as Record<string, number>)
                  : {},
              createdAtMs: toMillis(r.createdAt),
              updatedAtMs: toMillis(r.updatedAt),
            };
          })
          .sort((a, b) => b.createdAtMs - a.createdAtMs);
        onChange((prev) => ({ ...prev, barbers }));
      },
      handleErr("barberos")
    )
  );

  // 3. Shops
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "shops"), limit(200)),
      (snap) => {
        const shops: ShopRecord[] = snap.docs.map((d) => {
          const r = d.data();
          return {
            id: d.id,
            ownerBarberId: String(r.ownerBarberId ?? ""),
            name: String(r.name ?? "Establecimiento"),
            address: String(r.address ?? ""),
            city: String(r.city ?? ""),
            postalCode: String(r.postalCode ?? ""),
            latitude: Number(r.latitude ?? 40.4168),
            longitude: Number(r.longitude ?? -3.7038),
            active: r.active !== false,
            verified: r.verified === true,
          };
        });
        onChange((prev) => ({ ...prev, shops }));
      },
      handleErr("establecimientos")
    )
  );

  // 4. Services catalog
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "services"), limit(100)),
      (snap) => {
        const catalog: ServiceCatalogItem[] = snap.docs.map((d) => {
          const r = d.data();
          return {
            id: d.id,
            name: String(r.name ?? d.id),
            category: (r.category as ServiceCatalogItem["category"]) ?? "HAIRCUT",
            description: typeof r.description === "string" ? r.description : null,
            durationMinutes: Number(r.durationMinutes ?? 30),
            basePriceCents: Number(r.basePriceCents ?? 1500),
            currency: "EUR",
            allowedModes: Array.isArray(r.allowedModes)
              ? (r.allowedModes as ServiceCatalogItem["allowedModes"])
              : ["HOME", "SHOP"],
            active: r.active !== false,
          };
        });
        onChange((prev) => ({ ...prev, services: catalog }));
      },
      handleErr("servicios")
    )
  );

  // 5. Bookings
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "bookings"), limit(400)),
      (snap) => {
        const bookings: BookingRecord[] = snap.docs
          .map((d) => {
            const r = d.data();
            return {
              id: d.id,
              customerId: String(r.customerId ?? ""),
              customerName: typeof r.customerName === "string" ? r.customerName : null,
              barberId: typeof r.barberId === "string" ? r.barberId : null,
              barberName: typeof r.barberName === "string" ? r.barberName : null,
              currentOfferBarberId:
                typeof r.currentOfferBarberId === "string"
                  ? r.currentOfferBarberId
                  : null,
              serviceIds: Array.isArray(r.serviceIds) ? r.serviceIds.map(String) : [],
              serviceNames: Array.isArray(r.serviceNames)
                ? r.serviceNames.map(String)
                : [],
              serviceMode: (r.serviceMode as BookingRecord["serviceMode"]) ?? "HOME",
              status: (r.status as BookingStatus) ?? "requested",
              paymentMethod:
                (r.paymentMethod as BookingRecord["paymentMethod"]) ?? "CASH",
              paymentStatus:
                (r.paymentStatus as BookingRecord["paymentStatus"]) ?? "UNPAID",
              subtotalCents: Number(r.subtotalCents ?? 0),
              homeFeeCents: Number(r.homeFeeCents ?? 0),
              commissionCents: Number(r.commissionCents ?? 0),
              totalCents: Number(r.totalCents ?? 0),
              currency: "EUR" as const,
              publicAreaLabel: String(r.publicAreaLabel ?? "España"),
              city: String(r.city ?? ""),
              approximateLat:
                typeof r.approximateLat === "number" ? r.approximateLat : null,
              approximateLng:
                typeof r.approximateLng === "number" ? r.approximateLng : null,
              estimatedDurationMinutes: Number(r.estimatedDurationMinutes ?? 30),
              scheduledAtMs: toMillis(r.scheduledAt) || toMillis(r.createdAt),
              createdAtMs: toMillis(r.createdAt),
              updatedAtMs: toMillis(r.updatedAt),
              cancellationReason:
                typeof r.cancellationReason === "string" ? r.cancellationReason : null,
              statusHistory: Array.isArray(r.statusHistory)
                ? (r.statusHistory as BookingRecord["statusHistory"])
                : [],
            };
          })
          .sort((a, b) => b.createdAtMs - a.createdAtMs);
        onChange((prev) => ({ ...prev, bookings }));
      },
      handleErr("reservas")
    )
  );

  // 6. Payments (sanitized IDs)
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "payments"), limit(400)),
      (snap) => {
        const payments: PaymentRecord[] = snap.docs
          .map((d) => {
            const r = d.data();
            return {
              id: d.id,
              bookingId: String(r.bookingId ?? ""),
              customerId: String(r.customerId ?? ""),
              barberId: typeof r.barberId === "string" ? r.barberId : null,
              method: (r.method as PaymentRecord["method"]) ?? "CASH",
              status: (r.status as PaymentRecord["status"]) ?? "PENDING",
              amountCents: Number(r.amountCents ?? 0),
              commissionCents: Number(r.commissionCents ?? 0),
              barberNetCents: Number(r.barberNetCents ?? 0),
              refundedAmountCents: Number(r.refundedAmountCents ?? 0),
              currency: "EUR" as const,
              stripePaymentIntentIdMasked: maskStripeIdentifier(
                typeof r.stripePaymentIntentId === "string"
                  ? r.stripePaymentIntentId
                  : null
              ),
              refundReason:
                typeof r.refundReason === "string" ? r.refundReason : null,
              createdAtMs: toMillis(r.createdAt),
              updatedAtMs: toMillis(r.updatedAt),
            };
          })
          .sort((a, b) => b.createdAtMs - a.createdAtMs);
        onChange((prev) => ({ ...prev, payments }));
      },
      handleErr("pagos")
    )
  );

  // 7. Reviews
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "reviews"), limit(300)),
      (snap) => {
        const reviews: ReviewRecord[] = snap.docs
          .map((d) => {
            const r = d.data();
            return {
              id: d.id,
              bookingId: String(r.bookingId ?? d.id),
              customerId: String(r.customerId ?? ""),
              barberId: String(r.barberId ?? ""),
              rating: Number(r.rating ?? 5),
              comment: typeof r.comment === "string" ? r.comment : null,
              publicVisible: r.publicVisible !== false,
              createdAtMs: toMillis(r.createdAt),
            };
          })
          .sort((a, b) => b.createdAtMs - a.createdAtMs);
        onChange((prev) => ({ ...prev, reviews }));
      },
      handleErr("valoraciones")
    )
  );

  // 8. Support Tickets
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "support_tickets"), limit(200)),
      (snap) => {
        const tickets: SupportTicket[] = snap.docs
          .map((d) => {
            const r = d.data();
            return {
              id: d.id,
              userId: String(r.userId ?? ""),
              bookingId: typeof r.bookingId === "string" ? r.bookingId : null,
              category: (r.category as SupportTicket["category"]) ?? "OTHER",
              issueSubtype:
                typeof r.issueSubtype === "string" ? r.issueSubtype : null,
              subject: String(r.subject ?? "Incidencia"),
              description: String(r.description ?? ""),
              status: (r.status as TicketStatus) ?? "OPEN",
              priority: (r.priority as TicketPriority) ?? "MEDIUM",
              assignedTo: typeof r.assignedTo === "string" ? r.assignedTo : null,
              adminNotes: typeof r.adminNotes === "string" ? r.adminNotes : null,
              createdAtMs: toMillis(r.createdAt),
              updatedAtMs: toMillis(r.updatedAt),
            };
          })
          .sort((a, b) => b.updatedAtMs - a.updatedAtMs);
        onChange((prev) => ({ ...prev, tickets }));
      },
      handleErr("incidencias")
    )
  );

  // 9. Audit Logs
  unsubscribers.push(
    onSnapshot(
      query(collection(db, "audit_logs"), orderBy("timestamp", "desc"), limit(200)),
      (snap) => {
        const auditLogs: AuditLogEntry[] = snap.docs.map((d) => {
          const r = d.data();
          return {
            id: d.id,
            actorId: String(r.actorId ?? ""),
            actorRole: String(r.actorRole ?? "SYSTEM"),
            action: String(r.action ?? ""),
            resourceType: String(r.resourceType ?? ""),
            resourceId: String(r.resourceId ?? ""),
            metadata:
              r.metadata && typeof r.metadata === "object"
                ? (r.metadata as Record<string, unknown>)
                : {},
            timestampMs: toMillis(r.timestamp),
          };
        });
        onChange((prev) => ({ ...prev, auditLogs }));
      },
      handleErr("auditoría")
    )
  );

  // 10. Global Settings
  unsubscribers.push(
    onSnapshot(
      doc(db, "settings", "global"),
      (snap) => {
        if (!snap.exists()) return;
        const r = snap.data();
        const merged: PlatformSettingsConfig = {
          ...DEFAULT_ADMIN_SETTINGS,
          platformCommissionBps:
            typeof r.platformCommissionBps === "number"
              ? r.platformCommissionBps
              : DEFAULT_ADMIN_SETTINGS.platformCommissionBps,
          homeServiceFeeCents:
            typeof r.homeServiceFeeCents === "number"
              ? r.homeServiceFeeCents
              : DEFAULT_ADMIN_SETTINGS.homeServiceFeeCents,
          minServicePriceCents:
            typeof r.minServicePriceCents === "number"
              ? r.minServicePriceCents
              : DEFAULT_ADMIN_SETTINGS.minServicePriceCents,
          maxRadiusKm:
            typeof r.maxRadiusKm === "number"
              ? r.maxRadiusKm
              : DEFAULT_ADMIN_SETTINGS.maxRadiusKm,
          offerTimeoutSeconds:
            typeof r.offerTimeoutSeconds === "number"
              ? r.offerTimeoutSeconds
              : DEFAULT_ADMIN_SETTINGS.offerTimeoutSeconds,
          maxDispatchAttempts:
            typeof r.maxDispatchAttempts === "number"
              ? r.maxDispatchAttempts
              : DEFAULT_ADMIN_SETTINGS.maxDispatchAttempts,
          staleLocationMaxAgeSeconds:
            typeof r.staleLocationMaxAgeSeconds === "number"
              ? r.staleLocationMaxAgeSeconds
              : DEFAULT_ADMIN_SETTINGS.staleLocationMaxAgeSeconds,
          supportEmail:
            typeof r.supportEmail === "string"
              ? r.supportEmail
              : DEFAULT_ADMIN_SETTINGS.supportEmail,
          availableCities: Array.isArray(r.availableCities)
            ? r.availableCities.map(String)
            : DEFAULT_ADMIN_SETTINGS.availableCities,
          coverageZones: Array.isArray(r.coverageZones)
            ? r.coverageZones.map(String)
            : DEFAULT_ADMIN_SETTINGS.coverageZones,
          operatingHours:
            typeof r.operatingHours === "string"
              ? r.operatingHours
              : DEFAULT_ADMIN_SETTINGS.operatingHours,
          cancellationPolicyText:
            typeof r.cancellationPolicyText === "string"
              ? r.cancellationPolicyText
              : DEFAULT_ADMIN_SETTINGS.cancellationPolicyText,
          bookingPolicyText:
            typeof r.bookingPolicyText === "string"
              ? r.bookingPolicyText
              : DEFAULT_ADMIN_SETTINGS.bookingPolicyText,
          legalTermsText:
            typeof r.legalTermsText === "string"
              ? r.legalTermsText
              : DEFAULT_ADMIN_SETTINGS.legalTermsText,
          privacyPolicyText:
            typeof r.privacyPolicyText === "string"
              ? r.privacyPolicyText
              : DEFAULT_ADMIN_SETTINGS.privacyPolicyText,
          promotions: Array.isArray(r.promotions)
            ? (r.promotions as PlatformSettingsConfig["promotions"])
            : DEFAULT_ADMIN_SETTINGS.promotions,
          notificationTemplates:
            r.notificationTemplates && typeof r.notificationTemplates === "object"
              ? (r.notificationTemplates as Record<string, string>)
              : DEFAULT_ADMIN_SETTINGS.notificationTemplates,
        };
        onChange((prev) => ({ ...prev, settings: merged }));
      },
      handleErr("configuración")
    )
  );

  // 11. RTDB Live Barber Locations
  const locationsRef = ref(rtdb, "barberLocations");
  const rtdbUnsub = onValue(
    locationsRef,
    (snap) => {
      const val = snap.val() as Record<string, Record<string, unknown>> | null;
      const liveLocations: Record<string, LiveBarberLocation> = {};
      if (val && typeof val === "object") {
        for (const [barberId, loc] of Object.entries(val)) {
          if (!loc || typeof loc.lat !== "number" || typeof loc.lng !== "number") {
            continue;
          }
          liveLocations[barberId] = {
            barberId,
            lat: loc.lat,
            lng: loc.lng,
            online: loc.online === true,
            available: loc.available === true,
            approvalStatus:
              (loc.approvalStatus as BarberApprovalStatus) ?? "APPROVED",
            activeBookingId:
              typeof loc.activeBookingId === "string" ? loc.activeBookingId : null,
            updatedAtMs:
              typeof loc.updatedAt === "number" ? loc.updatedAt : Date.now(),
            accuracyMeters:
              typeof loc.accuracy === "number" ? loc.accuracy : null,
            speedMps: typeof loc.speed === "number" ? loc.speed : null,
          };
        }
      }
      onChange((prev) => ({ ...prev, liveLocations }));
    },
    handleErr("ubicaciones RTDB")
  );
  unsubscribers.push(rtdbUnsub);

  return () => {
    for (const unsub of unsubscribers) {
      try {
        unsub();
      } catch {
        // Ignore cleanup errors
      }
    }
  };
}

// =============================================================================
// SERVER-AUTHORITATIVE CLOUD FUNCTIONS CALLABLES
// =============================================================================

export async function callAdminVerifyAccess(services: FirebaseServices) {
  const fn = httpsCallable<
    Record<string, never>,
    { uid: string; email: string | null; role: "ADMIN"; claimsSynced: boolean }
  >(services.functions, "adminVerifyAccess");
  const res = await fn({});
  return res.data;
}

export async function callApproveBarber(
  services: FirebaseServices,
  payload: {
    barberId: string;
    decision: "APPROVED" | "REJECTED" | "SUSPENDED";
    reason?: string;
  }
) {
  const fn = httpsCallable(services.functions, "approveBarber");
  const res = await fn(payload);
  return res.data;
}

export async function callSetUserSuspension(
  services: FirebaseServices,
  payload: { targetUid: string; suspended: boolean; reason: string }
) {
  const fn = httpsCallable(services.functions, "adminSetUserSuspension");
  const res = await fn(payload);
  return res.data;
}

export async function callDeleteUserAccountGdpr(
  services: FirebaseServices,
  targetUid: string
) {
  const fn = httpsCallable(services.functions, "deleteUserAccount");
  const res = await fn({ targetUid });
  return res.data;
}

export async function callListBarberDocuments(
  services: FirebaseServices,
  barberId: string
): Promise<BarberVerificationDocument[]> {
  const fn = httpsCallable<
    { barberId: string },
    { barberId: string; documents: BarberVerificationDocument[] }
  >(services.functions, "adminListBarberDocuments");
  const res = await fn({ barberId });
  return res.data.documents ?? [];
}

export async function callAdminUpdateBookingStatus(
  services: FirebaseServices,
  payload: { bookingId: string; newStatus?: BookingStatus; reason: string }
) {
  const fn = httpsCallable(services.functions, "adminUpdateBookingStatus");
  const res = await fn(payload);
  return res.data;
}

export async function callAdminIssueRefund(
  services: FirebaseServices,
  payload: { paymentId: string; amountCents?: number; reason: string }
) {
  const fn = httpsCallable(services.functions, "adminIssueRefund");
  const res = await fn(payload);
  return res.data;
}

export async function callAdminUpdatePlatformSettings(
  services: FirebaseServices,
  settings: PlatformSettingsConfig
) {
  const fn = httpsCallable(services.functions, "adminUpdatePlatformSettings");
  const res = await fn(settings);
  return res.data;
}

export async function callAdminUpsertService(
  services: FirebaseServices,
  service: {
    serviceId: string;
    name: string;
    category: ServiceCatalogItem["category"];
    description: string | null;
    durationMinutes: number;
    basePriceCents: number;
    allowedModes: ServiceCatalogItem["allowedModes"];
    active: boolean;
  }
) {
  const fn = httpsCallable(services.functions, "adminUpsertService");
  const res = await fn(service);
  return res.data;
}

export async function callAdminUpsertShop(
  services: FirebaseServices,
  shop: {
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
  }
) {
  const fn = httpsCallable(services.functions, "adminUpsertShop");
  const res = await fn(shop);
  return res.data;
}

export async function callAdminUpdateSupportTicket(
  services: FirebaseServices,
  payload: {
    ticketId: string;
    status: TicketStatus;
    priority: TicketPriority;
    assignedTo: string | null;
    issueSubtype?: string | null;
    adminNotes: string | null;
  }
) {
  const fn = httpsCallable(services.functions, "adminUpdateSupportTicket");
  const res = await fn(payload);
  return res.data;
}

export async function callGetStripeConnectSummary(
  services: FirebaseServices
): Promise<StripeConnectAccountSummary[]> {
  const fn = httpsCallable<
    Record<string, never>,
    { accounts: StripeConnectAccountSummary[] }
  >(services.functions, "adminGetStripeConnectSummary");
  const res = await fn({});
  return res.data.accounts ?? [];
}
