import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { onValueWritten } from "firebase-functions/v2/database";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { geohashForLocation } from "geofire-common";
import { z } from "zod";
import {
  APP_CHECK_ENFORCED,
  db,
  GOOGLE_ROUTES_API_KEY,
  REGION,
  rtdb,
} from "../config/firebase";
import { isWithinSpainBounds } from "../utils/domainLogic";
import {
  assertNotRateLimited,
  loadPlatformSettings,
  requireAuth,
  writeAuditLog,
} from "../utils/security";
import { processExpiredOfferForBooking } from "./bookingFunctions";

const updateAvailabilitySchema = z.object({
  available: z.boolean(),
  online: z.boolean(),
  maxRadiusKm: z.number().min(1).max(50).optional(),
  lat: z.number().min(-90).max(90).optional(),
  lng: z.number().min(-180).max(180).optional(),
  accuracyMeters: z.number().min(0).max(5000).optional(),
});

export const updateBarberAvailability = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
  },
  async (request) => {
    const actor = await requireAuth(request, ["BARBER"]);
    await assertNotRateLimited(actor.uid, "updateBarberAvailability", 40, 60);

    const parsed = updateAvailabilitySchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }
    const input = parsed.data;

    const barberRef = db.collection("barbers").doc(actor.uid);
    const barberSnap = await barberRef.get();
    if (!barberSnap.exists) {
      throw new HttpsError("not-found", "Perfil de barbero no encontrado.");
    }
    const barber = barberSnap.data()!;

    // Strict approval enforcement: unapproved barbers can NEVER go available or publish GPS
    if ((input.available || input.online) && barber.approvalStatus !== "APPROVED") {
      throw new HttpsError(
        "permission-denied",
        "Tu cuenta de barbero está pendiente de aprobación administrativa y no puede publicar ubicación ni disponibilidad."
      );
    }

    const effectiveAvailable = input.online && input.available;
    const maxRadiusKm = input.maxRadiusKm ?? Number(barber.maxRadiusKm ?? 10);

    const firestoreUpdate: Record<string, unknown> = {
      online: input.online,
      available: effectiveAvailable,
      maxRadiusKm,
      updatedAt: FieldValue.serverTimestamp(),
    };

    if (effectiveAvailable) {
      if (typeof input.lat !== "number" || typeof input.lng !== "number") {
        throw new HttpsError(
          "invalid-argument",
          "Las coordenadas GPS son obligatorias al activar la disponibilidad."
        );
      }
      if (!isWithinSpainBounds(input.lat, input.lng)) {
        throw new HttpsError(
          "failed-precondition",
          "La ubicación debe encontrarse dentro de España."
        );
      }
      const geohash = geohashForLocation([input.lat, input.lng]);
      firestoreUpdate.baseLat = input.lat;
      firestoreUpdate.baseLng = input.lng;
      firestoreUpdate.geohash = geohash;

      await Promise.all([
        barberRef.update(firestoreUpdate),
        rtdb.ref(`barberLocations/${actor.uid}`).set({
          lat: input.lat,
          lng: input.lng,
          geohash,
          accuracyMeters: input.accuracyMeters ?? 25,
          online: true,
          available: true,
          approvalStatus: "APPROVED",
          maxRadiusKm,
          serviceModes: barber.serviceModes ?? ["HOME"],
          serviceIds: barber.serviceIds ?? [],
          updatedAt: Date.now(),
        }),
      ]);
    } else {
      // GDPR location minimization: immediately erase live location when offline/unavailable
      await Promise.all([
        barberRef.update(firestoreUpdate),
        rtdb.ref(`barberLocations/${actor.uid}`).remove(),
      ]);
    }

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "BARBER",
      action: effectiveAvailable ? "BARBER_AVAILABLE_ON" : "BARBER_AVAILABLE_OFF",
      resourceType: "barber",
      resourceId: actor.uid,
      metadata: { online: input.online, available: effectiveAvailable, maxRadiusKm },
    });

    return {
      barberId: actor.uid,
      online: input.online,
      available: effectiveAvailable,
      maxRadiusKm,
    };
  }
);

/**
 * RTDB Presence Disconnect Handler:
 * When a barber disconnects (network drop or app killed), RTDB `onDisconnect()` flips
 * `/presence/{userId}/state` to `offline`. This trigger immediately deletes temporary GPS
 * data from `/barberLocations/{userId}` and marks the barber offline in Firestore.
 */
export const onPresenceStatusChanged = onValueWritten(
  {
    ref: "/presence/{userId}",
    region: REGION,
  },
  async (event) => {
    const userId = event.params.userId;
    const afterVal = event.data.after.val() as { state?: string; role?: string } | null;

    if (!afterVal || afterVal.state === "offline") {
      await rtdb.ref(`barberLocations/${userId}`).remove();

      const barberRef = db.collection("barbers").doc(userId);
      const barberSnap = await barberRef.get();
      if (barberSnap.exists && (barberSnap.data()?.online === true || barberSnap.data()?.available === true)) {
        await barberRef.update({
          online: false,
          available: false,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    }
  }
);

/**
 * Runs every minute to:
 * 1. Automatically expire timed-out booking offers and re-dispatch to next candidate.
 * 2. Purge obsolete/stale temporary GPS positions from RTDB `/barberLocations` & `/customerLocations`.
 */
export const scheduledCleanupStaleData = onSchedule(
  {
    schedule: "every 1 minutes",
    region: REGION,
    secrets: [GOOGLE_ROUTES_API_KEY],
  },
  async () => {
    const settings = await loadPlatformSettings();
    const nowMs = Date.now();

    // 1. Expire timed-out booking offers
    const expiredOffersSnap = await db
      .collection("bookings")
      .where("status", "==", "offered")
      .where("offerExpiresAt", "<=", Timestamp.fromMillis(nowMs))
      .limit(50)
      .get();

    await Promise.all(
      expiredOffersSnap.docs.map((doc) =>
        processExpiredOfferForBooking(doc.id, "scheduler", "SYSTEM")
      )
    );

    // 2. Purge stale barber GPS positions in RTDB
    const staleCutoffMs = nowMs - settings.staleLocationMaxAgeSeconds * 1000;
    const staleBarbersSnap = await rtdb
      .ref("barberLocations")
      .orderByChild("updatedAt")
      .endAt(staleCutoffMs)
      .once("value");

    const removals: Promise<unknown>[] = [];
    staleBarbersSnap.forEach((child) => {
      const barberId = child.key;
      if (!barberId) return;
      removals.push(rtdb.ref(`barberLocations/${barberId}`).remove());
      removals.push(
        db
          .collection("barbers")
          .doc(barberId)
          .update({
            online: false,
            available: false,
            updatedAt: FieldValue.serverTimestamp(),
          })
          .catch(() => undefined)
      );
    });

    // 3. Purge orphaned customerLocations whose activeBookingAccess no longer exists
    const customerLocsSnap = await rtdb.ref("customerLocations").once("value");
    customerLocsSnap.forEach((child) => {
      const bookingId = child.key;
      const val = child.val() as { updatedAt?: number } | null;
      if (!bookingId) return;
      if (!val || typeof val.updatedAt !== "number" || val.updatedAt < nowMs - 15 * 60 * 1000) {
        removals.push(rtdb.ref(`customerLocations/${bookingId}`).remove());
      }
    });

    await Promise.all(removals);
  }
);
