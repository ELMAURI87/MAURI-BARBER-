import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { geohashQueryBounds } from "geofire-common";
import { db, rtdb } from "../config/firebase";
import {
  BarberLocationRecord,
  BookingStatus,
  ExistingBookingSlot,
  NearbyBarberQuery,
  PlatformSettings,
  RankedBarberCandidate,
  ServiceMode,
  StatusHistoryEntry,
} from "../types/domain";
import { filterAndRankBarbers } from "../utils/domainLogic";
import { loadPlatformSettings, sendUserNotification, writeAuditLog } from "../utils/security";
import { computeRealRouteMetrics } from "./routesService";

const MAX_SEARCH_RADIUS_METERS = 50_000;

/**
 * Uses geohash range queries against RTDB `/barberLocations` combined with
 * Firestore barber profiles & active bookings to find eligible nearby barbers,
 * then enriches top candidates with real Google Routes distance & ETA.
 */
export async function searchNearbyEligibleBarbers(
  query: NearbyBarberQuery,
  settingsOverride?: PlatformSettings
): Promise<RankedBarberCandidate[]> {
  const settings = settingsOverride ?? (await loadPlatformSettings());
  const bounds = geohashQueryBounds([query.lat, query.lng], MAX_SEARCH_RADIUS_METERS);

  const locationMap = new Map<string, BarberLocationRecord>();
  await Promise.all(
    bounds.map(async ([startHash, endHash]) => {
      const snap = await rtdb
        .ref("barberLocations")
        .orderByChild("geohash")
        .startAt(startHash)
        .endAt(endHash)
        .once("value");

      snap.forEach((child) => {
        const barberId = child.key;
        const val = child.val();
        if (!barberId || !val) return;
        locationMap.set(barberId, {
          barberId,
          lat: Number(val.lat),
          lng: Number(val.lng),
          geohash: String(val.geohash ?? ""),
          online: val.online === true,
          available: val.available === true,
          approvalStatus: val.approvalStatus,
          maxRadiusKm: Number(val.maxRadiusKm ?? 10),
          serviceModes: Array.isArray(val.serviceModes)
            ? (val.serviceModes as ServiceMode[])
            : [],
          serviceIds: Array.isArray(val.serviceIds)
            ? (val.serviceIds as string[])
            : [],
          updatedAt: Number(val.updatedAt ?? 0),
        });
      });
    })
  );

  if (locationMap.size === 0) {
    return [];
  }

  // Hydrate authoritative Firestore barber profiles & active bookings in parallel
  const candidateEntries = await Promise.all(
    Array.from(locationMap.values()).map(async (rtdbLoc) => {
      const [barberSnap, bookingsSnap, blockedSnap] = await Promise.all([
        db.collection("barbers").doc(rtdbLoc.barberId).get(),
        db
          .collection("bookings")
          .where("barberId", "==", rtdbLoc.barberId)
          .where("status", "in", ["accepted", "barber_en_route", "arrived", "in_service"])
          .get(),
        db
          .collection("barbers")
          .doc(rtdbLoc.barberId)
          .collection("blocked_slots")
          .get(),
      ]);

      if (!barberSnap.exists) return null;
      const bData = barberSnap.data() ?? {};

      // Authoritative Firestore status overrides RTDB copy; respect temporary availability pause
      const isPaused = bData.availabilityPaused === true;
      const mergedLocation: BarberLocationRecord = {
        ...rtdbLoc,
        approvalStatus: bData.approvalStatus ?? "PENDING",
        available: bData.available === true && !isPaused && rtdbLoc.available,
        online: bData.online === true && rtdbLoc.online,
        maxRadiusKm: Number(bData.maxRadiusKm ?? rtdbLoc.maxRadiusKm),
        serviceModes: Array.isArray(bData.serviceModes) ? bData.serviceModes : [],
        serviceIds: Array.isArray(bData.serviceIds) ? bData.serviceIds : [],
        ratingAvg: Number(bData.ratingAvg ?? 0),
        shopId: (bData.shopId as string | null | undefined) ?? null,
        activeBookingId: (bData.activeBookingId as string | null | undefined) ?? null,
      };

      const existingBookings: ExistingBookingSlot[] = bookingsSnap.docs.map((doc) => {
        const d = doc.data();
        const scheduledTs = d.scheduledAt as Timestamp | undefined;
        return {
          bookingId: doc.id,
          status: d.status as BookingStatus,
          scheduledAtMs: scheduledTs ? scheduledTs.toMillis() : 0,
          estimatedDurationMinutes: Number(d.estimatedDurationMinutes ?? 30),
        };
      });

      blockedSnap.docs.forEach((doc) => {
        const d = doc.data();
        const startTs = d.startAt as Timestamp | undefined;
        const endTs = d.endAt as Timestamp | undefined;
        if (startTs && endTs && endTs.toMillis() > startTs.toMillis()) {
          const durationMinutes = Math.max(
            5,
            Math.ceil((endTs.toMillis() - startTs.toMillis()) / 60_000)
          );
          existingBookings.push({
            bookingId: `blocked_${doc.id}`,
            status: "accepted",
            scheduledAtMs: startTs.toMillis(),
            estimatedDurationMinutes: durationMinutes,
          });
        }
      });

      return { location: mergedLocation, existingBookings };
    })
  );

  const validCandidates = candidateEntries.filter(
    (entry): entry is NonNullable<typeof entry> => entry !== null
  );

  const eligibleCandidates = query.preferredBarberId
    ? validCandidates.filter(({ location }) => location.barberId === query.preferredBarberId)
    : validCandidates;

  const preRanked = filterAndRankBarbers(
    eligibleCandidates,
    query,
    Date.now(),
    settings.staleLocationMaxAgeSeconds
  );

  // Enrich top 5 candidates using Google Routes API for real road distance & ETA
  const topToEnrich = preRanked.slice(0, 5);
  const enriched = await Promise.all(
    topToEnrich.map(async (candidate) => {
      const route = await computeRealRouteMetrics(
        { lat: candidate.lat, lng: candidate.lng },
        { lat: query.lat, lng: query.lng },
        { distanceKm: candidate.distanceKm, etaMinutes: candidate.etaMinutes }
      );
      return {
        ...candidate,
        distanceKm: route.distanceKm,
        etaMinutes: route.etaMinutes,
        distanceSource: route.source,
      };
    })
  );

  // Re-filter against maxRadiusKm using real driving distance and re-sort by ETA
  const finalCandidates = enriched
    .filter((c) => c.distanceKm <= c.maxRadiusKm)
    .sort((a, b) => {
      if (a.etaMinutes !== b.etaMinutes) return a.etaMinutes - b.etaMinutes;
      if (a.distanceKm !== b.distanceKm) return a.distanceKm - b.distanceKm;
      return b.ratingAvg - a.ratingAvg;
    });

  return finalCandidates;
}

/**
 * Atomically offers a booking to the next eligible barber or transitions it to `expired`
 * when no candidates remain or maxDispatchAttempts is reached.
 */
export async function dispatchBookingToNextCandidate(
  bookingId: string,
  actorId: string,
  actorRole: "CUSTOMER" | "BARBER" | "ADMIN" | "SYSTEM"
): Promise<{
  status: BookingStatus;
  offeredBarberId: string | null;
  offerExpiresAtIso: string | null;
}> {
  const settings = await loadPlatformSettings();
  const bookingRef = db.collection("bookings").doc(bookingId);
  const bookingSnap = await bookingRef.get();

  if (!bookingSnap.exists) {
    throw new Error(`Booking ${bookingId} not found`);
  }

  const booking = bookingSnap.data()!;
  const offeredBarberIds: string[] = Array.isArray(booking.offeredBarberIds)
    ? booking.offeredBarberIds
    : [];
  const rejectedBarberIds: string[] = Array.isArray(booking.rejectedBarberIds)
    ? booking.rejectedBarberIds
    : [];

  const excludedBarberIds = Array.from(new Set([...offeredBarberIds, ...rejectedBarberIds]));

  let selectedCandidate: RankedBarberCandidate | null = null;
  if (offeredBarberIds.length < settings.maxDispatchAttempts) {
    const scheduledTs = booking.scheduledAt as Timestamp;
    const candidates = await searchNearbyEligibleBarbers(
      {
        lat: Number(booking.approximateLat),
        lng: Number(booking.approximateLng),
        serviceIds: booking.serviceIds as string[],
        serviceMode: booking.serviceMode as ServiceMode,
        scheduledAtMs: scheduledTs.toMillis(),
        estimatedDurationMinutes: Number(booking.estimatedDurationMinutes ?? 30),
        shopId: booking.shopId ?? null,
        excludedBarberIds,
        maxResults: 5,
      },
      settings
    );
    selectedCandidate = candidates[0] ?? null;
  }

  const nowMs = Date.now();
  const offerExpiresMs = nowMs + settings.offerTimeoutSeconds * 1000;
  const offerExpiresTs = Timestamp.fromMillis(offerExpiresMs);

  const txResult = await db.runTransaction<{
    finalStatus: BookingStatus;
    offeredBarberId: string | null;
  }>(async (tx) => {
    const freshSnap = await tx.get(bookingRef);
    if (!freshSnap.exists) {
      return { finalStatus: "expired", offeredBarberId: null };
    }
    const fresh = freshSnap.data()!;
    const currentStatus = fresh.status as BookingStatus;

    if (!["requested", "searching"].includes(currentStatus)) {
      return {
        finalStatus: currentStatus,
        offeredBarberId: (fresh.currentOfferBarberId as string | null) ?? null,
      };
    }

    const history: StatusHistoryEntry[] = Array.isArray(fresh.statusHistory)
      ? [...fresh.statusHistory]
      : [];

    if (selectedCandidate) {
      history.push({
        status: "offered",
        changedBy: actorId,
        actorRole,
        note: `Offered to barber ${selectedCandidate.barberId} (ETA ${selectedCandidate.etaMinutes} min, ${selectedCandidate.distanceKm} km)`,
        timestampIso: new Date(nowMs).toISOString(),
      });

      tx.update(bookingRef, {
        status: "offered",
        currentOfferBarberId: selectedCandidate.barberId,
        offerExpiresAt: offerExpiresTs,
        offeredBarberIds: FieldValue.arrayUnion(selectedCandidate.barberId),
        statusHistory: history.slice(-30),
        updatedAt: FieldValue.serverTimestamp(),
      });
      return {
        finalStatus: "offered",
        offeredBarberId: selectedCandidate.barberId,
      };
    }

    history.push({
      status: "expired",
      changedBy: actorId,
      actorRole,
      note: "No eligible nearby barbers available",
      timestampIso: new Date(nowMs).toISOString(),
    });

    tx.update(bookingRef, {
      status: "expired",
      currentOfferBarberId: null,
      offerExpiresAt: null,
      statusHistory: history.slice(-30),
      updatedAt: FieldValue.serverTimestamp(),
    });
    return { finalStatus: "expired", offeredBarberId: null };
  });

  const { finalStatus, offeredBarberId } = txResult;

  if (finalStatus === "offered" && offeredBarberId) {
    await Promise.all([
      sendUserNotification({
        userId: offeredBarberId,
        title: "Nueva solicitud de servicio",
        body: `Tienes una oferta en ${booking.publicAreaLabel}. Responde antes de ${settings.offerTimeoutSeconds}s.`,
        type: "BOOKING_OFFER",
        bookingId,
      }),
      writeAuditLog({
        actorId,
        actorRole,
        action: "BOOKING_OFFERED",
        resourceType: "booking",
        resourceId: bookingId,
        metadata: {
          offeredBarberId,
          offerExpiresAt: new Date(offerExpiresMs).toISOString(),
        },
      }),
    ]);
    return {
      status: "offered",
      offeredBarberId,
      offerExpiresAtIso: new Date(offerExpiresMs).toISOString(),
    };
  }

  if (finalStatus === "expired") {
    await Promise.all([
      rtdb.ref(`activeBookingAccess/${bookingId}`).remove(),
      rtdb.ref(`customerLocations/${bookingId}`).remove(),
      sendUserNotification({
        userId: booking.customerId as string,
        title: "No hay barberos disponibles ahora",
        body: "Tu solicitud ha expirado sin confirmación. Puedes intentarlo de nuevo en unos minutos.",
        type: "BOOKING_STATUS",
        bookingId,
      }),
      writeAuditLog({
        actorId,
        actorRole,
        action: "BOOKING_EXPIRED",
        resourceType: "booking",
        resourceId: bookingId,
      }),
    ]);
  }

  return {
    status: finalStatus,
    offeredBarberId,
    offerExpiresAtIso: null,
  };
}
