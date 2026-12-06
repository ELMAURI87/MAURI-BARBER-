import { FieldValue } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { geohashForLocation } from "geofire-common";
import { z } from "zod";
import {
  APP_CHECK_ENFORCED,
  auth,
  createStripeClient,
  db,
  REGION,
  rtdb,
  storage,
  STRIPE_SECRET_KEY,
} from "../config/firebase";
import { BookingStatus, StatusHistoryEntry } from "../types/domain";
import { isValidSpanishPostalCode, isWithinSpainBounds } from "../utils/domainLogic";
import {
  assertNotRateLimited,
  requireAuth,
  sendUserNotification,
  writeAuditLog,
} from "../utils/security";

const suspendUserSchema = z.object({
  targetUid: z.string().min(1).max(128),
  suspended: z.boolean(),
  reason: z.string().min(5).max(400),
});

const listBarberDocsSchema = z.object({
  barberId: z.string().min(1).max(128),
});

const adminBookingOverrideSchema = z.object({
  bookingId: z.string().min(1).max(128),
  newStatus: z
    .enum([
      "requested",
      "searching",
      "offered",
      "accepted",
      "barber_en_route",
      "arrived",
      "in_service",
      "completed",
      "cancelled",
      "expired",
    ])
    .optional(),
  reason: z.string().min(10).max(500),
});

const adminIssueRefundSchema = z.object({
  paymentId: z.string().min(1).max(128),
  amountCents: z.number().int().positive().max(1_000_000).optional(),
  reason: z.string().min(10).max(500),
});

const promotionSchema = z.object({
  id: z.string().min(1).max(64),
  code: z.string().min(2).max(32),
  description: z.string().min(2).max(200),
  discountPercent: z.number().int().min(1).max(80),
  active: z.boolean(),
});

const adminUpdateSettingsSchema = z.object({
  platformCommissionBps: z.number().int().min(0).max(5000),
  homeServiceFeeCents: z.number().int().min(0).max(10000),
  offerTimeoutSeconds: z.number().int().min(15).max(300),
  maxDispatchAttempts: z.number().int().min(1).max(20),
  staleLocationMaxAgeSeconds: z.number().int().min(30).max(900),
  supportEmail: z.string().email().max(160).optional().nullable(),
  minServicePriceCents: z.number().int().min(100).max(50000).optional(),
  maxRadiusKm: z.number().int().min(1).max(50).optional(),
  availableCities: z.array(z.string().min(2).max(60)).max(50).optional(),
  coverageZones: z.array(z.string().min(2).max(100)).max(100).optional(),
  operatingHours: z.string().max(160).optional().nullable(),
  cancellationPolicyText: z.string().max(2000).optional().nullable(),
  bookingPolicyText: z.string().max(2000).optional().nullable(),
  legalTermsText: z.string().max(4000).optional().nullable(),
  privacyPolicyText: z.string().max(4000).optional().nullable(),
  promotions: z.array(promotionSchema).max(30).optional(),
  notificationTemplates: z.record(z.string().max(64), z.string().max(400)).optional(),
});

const adminUpsertServiceSchema = z.object({
  serviceId: z
    .string()
    .min(2)
    .max(64)
    .regex(/^[a-zA-Z0-9_-]+$/),
  name: z.string().min(2).max(80),
  category: z.enum(["HAIRCUT", "BEARD", "SHAVE", "TREATMENT", "COMBO"]),
  description: z.string().max(400).optional().nullable(),
  durationMinutes: z.number().int().min(5).max(240),
  basePriceCents: z.number().int().min(100).max(100000),
  allowedModes: z.array(z.enum(["HOME", "SHOP"])).min(1).max(2),
  active: z.boolean(),
});

const adminUpdateSupportTicketSchema = z.object({
  ticketId: z.string().min(1).max(128),
  status: z.enum(["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED"]),
  priority: z.enum(["LOW", "MEDIUM", "HIGH", "URGENT"]),
  assignedTo: z.string().max(120).optional().nullable(),
  issueSubtype: z.string().max(80).optional().nullable(),
  adminNotes: z.string().max(2000).optional().nullable(),
});

const adminUpsertShopSchema = z.object({
  shopId: z
    .string()
    .min(2)
    .max(64)
    .regex(/^[a-zA-Z0-9_-]+$/),
  ownerBarberId: z.string().max(128).optional().nullable(),
  name: z.string().min(2).max(100),
  address: z.string().min(5).max(200),
  city: z.string().min(2).max(80),
  postalCode: z.string().refine(isValidSpanishPostalCode, "Código postal español inválido"),
  latitude: z.number().min(-90).max(90),
  longitude: z.number().min(-180).max(180),
  active: z.boolean(),
  verified: z.boolean(),
});

/**
 * Verifies admin authorization on the server (never trusts client-side checks alone).
 * Synchronizes `role: "ADMIN"` custom claim and `/admins/{uid}` membership if the
 * authenticated caller is the verified bootstrapped platform owner.
 */
export const adminVerifyAccess = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminVerifyAccess", 30, 60);

    const authUser = await auth.getUser(actor.uid);
    const currentClaims = authUser.customClaims ?? {};
    let claimsSynced = false;

    if (currentClaims.role !== "ADMIN") {
      await auth.setCustomUserClaims(actor.uid, {
        ...currentClaims,
        role: "ADMIN",
      });
      claimsSynced = true;
    }

    const adminRef = db.collection("admins").doc(actor.uid);
    const adminSnap = await adminRef.get();
    if (!adminSnap.exists) {
      await adminRef.set({
        uid: actor.uid,
        email: actor.email,
        grantedBy: "system_bootstrap",
        grantedAt: FieldValue.serverTimestamp(),
      });
    }

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action: "ADMIN_PANEL_ACCESS_VERIFIED",
      resourceType: "admin_session",
      resourceId: actor.uid,
      metadata: { claimsSynced },
    });

    return {
      uid: actor.uid,
      email: actor.email,
      role: "ADMIN" as const,
      claimsSynced,
    };
  }
);

/**
 * Suspends or reactivates a customer or barber account in both Firestore and Firebase Auth.
 */
export const adminSetUserSuspension = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminSetUserSuspension", 25, 60);

    const parsed = suspendUserSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const { targetUid, suspended, reason } = parsed.data;
    if (targetUid === actor.uid) {
      throw new HttpsError(
        "failed-precondition",
        "No puedes suspender tu propia cuenta de administrador."
      );
    }

    const userRef = db.collection("users").doc(targetUid);
    const userSnap = await userRef.get();
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "Usuario no encontrado.");
    }

    await auth.updateUser(targetUid, { disabled: suspended });
    if (suspended) {
      await auth.revokeRefreshTokens(targetUid);
    }

    await userRef.update({
      active: !suspended,
      updatedAt: FieldValue.serverTimestamp(),
    });

    // If user also has a barber profile and is being suspended, take them offline immediately.
    const barberRef = db.collection("barbers").doc(targetUid);
    const barberSnap = await barberRef.get();
    if (barberSnap.exists && suspended) {
      await Promise.all([
        barberRef.update({
          approvalStatus: "SUSPENDED",
          available: false,
          online: false,
          updatedAt: FieldValue.serverTimestamp(),
        }),
        rtdb.ref(`barberLocations/${targetUid}`).remove(),
      ]);
    }

    await Promise.all([
      sendUserNotification({
        userId: targetUid,
        title: suspended ? "Cuenta suspendida" : "Cuenta reactivada",
        body: suspended
          ? `Tu cuenta ha sido suspendida temporalmente. Motivo: ${reason}`
          : "Tu cuenta de MAURI BARBER ha sido reactivada.",
        type: "SYSTEM",
      }),
      writeAuditLog({
        actorId: actor.uid,
        actorRole: "ADMIN",
        action: suspended ? "USER_SUSPENDED" : "USER_REACTIVATED",
        resourceType: "user",
        resourceId: targetUid,
        metadata: { reason, suspended },
      }),
    ]);

    return { targetUid, active: !suspended };
  }
);

/**
 * Generates short-lived (15 min) signed URLs for barber administrative verification documents
 * stored privately under `barbers/{barberId}/verification/`.
 */
export const adminListBarberDocuments = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminListBarberDocuments", 40, 60);

    const parsed = listBarberDocsSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const { barberId } = parsed.data;
    const prefix = `barbers/${barberId}/verification/`;
    const documents: Array<{
      name: string;
      contentType: string;
      sizeBytes: number;
      updatedAt: string | null;
      signedUrl: string;
    }> = [];

    try {
      const bucket = storage.bucket();
      const [files] = await bucket.getFiles({ prefix, maxResults: 20 });
      const expiresAt = Date.now() + 15 * 60 * 1000;

      for (const file of files) {
        if (file.name.endsWith("/")) continue;
        const [signedUrl] = await file.getSignedUrl({
          action: "read",
          expires: expiresAt,
        });
        documents.push({
          name: file.name.replace(prefix, ""),
          contentType: String(file.metadata.contentType ?? "application/octet-stream"),
          sizeBytes: Number(file.metadata.size ?? 0),
          updatedAt: (file.metadata.updated as string | undefined) ?? null,
          signedUrl,
        });
      }
    } catch (err) {
      console.warn("adminListBarberDocuments warning", {
        barberId,
        error: err instanceof Error ? err.message : String(err),
      });
    }

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action: "BARBER_VERIFICATION_DOCS_VIEWED",
      resourceType: "barber",
      resourceId: barberId,
      metadata: { documentCount: documents.length },
    });

    return { barberId, documents };
  }
);

/**
 * Audited administrative intervention on a booking (e.g., force-cancel stuck dispatch,
 * record dispute note, or audited post-completion correction with mandatory justification).
 */
export const adminUpdateBookingStatus = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminUpdateBookingStatus", 20, 60);

    const parsed = adminBookingOverrideSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const { bookingId, newStatus, reason } = parsed.data;
    const bookingRef = db.collection("bookings").doc(bookingId);
    const snap = await bookingRef.get();
    if (!snap.exists) {
      throw new HttpsError("not-found", "Reserva no encontrada.");
    }

    const existing = snap.data()!;
    const previousStatus = String(existing.status) as BookingStatus;
    const targetStatus: BookingStatus = newStatus ?? previousStatus;

    const historyEntry: StatusHistoryEntry = {
      status: targetStatus,
      changedBy: actor.uid,
      actorRole: "ADMIN",
      note: `[ADMIN] ${reason}`,
      timestampIso: new Date().toISOString(),
    };

    const updates: Record<string, unknown> = {
      status: targetStatus,
      statusHistory: FieldValue.arrayUnion(historyEntry),
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (targetStatus === "cancelled") {
      updates.cancellationReason = reason;
      updates.cancelledBy = actor.uid;
    }

    await bookingRef.update(updates);

    // Free barber activeBookingId if an active booking was cancelled/expired by admin
    const barberId = existing.barberId as string | undefined;
    if (
      barberId &&
      (targetStatus === "cancelled" || targetStatus === "expired") &&
      previousStatus !== "completed"
    ) {
      await db.collection("barbers").doc(barberId).update({
        activeBookingId: null,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action:
        previousStatus === "completed"
          ? "COMPLETED_BOOKING_AUDITED_OVERRIDE"
          : "BOOKING_ADMIN_UPDATED",
      resourceType: "booking",
      resourceId: bookingId,
      metadata: {
        previousStatus,
        targetStatus,
        reason,
      },
    });

    return { bookingId, previousStatus, status: targetStatus };
  }
);

/**
 * Audited full or partial refund processor.
 * - CARD payments: triggers Stripe Refunds API (`stripe.refunds.create`).
 * - CASH payments: records audited adjustment / cash refund entry without raw bank data.
 * Never mutates a payment without recording an immutable audit_logs entry.
 */
export const adminIssueRefund = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [STRIPE_SECRET_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminIssueRefund", 10, 60);

    const parsed = adminIssueRefundSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const { paymentId, amountCents, reason } = parsed.data;
    const paymentRef = db.collection("payments").doc(paymentId);
    const paymentSnap = await paymentRef.get();
    if (!paymentSnap.exists) {
      throw new HttpsError("not-found", "Registro de pago no encontrado.");
    }

    const payment = paymentSnap.data()!;
    const totalAmountCents = Number(payment.amountCents ?? 0);
    const refundAmount = amountCents ?? totalAmountCents;

    if (refundAmount <= 0 || refundAmount > totalAmountCents) {
      throw new HttpsError(
        "invalid-argument",
        "El importe de reembolso excede el total cobrado."
      );
    }
    if (payment.status === "REFUNDED") {
      throw new HttpsError(
        "failed-precondition",
        "Este pago ya fue reembolsado en su totalidad."
      );
    }

    const isFullRefund = refundAmount >= totalAmountCents;
    let stripeRefundId: string | null = null;

    if (payment.method === "CARD" && payment.stripePaymentIntentId) {
      const stripe = createStripeClient();
      const refund = await stripe.refunds.create(
        {
          payment_intent: String(payment.stripePaymentIntentId),
          amount: refundAmount,
          reason: "requested_by_customer",
          metadata: {
            adminUid: actor.uid,
            bookingId: String(payment.bookingId ?? ""),
            auditReason: reason.slice(0, 200),
          },
        },
        {
          idempotencyKey: `admin_refund_${paymentId}_${refundAmount}`,
        }
      );
      stripeRefundId = refund.id;
    }

    const nextPaymentStatus = isFullRefund ? "REFUNDED" : "PARTIALLY_REFUNDED";
    await paymentRef.update({
      status: nextPaymentStatus,
      refundedAmountCents: refundAmount,
      refundReason: reason,
      stripeRefundId,
      refundedBy: actor.uid,
      updatedAt: FieldValue.serverTimestamp(),
    });

    const bookingId = payment.bookingId as string | undefined;
    if (bookingId && isFullRefund) {
      await db.collection("bookings").doc(bookingId).update({
        paymentStatus: "REFUNDED",
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    if (payment.customerId) {
      await sendUserNotification({
        userId: String(payment.customerId),
        title: isFullRefund ? "Reembolso procesado" : "Reembolso parcial procesado",
        body: `Se ha tramitado un reembolso de ${(refundAmount / 100).toFixed(2)} €.`,
        type: "PAYMENT",
        bookingId,
      });
    }

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action: "ADMIN_REFUND_ISSUED",
      resourceType: "payment",
      resourceId: paymentId,
      metadata: {
        bookingId: bookingId ?? null,
        method: payment.method,
        refundAmountCents: refundAmount,
        isFullRefund,
        stripeRefundId,
        reason,
      },
    });

    return {
      paymentId,
      status: nextPaymentStatus,
      refundAmountCents: refundAmount,
      stripeRefundId,
    };
  }
);

/**
 * Updates global platform configuration (`settings/global`) with strict server-side
 * schema validation and mandatory audit logging.
 */
export const adminUpdatePlatformSettings = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminUpdatePlatformSettings", 20, 60);

    const parsed = adminUpdateSettingsSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const payload = {
      ...parsed.data,
      defaultCurrency: "EUR" as const,
      updatedBy: actor.uid,
      updatedAt: FieldValue.serverTimestamp(),
    };

    await db.collection("settings").doc("global").set(payload, { merge: true });

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action: "PLATFORM_SETTINGS_UPDATED",
      resourceType: "settings",
      resourceId: "global",
      metadata: {
        platformCommissionBps: parsed.data.platformCommissionBps,
        homeServiceFeeCents: parsed.data.homeServiceFeeCents,
        offerTimeoutSeconds: parsed.data.offerTimeoutSeconds,
        citiesCount: parsed.data.availableCities?.length ?? null,
        promotionsCount: parsed.data.promotions?.length ?? null,
      },
    });

    return { updated: true };
  }
);

/**
 * Creates or updates a catalog service in `services/{serviceId}` with full audit trail.
 */
export const adminUpsertService = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminUpsertService", 30, 60);

    const parsed = adminUpsertServiceSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const { serviceId, ...fields } = parsed.data;
    const serviceRef = db.collection("services").doc(serviceId);
    const existing = await serviceRef.get();

    await serviceRef.set(
      {
        ...fields,
        description: fields.description ?? null,
        currency: "EUR",
        createdAt: existing.exists
          ? existing.data()?.createdAt ?? FieldValue.serverTimestamp()
          : FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action: existing.exists ? "SERVICE_UPDATED" : "SERVICE_CREATED",
      resourceType: "service",
      resourceId: serviceId,
      metadata: {
        name: fields.name,
        basePriceCents: fields.basePriceCents,
        active: fields.active,
      },
    });

    return { serviceId, active: fields.active };
  }
);

/**
 * Updates a support ticket / incident with responsible assignee, status, priority, and notes.
 */
export const adminUpdateSupportTicket = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminUpdateSupportTicket", 40, 60);

    const parsed = adminUpdateSupportTicketSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const { ticketId, status, priority, assignedTo, issueSubtype, adminNotes } =
      parsed.data;
    const ticketRef = db.collection("support_tickets").doc(ticketId);
    const snap = await ticketRef.get();
    if (!snap.exists) {
      throw new HttpsError("not-found", "Incidencia no encontrada.");
    }

    const existing = snap.data()!;
    await ticketRef.update({
      status,
      priority,
      assignedTo: assignedTo ?? null,
      issueSubtype: issueSubtype ?? existing.issueSubtype ?? null,
      adminNotes: adminNotes ?? null,
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (existing.userId && (status === "RESOLVED" || status === "CLOSED")) {
      await sendUserNotification({
        userId: String(existing.userId),
        title: "Actualización de tu incidencia",
        body: `Tu consulta "${String(existing.subject ?? "")}" ha pasado a estado ${status}.`,
        type: "SUPPORT",
        bookingId: (existing.bookingId as string | undefined) ?? undefined,
      });
    }

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action: "SUPPORT_TICKET_UPDATED",
      resourceType: "support_ticket",
      resourceId: ticketId,
      metadata: {
        previousStatus: existing.status,
        status,
        priority,
        assignedTo: assignedTo ?? null,
      },
    });

    return { ticketId, status, priority };
  }
);

/**
 * Returns sanitized Stripe Connect payout readiness & account status for barbers.
 * Never returns raw IBANs, routing numbers, or sensitive bank credentials.
 */
export const adminGetStripeConnectSummary = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminGetStripeConnectSummary", 20, 60);

    const barbersSnap = await db.collection("barbers").limit(200).get();
    const summaries = await Promise.all(
      barbersSnap.docs.map(async (bDoc) => {
        const b = bDoc.data();
        const payoutSnap = await bDoc.ref.collection("private").doc("payout").get();
        const p = payoutSnap.data();
        const rawAccountId = typeof p?.stripeAccountId === "string" ? p.stripeAccountId : null;
        const maskedAccountId = rawAccountId
          ? `acct_••••${rawAccountId.slice(-4)}`
          : null;

        return {
          barberId: bDoc.id,
          displayName: String(b.displayName ?? "Barbero"),
          businessName: (b.businessName as string | null) ?? null,
          city: (b.city as string | null) ?? null,
          approvalStatus: String(b.approvalStatus ?? "PENDING"),
          maskedStripeAccountId: maskedAccountId,
          detailsSubmitted: p?.detailsSubmitted === true || b.stripeOnboardingComplete === true,
          chargesEnabled: p?.chargesEnabled === true,
          payoutsEnabled: p?.payoutsEnabled === true || b.stripePayoutsEnabled === true,
        };
      })
    );

    return { accounts: summaries };
  }
);

/**
 * Creates or updates a physical barber shop (`shops/{shopId}`) with Spain bounds validation
 * and audit logging.
 */
export const adminUpsertShop = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "adminUpsertShop", 30, 60);

    const parsed = adminUpsertShopSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const { shopId, ownerBarberId, latitude, longitude, ...fields } = parsed.data;
    if (!isWithinSpainBounds(latitude, longitude)) {
      throw new HttpsError(
        "failed-precondition",
        "Las coordenadas del establecimiento deben encontrarse dentro de España."
      );
    }

    const shopRef = db.collection("shops").doc(shopId);
    const existing = await shopRef.get();
    const geohash = geohashForLocation([latitude, longitude]);

    await shopRef.set(
      {
        ...fields,
        ownerBarberId: ownerBarberId?.trim() || actor.uid,
        latitude,
        longitude,
        geohash,
        createdAt: existing.exists
          ? existing.data()?.createdAt ?? FieldValue.serverTimestamp()
          : FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action: existing.exists ? "SHOP_UPDATED" : "SHOP_CREATED",
      resourceType: "shop",
      resourceId: shopId,
      metadata: {
        name: fields.name,
        city: fields.city,
        active: fields.active,
        verified: fields.verified,
      },
    });

    return { shopId, active: fields.active, verified: fields.verified };
  }
);

