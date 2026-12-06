import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { geohashForLocation } from "geofire-common";
import { z } from "zod";
import {
  APP_CHECK_ENFORCED,
  createStripeClient,
  db,
  GOOGLE_ROUTES_API_KEY,
  REGION,
  rtdb,
  STRIPE_SECRET_KEY,
} from "../config/firebase";
import {
  dispatchBookingToNextCandidate,
  searchNearbyEligibleBarbers,
} from "../services/dispatchService";
import { BookingStatus, ExistingBookingSlot, StatusHistoryEntry } from "../types/domain";
import {
  calculateBookingPricing,
  canTransitionBookingStatus,
  hasScheduleConflict,
  isImmediateExecutionWindow,
  isTerminalBookingStatus,
  isValidSpanishPostalCode,
  isWithinSpainBounds,
  roundApproximateCoords,
} from "../utils/domainLogic";
import {
  assertNotRateLimited,
  loadPlatformSettings,
  requireAuth,
  sendUserNotification,
  writeAuditLog,
} from "../utils/security";

const findNearbySchema = z.object({
  lat: z.number().min(-90).max(90),
  lng: z.number().min(-180).max(180),
  serviceIds: z.array(z.string().min(1).max(64)).min(1).max(10),
  serviceMode: z.enum(["HOME", "SHOP"]),
  scheduledAtIso: z.string().datetime().optional(),
  shopId: z.string().min(1).max(128).nullable().optional(),
  maxResults: z.number().int().min(1).max(20).optional(),
});

const createBookingSchema = z.object({
  serviceIds: z.array(z.string().min(1).max(64)).min(1).max(10),
  serviceMode: z.enum(["HOME", "SHOP"]),
  shopId: z.string().min(1).max(128).nullable().optional(),
  preferredBarberId: z.string().min(1).max(128).nullable().optional(),
  paymentMethod: z.enum(["CARD", "CASH"]),
  scheduledAtIso: z.string().datetime(),
  idempotencyKey: z.string().min(8).max(100),
  publicAreaLabel: z.string().min(2).max(120),
  address: z.object({
    exactAddress: z.string().min(5).max(200),
    streetNumber: z.string().max(20).optional(),
    floorDoor: z.string().max(40).optional(),
    postalCode: z.string().refine(isValidSpanishPostalCode, "Invalid Spanish postal code"),
    city: z.string().min(2).max(80),
    exactLat: z.number().min(-90).max(90),
    exactLng: z.number().min(-180).max(180),
    accessNotes: z.string().max(300).optional(),
  }),
});

const bookingIdSchema = z.object({
  bookingId: z.string().min(1).max(128),
});

const cancelBookingSchema = z.object({
  bookingId: z.string().min(1).max(128),
  reason: z.string().min(3).max(300),
});

const completeBookingSchema = z.object({
  bookingId: z.string().min(1).max(128),
  cashCollected: z.boolean().optional(),
});

export const findNearbyBarbers = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [GOOGLE_ROUTES_API_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request);
    await assertNotRateLimited(actor.uid, "findNearbyBarbers", 30, 60);

    const parsed = findNearbySchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }
    const input = parsed.data;
    if (!isWithinSpainBounds(input.lat, input.lng)) {
      throw new HttpsError(
        "failed-precondition",
        "Mauri Barber opera actualmente únicamente en territorio español."
      );
    }

    const serviceDocs = await Promise.all(
      input.serviceIds.map((id) => db.collection("services").doc(id).get())
    );
    let estimatedDurationMinutes = 0;
    for (const doc of serviceDocs) {
      if (!doc.exists || doc.data()?.active !== true) {
        throw new HttpsError("not-found", `Servicio no disponible: ${doc.id}`);
      }
      estimatedDurationMinutes += Number(doc.data()?.durationMinutes ?? 30);
    }

    const scheduledAtMs = input.scheduledAtIso
      ? Date.parse(input.scheduledAtIso)
      : Date.now();

    const barbers = await searchNearbyEligibleBarbers({
      lat: input.lat,
      lng: input.lng,
      serviceIds: input.serviceIds,
      serviceMode: input.serviceMode,
      scheduledAtMs,
      estimatedDurationMinutes,
      shopId: input.shopId ?? null,
      maxResults: input.maxResults ?? 10,
    });

    return { barbers };
  }
);

export const createBooking = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [GOOGLE_ROUTES_API_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request, ["CUSTOMER", "ADMIN"]);
    await assertNotRateLimited(actor.uid, "createBooking", 10, 60);

    const parsed = createBookingSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }
    const input = parsed.data;

    if (!isWithinSpainBounds(input.address.exactLat, input.address.exactLng)) {
      throw new HttpsError(
        "failed-precondition",
        "La dirección debe encontrarse dentro de España."
      );
    }

    const userSnap = await db.collection("users").doc(actor.uid).get();
    const userData = userSnap.data();
    if (!userSnap.exists || userData?.active !== true) {
      throw new HttpsError("failed-precondition", "Perfil de cliente no activo.");
    }
    const customerPhone = (userData?.phoneNumber as string | undefined) ?? actor.phoneNumber;
    if (!customerPhone) {
      throw new HttpsError(
        "failed-precondition",
        "Debes verificar tu número de teléfono antes de solicitar una reserva."
      );
    }

    // Resolve authoritative service pricing and duration from Firestore catalog
    const serviceSnaps = await Promise.all(
      input.serviceIds.map((id) => db.collection("services").doc(id).get())
    );
    let subtotalCents = 0;
    let estimatedDurationMinutes = 0;
    for (const snap of serviceSnaps) {
      if (!snap.exists || snap.data()?.active !== true) {
        throw new HttpsError("not-found", `Servicio no disponible: ${snap.id}`);
      }
      const sData = snap.data()!;
      const allowedModes = (sData.allowedModes as string[]) ?? [];
      if (!allowedModes.includes(input.serviceMode)) {
        throw new HttpsError(
          "failed-precondition",
          `El servicio ${sData.name} no admite modalidad ${input.serviceMode}.`
        );
      }
      subtotalCents += Number(sData.basePriceCents);
      estimatedDurationMinutes += Number(sData.durationMinutes);
    }

    const settings = await loadPlatformSettings();
    const pricing = calculateBookingPricing(subtotalCents, input.serviceMode, settings);

    const scheduledMs = Date.parse(input.scheduledAtIso);
    if (!Number.isFinite(scheduledMs) || scheduledMs < Date.now() - 5 * 60 * 1000) {
      throw new HttpsError(
        "invalid-argument",
        "La fecha programada debe ser presente o futura."
      );
    }

    const { approximateLat, approximateLng } = roundApproximateCoords(
      input.address.exactLat,
      input.address.exactLng
    );
    const geohash = geohashForLocation([approximateLat, approximateLng]);

    // Prevent duplicate bookings via idempotency key + active booking check
    const idemDocId = `booking_${actor.uid}_${input.idempotencyKey}`;
    const idemRef = db.collection("idempotency_keys").doc(idemDocId);
    const bookingRef = db.collection("bookings").doc();

    const activeCustomerBookings = await db
      .collection("bookings")
      .where("customerId", "==", actor.uid)
      .where("status", "in", [
        "requested",
        "searching",
        "offered",
        "accepted",
        "barber_en_route",
        "arrived",
        "in_service",
      ])
      .limit(1)
      .get();

    let createdBookingId = bookingRef.id;
    let isDuplicateReplay = false;

    await db.runTransaction(async (tx) => {
      const idemSnap = await tx.get(idemRef);
      if (idemSnap.exists) {
        createdBookingId = String(idemSnap.data()!.bookingId);
        isDuplicateReplay = true;
        return;
      }

      if (!activeCustomerBookings.empty) {
        throw new HttpsError(
          "already-exists",
          "Ya tienes una reserva activa en curso."
        );
      }

      const nowIso = new Date().toISOString();
      const initialHistory: StatusHistoryEntry[] = [
        {
          status: "requested",
          changedBy: actor.uid,
          actorRole: actor.role,
          note: "Reserva creada por el cliente",
          timestampIso: nowIso,
        },
        {
          status: "searching",
          changedBy: "system",
          actorRole: "SYSTEM",
          note: "Iniciando búsqueda de barberos cercanos",
          timestampIso: nowIso,
        },
      ];

      tx.set(idemRef, {
        bookingId: bookingRef.id,
        userId: actor.uid,
        createdAt: FieldValue.serverTimestamp(),
      });

      tx.set(bookingRef, {
        customerId: actor.uid,
        barberId: null,
        preferredBarberId: input.preferredBarberId ?? null,
        shopId: input.shopId ?? null,
        serviceIds: input.serviceIds,
        serviceMode: input.serviceMode,
        status: "searching" as BookingStatus,
        scheduledAt: Timestamp.fromMillis(scheduledMs),
        estimatedDurationMinutes,
        subtotalCents: pricing.subtotalCents,
        homeFeeCents: pricing.homeFeeCents,
        commissionCents: pricing.commissionCents,
        totalCents: pricing.totalCents,
        currency: pricing.currency,
        paymentMethod: input.paymentMethod,
        paymentStatus: "UNPAID",
        publicAreaLabel: input.publicAreaLabel,
        approximateLat,
        approximateLng,
        geohash,
        currentOfferBarberId: null,
        offerExpiresAt: null,
        offeredBarberIds: [],
        rejectedBarberIds: [],
        statusHistory: initialHistory,
        idempotencyKey: input.idempotencyKey,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      // Exact customer address isolated in private subcollection until acceptance
      tx.set(bookingRef.collection("private").doc("address"), {
        exactAddress: input.address.exactAddress,
        streetNumber: input.address.streetNumber ?? null,
        floorDoor: input.address.floorDoor ?? null,
        postalCode: input.address.postalCode,
        city: input.address.city,
        exactLat: input.address.exactLat,
        exactLng: input.address.exactLng,
        accessNotes: input.address.accessNotes ?? null,
        customerPhone,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    if (isDuplicateReplay) {
      return { bookingId: createdBookingId, deduplicated: true };
    }

    // Set RTDB access gate with addressRevealed = false until a barber accepts
    await Promise.all([
      rtdb.ref(`activeBookingAccess/${createdBookingId}`).set({
        customerId: actor.uid,
        barberId: null,
        status: "searching",
        addressRevealed: false,
        updatedAt: Date.now(),
      }),
      writeAuditLog({
        actorId: actor.uid,
        actorRole: actor.role,
        action: "BOOKING_CREATED",
        resourceType: "booking",
        resourceId: createdBookingId,
        metadata: {
          serviceMode: input.serviceMode,
          paymentMethod: input.paymentMethod,
          totalCents: pricing.totalCents,
        },
      }),
    ]);

    const dispatchResult = await dispatchBookingToNextCandidate(
      createdBookingId,
      "system",
      "SYSTEM"
    );

    return {
      bookingId: createdBookingId,
      deduplicated: false,
      pricing,
      dispatch: dispatchResult,
    };
  }
);

export const dispatchBooking = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [GOOGLE_ROUTES_API_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request, ["CUSTOMER", "ADMIN"]);
    await assertNotRateLimited(actor.uid, "dispatchBooking", 15, 60);

    const parsed = bookingIdSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const bookingSnap = await db.collection("bookings").doc(parsed.data.bookingId).get();
    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Reserva no encontrada.");
    }
    const booking = bookingSnap.data()!;
    if (actor.role !== "ADMIN" && booking.customerId !== actor.uid) {
      throw new HttpsError("permission-denied", "No tienes permiso para despachar esta reserva.");
    }
    if (!["requested", "searching"].includes(booking.status as string)) {
      throw new HttpsError(
        "failed-precondition",
        `La reserva en estado ${booking.status} no se puede despachar.`
      );
    }

    return dispatchBookingToNextCandidate(parsed.data.bookingId, actor.uid, actor.role);
  }
);

export const acceptBooking = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
  },
  async (request) => {
    const actor = await requireAuth(request, ["BARBER"]);
    await assertNotRateLimited(actor.uid, "acceptBooking", 20, 60);

    if (!actor.barberApproved) {
      throw new HttpsError(
        "permission-denied",
        "Solo los barberos aprobados por administración pueden aceptar reservas."
      );
    }

    const parsed = bookingIdSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const bookingRef = db.collection("bookings").doc(parsed.data.bookingId);
    const barberRef = db.collection("barbers").doc(actor.uid);

    let customerId = "";
    let paymentMethod: "CARD" | "CASH" = "CARD";
    let totalCents = 0;
    let commissionCents = 0;

    // Strict atomic transaction preventing race conditions, double acceptance & schedule overlaps
    await db.runTransaction(async (tx) => {
      const activeBookingsQuery = db
        .collection("bookings")
        .where("barberId", "==", actor.uid)
        .where("status", "in", ["accepted", "barber_en_route", "arrived", "in_service"]);
      const blockedSlotsQuery = barberRef.collection("blocked_slots");

      const [bookingSnap, barberSnap, activeBookingsSnap, blockedSnap] = await Promise.all([
        tx.get(bookingRef),
        tx.get(barberRef),
        tx.get(activeBookingsQuery),
        tx.get(blockedSlotsQuery),
      ]);

      if (!bookingSnap.exists) {
        throw new HttpsError("not-found", "Reserva no encontrada.");
      }
      if (!barberSnap.exists || barberSnap.data()?.approvalStatus !== "APPROVED") {
        throw new HttpsError("permission-denied", "Perfil de barbero no aprobado.");
      }

      const barber = barberSnap.data()!;
      const booking = bookingSnap.data()!;
      const currentStatus = booking.status as BookingStatus;
      if (currentStatus !== "offered" || !canTransitionBookingStatus(currentStatus, "accepted")) {
        throw new HttpsError(
          "failed-precondition",
          `La reserva ya no está disponible para aceptación (estado actual: ${currentStatus}).`
        );
      }
      if (booking.currentOfferBarberId !== actor.uid) {
        throw new HttpsError(
          "permission-denied",
          "Esta oferta corresponde a otro profesional."
        );
      }
      const offerExpiresAt = booking.offerExpiresAt as Timestamp | null;
      if (offerExpiresAt && offerExpiresAt.toMillis() < Date.now()) {
        throw new HttpsError("deadline-exceeded", "La oferta ha expirado.");
      }

      const scheduledTs = booking.scheduledAt as Timestamp | undefined;
      const requestedStartMs = scheduledTs ? scheduledTs.toMillis() : Date.now();
      const requestedDuration = Number(booking.estimatedDurationMinutes ?? 30);
      const isImmediate = isImmediateExecutionWindow(requestedStartMs, Date.now());

      if (isImmediate && barber.activeBookingId && barber.activeBookingId !== bookingSnap.id) {
        throw new HttpsError(
          "failed-precondition",
          "Ya tienes otra reserva activa asignada."
        );
      }

      const existingSlots: ExistingBookingSlot[] = [];
      for (const doc of activeBookingsSnap.docs) {
        if (doc.id === bookingRef.id) continue;
        const d = doc.data();
        const ts = d.scheduledAt as Timestamp | undefined;
        existingSlots.push({
          bookingId: doc.id,
          status: d.status as BookingStatus,
          scheduledAtMs: ts ? ts.toMillis() : 0,
          estimatedDurationMinutes: Number(d.estimatedDurationMinutes ?? 30),
        });
      }
      for (const doc of blockedSnap.docs) {
        const d = doc.data();
        const startTs = d.startAt as Timestamp | undefined;
        const endTs = d.endAt as Timestamp | undefined;
        if (startTs && endTs && endTs.toMillis() > startTs.toMillis()) {
          existingSlots.push({
            bookingId: `blocked_${doc.id}`,
            status: "accepted",
            scheduledAtMs: startTs.toMillis(),
            estimatedDurationMinutes: Math.max(
              5,
              Math.ceil((endTs.toMillis() - startTs.toMillis()) / 60_000)
            ),
          });
        }
      }
      if (hasScheduleConflict(requestedStartMs, requestedDuration, existingSlots)) {
        throw new HttpsError(
          "failed-precondition",
          "El horario de esta reserva se solapa con otra cita o bloqueo en tu agenda."
        );
      }

      customerId = String(booking.customerId);
      paymentMethod = booking.paymentMethod as "CARD" | "CASH";
      totalCents = Number(booking.totalCents);
      commissionCents = Number(booking.commissionCents);

      const history: StatusHistoryEntry[] = Array.isArray(booking.statusHistory)
        ? [...booking.statusHistory]
        : [];
      history.push({
        status: "accepted",
        changedBy: actor.uid,
        actorRole: "BARBER",
        note: "Reserva aceptada por el barbero",
        timestampIso: new Date().toISOString(),
      });

      tx.update(bookingRef, {
        status: "accepted" as BookingStatus,
        barberId: actor.uid,
        currentOfferBarberId: null,
        offerExpiresAt: null,
        statusHistory: history.slice(-30),
        updatedAt: FieldValue.serverTimestamp(),
      });

      if (isImmediate) {
        tx.update(barberRef, {
          activeBookingId: bookingRef.id,
          available: false,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      // For cash bookings, create an authoritative CASH_PENDING payment record
      if (paymentMethod === "CASH") {
        const paymentRef = db.collection("payments").doc(`cash_${bookingRef.id}`);
        tx.set(paymentRef, {
          bookingId: bookingRef.id,
          customerId,
          barberId: actor.uid,
          method: "CASH",
          status: "CASH_PENDING",
          amountCents: totalCents,
          commissionCents,
          barberNetCents: totalCents - commissionCents,
          currency: "EUR",
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    });

    // Reveal customer address & live customer location strictly to the accepted barber
    await Promise.all([
      rtdb.ref(`activeBookingAccess/${parsed.data.bookingId}`).update({
        barberId: actor.uid,
        status: "accepted",
        addressRevealed: true,
        updatedAt: Date.now(),
      }),
      sendUserNotification({
        userId: customerId,
        title: "Barbero asignado",
        body: "Tu barbero ha aceptado la reserva y se está preparando para salir.",
        type: "BOOKING_STATUS",
        bookingId: parsed.data.bookingId,
      }),
      writeAuditLog({
        actorId: actor.uid,
        actorRole: "BARBER",
        action: "BOOKING_ACCEPTED",
        resourceType: "booking",
        resourceId: parsed.data.bookingId,
      }),
    ]);

    return { bookingId: parsed.data.bookingId, status: "accepted" };
  }
);

export const rejectBooking = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [GOOGLE_ROUTES_API_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request, ["BARBER"]);
    await assertNotRateLimited(actor.uid, "rejectBooking", 30, 60);

    const parsed = bookingIdSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const bookingRef = db.collection("bookings").doc(parsed.data.bookingId);

    await db.runTransaction(async (tx) => {
      const snap = await tx.get(bookingRef);
      if (!snap.exists) {
        throw new HttpsError("not-found", "Reserva no encontrada.");
      }
      const booking = snap.data()!;
      if (booking.status !== "offered" || booking.currentOfferBarberId !== actor.uid) {
        throw new HttpsError(
          "failed-precondition",
          "No existe una oferta activa dirigida a tu cuenta."
        );
      }

      const history: StatusHistoryEntry[] = Array.isArray(booking.statusHistory)
        ? [...booking.statusHistory]
        : [];
      history.push({
        status: "searching",
        changedBy: actor.uid,
        actorRole: "BARBER",
        note: "Oferta rechazada por el barbero; buscando siguiente candidato",
        timestampIso: new Date().toISOString(),
      });

      tx.update(bookingRef, {
        status: "searching" as BookingStatus,
        currentOfferBarberId: null,
        offerExpiresAt: null,
        rejectedBarberIds: FieldValue.arrayUnion(actor.uid),
        statusHistory: history.slice(-30),
        updatedAt: FieldValue.serverTimestamp(),
      });
    });

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "BARBER",
      action: "BOOKING_OFFER_REJECTED",
      resourceType: "booking",
      resourceId: parsed.data.bookingId,
    });

    const nextDispatch = await dispatchBookingToNextCandidate(
      parsed.data.bookingId,
      "system",
      "SYSTEM"
    );

    return { bookingId: parsed.data.bookingId, nextDispatch };
  }
);

export const cancelBooking = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [STRIPE_SECRET_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request);
    await assertNotRateLimited(actor.uid, "cancelBooking", 15, 60);

    const parsed = cancelBookingSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const bookingRef = db.collection("bookings").doc(parsed.data.bookingId);
    let customerId = "";
    let assignedBarberId: string | null = null;
    let shouldAttemptRefund = false;

    await db.runTransaction(async (tx) => {
      const snap = await tx.get(bookingRef);
      if (!snap.exists) {
        throw new HttpsError("not-found", "Reserva no encontrada.");
      }
      const booking = snap.data()!;
      const currentStatus = booking.status as BookingStatus;

      const isParticipant =
        booking.customerId === actor.uid ||
        booking.barberId === actor.uid ||
        actor.role === "ADMIN";
      if (!isParticipant) {
        throw new HttpsError("permission-denied", "No puedes cancelar esta reserva.");
      }
      if (isTerminalBookingStatus(currentStatus) || !canTransitionBookingStatus(currentStatus, "cancelled")) {
        throw new HttpsError(
          "failed-precondition",
          `No se puede cancelar una reserva en estado ${currentStatus}.`
        );
      }

      customerId = String(booking.customerId);
      assignedBarberId = (booking.barberId as string | null) ?? null;
      shouldAttemptRefund =
        booking.paymentMethod === "CARD" && booking.paymentStatus === "PAID";

      const barberRef = assignedBarberId
        ? db.collection("barbers").doc(assignedBarberId)
        : null;
      const barberSnap = barberRef ? await tx.get(barberRef) : null;

      const history: StatusHistoryEntry[] = Array.isArray(booking.statusHistory)
        ? [...booking.statusHistory]
        : [];
      history.push({
        status: "cancelled",
        changedBy: actor.uid,
        actorRole: actor.role,
        note: parsed.data.reason,
        timestampIso: new Date().toISOString(),
      });

      tx.update(bookingRef, {
        status: "cancelled" as BookingStatus,
        currentOfferBarberId: null,
        offerExpiresAt: null,
        cancellationReason: parsed.data.reason,
        cancelledBy: actor.uid,
        statusHistory: history.slice(-30),
        updatedAt: FieldValue.serverTimestamp(),
      });

      if (barberRef && barberSnap?.exists && barberSnap.data()?.activeBookingId === bookingRef.id) {
        tx.update(barberRef, {
          activeBookingId: null,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    });

    // Trigger real Stripe refund if card payment was already captured
    if (shouldAttemptRefund) {
      const paymentsSnap = await db
        .collection("payments")
        .where("bookingId", "==", parsed.data.bookingId)
        .where("status", "==", "SUCCEEDED")
        .limit(1)
        .get();
      if (!paymentsSnap.empty) {
        const paymentDoc = paymentsSnap.docs[0];
        const paymentIntentId = paymentDoc.data().stripePaymentIntentId as string | undefined;
        if (paymentIntentId) {
          const stripe = createStripeClient();
          const refund = await stripe.refunds.create(
            {
              payment_intent: paymentIntentId,
              reason: "requested_by_customer",
              reverse_transfer: true,
              refund_application_fee: true,
            },
            { idempotencyKey: `refund_${parsed.data.bookingId}` }
          );
          await paymentDoc.ref.update({
            stripeRefundId: refund.id,
            updatedAt: FieldValue.serverTimestamp(),
          });
        }
      }
    }

    // Immediate GDPR/privacy cleanup of temporary RTDB locations and access
    const cleanupOps: Promise<unknown>[] = [
      rtdb.ref(`activeBookingAccess/${parsed.data.bookingId}`).remove(),
      rtdb.ref(`customerLocations/${parsed.data.bookingId}`).remove(),
      writeAuditLog({
        actorId: actor.uid,
        actorRole: actor.role,
        action: "BOOKING_CANCELLED",
        resourceType: "booking",
        resourceId: parsed.data.bookingId,
        metadata: { reason: parsed.data.reason },
      }),
    ];

    if (customerId && customerId !== actor.uid) {
      cleanupOps.push(
        sendUserNotification({
          userId: customerId,
          title: "Reserva cancelada",
          body: `Tu reserva ha sido cancelada: ${parsed.data.reason}`,
          type: "BOOKING_STATUS",
          bookingId: parsed.data.bookingId,
        })
      );
    }
    if (assignedBarberId && assignedBarberId !== actor.uid) {
      cleanupOps.push(
        sendUserNotification({
          userId: assignedBarberId,
          title: "Reserva cancelada",
          body: `La reserva ha sido cancelada: ${parsed.data.reason}`,
          type: "BOOKING_STATUS",
          bookingId: parsed.data.bookingId,
        })
      );
    }

    await Promise.all(cleanupOps);
    return { bookingId: parsed.data.bookingId, status: "cancelled" };
  }
);

async function transitionAssignedBarberStatus(
  bookingId: string,
  barberUid: string,
  targetStatus: "barber_en_route" | "arrived" | "in_service",
  notificationTitle: string,
  notificationBody: string,
  auditAction: string
): Promise<{ bookingId: string; status: BookingStatus }> {
  const bookingRef = db.collection("bookings").doc(bookingId);
  let customerId = "";

  await db.runTransaction(async (tx) => {
    const barberRef = db.collection("barbers").doc(barberUid);
    const [snap, barberSnap] = await Promise.all([
      tx.get(bookingRef),
      targetStatus === "barber_en_route" ? tx.get(barberRef) : Promise.resolve(null),
    ]);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Reserva no encontrada.");
    }
    const booking = snap.data()!;
    if (booking.barberId !== barberUid) {
      throw new HttpsError("permission-denied", "No eres el barbero asignado.");
    }
    const currentStatus = booking.status as BookingStatus;
    if (!canTransitionBookingStatus(currentStatus, targetStatus)) {
      throw new HttpsError(
        "failed-precondition",
        `Transición inválida de ${currentStatus} a ${targetStatus}.`
      );
    }

    if (targetStatus === "barber_en_route" && barberSnap?.exists) {
      const currentActiveId = barberSnap.data()?.activeBookingId as string | undefined;
      if (currentActiveId && currentActiveId !== bookingId) {
        throw new HttpsError(
          "failed-precondition",
          "Ya tienes otra reserva activa en curso."
        );
      }
    }

    customerId = String(booking.customerId);
    const history: StatusHistoryEntry[] = Array.isArray(booking.statusHistory)
      ? [...booking.statusHistory]
      : [];
    history.push({
      status: targetStatus,
      changedBy: barberUid,
      actorRole: "BARBER",
      timestampIso: new Date().toISOString(),
    });

    tx.update(bookingRef, {
      status: targetStatus,
      statusHistory: history.slice(-30),
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (targetStatus === "barber_en_route") {
      tx.update(barberRef, {
        activeBookingId: bookingId,
        available: false,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
  });

  await Promise.all([
    rtdb.ref(`activeBookingAccess/${bookingId}`).update({
      status: targetStatus,
      updatedAt: Date.now(),
    }),
    sendUserNotification({
      userId: customerId,
      title: notificationTitle,
      body: notificationBody,
      type: "BOOKING_STATUS",
      bookingId,
    }),
    writeAuditLog({
      actorId: barberUid,
      actorRole: "BARBER",
      action: auditAction,
      resourceType: "booking",
      resourceId: bookingId,
    }),
  ]);

  return { bookingId, status: targetStatus };
}

export const markBarberEnRoute = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["BARBER"]);
    const parsed = bookingIdSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }
    return transitionAssignedBarberStatus(
      parsed.data.bookingId,
      actor.uid,
      "barber_en_route",
      "Barbero en camino",
      "Tu barbero ha iniciado el desplazamiento hacia tu ubicación.",
      "BOOKING_BARBER_EN_ROUTE"
    );
  }
);

export const markBarberArrived = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["BARBER"]);
    const parsed = bookingIdSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }
    return transitionAssignedBarberStatus(
      parsed.data.bookingId,
      actor.uid,
      "arrived",
      "Tu barbero ha llegado",
      "El profesional se encuentra en el punto de encuentro.",
      "BOOKING_BARBER_ARRIVED"
    );
  }
);

export const startService = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["BARBER"]);
    const parsed = bookingIdSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }
    return transitionAssignedBarberStatus(
      parsed.data.bookingId,
      actor.uid,
      "in_service",
      "Servicio iniciado",
      "Tu sesión de barbería ha comenzado.",
      "BOOKING_SERVICE_STARTED"
    );
  }
);

export const completeBooking = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["BARBER", "ADMIN"]);
    const parsed = completeBookingSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const bookingRef = db.collection("bookings").doc(parsed.data.bookingId);
    let customerId = "";
    let assignedBarberId = "";

    await db.runTransaction(async (tx) => {
      const snap = await tx.get(bookingRef);
      if (!snap.exists) {
        throw new HttpsError("not-found", "Reserva no encontrada.");
      }
      const booking = snap.data()!;
      if (actor.role !== "ADMIN" && booking.barberId !== actor.uid) {
        throw new HttpsError("permission-denied", "No eres el barbero asignado.");
      }
      const currentStatus = booking.status as BookingStatus;
      if (!canTransitionBookingStatus(currentStatus, "completed")) {
        throw new HttpsError(
          "failed-precondition",
          `Solo se puede completar una reserva en estado in_service (actual: ${currentStatus}).`
        );
      }

      customerId = String(booking.customerId);
      assignedBarberId = String(booking.barberId);
      const barberRef = db.collection("barbers").doc(assignedBarberId);
      const barberSnap = await tx.get(barberRef);

      // For CASH bookings, require barber confirmation of cash collection
      let nextPaymentStatus = booking.paymentStatus as string;
      if (booking.paymentMethod === "CASH") {
        if (parsed.data.cashCollected !== true) {
          throw new HttpsError(
            "failed-precondition",
            "Debes confirmar el cobro en efectivo (cashCollected: true) para cerrar el servicio."
          );
        }
        nextPaymentStatus = "PAID";
        const cashPaymentRef = db.collection("payments").doc(`cash_${bookingRef.id}`);
        tx.set(
          cashPaymentRef,
          {
            bookingId: bookingRef.id,
            customerId,
            barberId: assignedBarberId,
            method: "CASH",
            status: "CASH_CONFIRMED",
            amountCents: Number(booking.totalCents),
            commissionCents: Number(booking.commissionCents),
            barberNetCents: Number(booking.totalCents) - Number(booking.commissionCents),
            currency: "EUR",
            cashConfirmedBy: actor.uid,
            cashConfirmedAt: FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }

      const history: StatusHistoryEntry[] = Array.isArray(booking.statusHistory)
        ? [...booking.statusHistory]
        : [];
      history.push({
        status: "completed",
        changedBy: actor.uid,
        actorRole: actor.role,
        note:
          booking.paymentMethod === "CASH"
            ? "Servicio completado y cobro en efectivo confirmado"
            : "Servicio completado",
        timestampIso: new Date().toISOString(),
      });

      tx.update(bookingRef, {
        status: "completed" as BookingStatus,
        paymentStatus: nextPaymentStatus,
        statusHistory: history.slice(-30),
        updatedAt: FieldValue.serverTimestamp(),
      });

      if (barberSnap.exists && barberSnap.data()?.activeBookingId === bookingRef.id) {
        tx.update(barberRef, {
          activeBookingId: null,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    });

    // GDPR data minimization: delete temporary live location & revoke RTDB access immediately
    await Promise.all([
      rtdb.ref(`activeBookingAccess/${parsed.data.bookingId}`).remove(),
      rtdb.ref(`customerLocations/${parsed.data.bookingId}`).remove(),
      sendUserNotification({
        userId: customerId,
        title: "Servicio completado",
        body: "¡Gracias por confiar en Mauri Barber! Ya puedes valorar a tu barbero.",
        type: "BOOKING_STATUS",
        bookingId: parsed.data.bookingId,
      }),
      writeAuditLog({
        actorId: actor.uid,
        actorRole: actor.role,
        action: "BOOKING_COMPLETED",
        resourceType: "booking",
        resourceId: parsed.data.bookingId,
      }),
    ]);

    return { bookingId: parsed.data.bookingId, status: "completed" };
  }
);

/**
 * Shared helper invoked both by the `expireBookingOffer` callable and the 1-minute scheduler.
 */
export async function processExpiredOfferForBooking(
  bookingId: string,
  actorId: string,
  actorRole: "CUSTOMER" | "BARBER" | "ADMIN" | "SYSTEM"
): Promise<{ expired: boolean; nextStatus: BookingStatus }> {
  const bookingRef = db.collection("bookings").doc(bookingId);
  let transitionedToSearching = false;
  let currentStatus: BookingStatus = "expired";

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(bookingRef);
    if (!snap.exists) return;
    const booking = snap.data()!;
    currentStatus = booking.status as BookingStatus;

    if (currentStatus !== "offered") return;
    const expiresAt = booking.offerExpiresAt as Timestamp | null;
    if (expiresAt && expiresAt.toMillis() > Date.now()) return;

    const timedOutBarberId = booking.currentOfferBarberId as string | null;
    const history: StatusHistoryEntry[] = Array.isArray(booking.statusHistory)
      ? [...booking.statusHistory]
      : [];
    history.push({
      status: "searching",
      changedBy: actorId,
      actorRole,
      note: `Oferta expirada sin respuesta del barbero ${timedOutBarberId ?? "desconocido"}`,
      timestampIso: new Date().toISOString(),
    });

    const updateData: Record<string, unknown> = {
      status: "searching" as BookingStatus,
      currentOfferBarberId: null,
      offerExpiresAt: null,
      statusHistory: history.slice(-30),
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (timedOutBarberId) {
      updateData.rejectedBarberIds = FieldValue.arrayUnion(timedOutBarberId);
    }

    tx.update(bookingRef, updateData);
    transitionedToSearching = true;
    currentStatus = "searching";
  });

  if (!transitionedToSearching) {
    return { expired: false, nextStatus: currentStatus };
  }

  await writeAuditLog({
    actorId,
    actorRole,
    action: "BOOKING_OFFER_EXPIRED",
    resourceType: "booking",
    resourceId: bookingId,
  });

  const dispatchResult = await dispatchBookingToNextCandidate(bookingId, actorId, actorRole);
  return { expired: true, nextStatus: dispatchResult.status };
}

export const expireBookingOffer = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [GOOGLE_ROUTES_API_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request);
    const parsed = bookingIdSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const snap = await db.collection("bookings").doc(parsed.data.bookingId).get();
    if (!snap.exists) {
      throw new HttpsError("not-found", "Reserva no encontrada.");
    }
    const booking = snap.data()!;
    const allowed =
      actor.role === "ADMIN" ||
      booking.customerId === actor.uid ||
      booking.currentOfferBarberId === actor.uid;
    if (!allowed) {
      throw new HttpsError("permission-denied", "No autorizado para expirar esta oferta.");
    }

    return processExpiredOfferForBooking(parsed.data.bookingId, actor.uid, actor.role);
  }
);
