"use strict";
Object.defineProperty(exports, "__esModule", { value: true });
exports.BOOKING_TRANSITIONS = exports.SCHEDULE_BLOCKING_STATUSES = exports.ACTIVE_ADDRESS_REVEAL_STATUSES = exports.TERMINAL_BOOKING_STATUSES = void 0;
exports.canTransitionBookingStatus = canTransitionBookingStatus;
exports.isTerminalBookingStatus = isTerminalBookingStatus;
exports.isValidE164Phone = isValidE164Phone;
exports.isValidSpanishPhone = isValidSpanishPhone;
exports.isValidSpanishPostalCode = isValidSpanishPostalCode;
exports.isWithinSpainBounds = isWithinSpainBounds;
exports.roundApproximateCoords = roundApproximateCoords;
exports.computeHaversineKm = computeHaversineKm;
exports.calculateBookingPricing = calculateBookingPricing;
exports.hasScheduleConflict = hasScheduleConflict;
exports.canRevealCustomerAddress = canRevealCustomerAddress;
exports.isImmediateExecutionWindow = isImmediateExecutionWindow;
exports.filterAndRankBarbers = filterAndRankBarbers;
exports.TERMINAL_BOOKING_STATUSES = new Set([
    "completed",
    "cancelled",
    "expired",
]);
exports.ACTIVE_ADDRESS_REVEAL_STATUSES = new Set([
    "accepted",
    "barber_en_route",
    "arrived",
    "in_service",
]);
exports.SCHEDULE_BLOCKING_STATUSES = new Set([
    "accepted",
    "barber_en_route",
    "arrived",
    "in_service",
]);
exports.BOOKING_TRANSITIONS = {
    requested: ["searching", "cancelled", "expired"],
    searching: ["offered", "cancelled", "expired"],
    offered: ["accepted", "searching", "cancelled", "expired"],
    accepted: ["barber_en_route", "arrived", "cancelled"],
    barber_en_route: ["arrived", "cancelled"],
    arrived: ["in_service", "cancelled"],
    in_service: ["completed", "cancelled"],
    completed: [],
    cancelled: [],
    expired: [],
};
function canTransitionBookingStatus(from, to) {
    return exports.BOOKING_TRANSITIONS[from].includes(to);
}
function isTerminalBookingStatus(status) {
    return exports.TERMINAL_BOOKING_STATUSES.has(status);
}
function isValidE164Phone(phone) {
    return /^\+[1-9][0-9]{6,14}$/.test(phone);
}
function isValidSpanishPhone(phone) {
    return /^\+34[6789][0-9]{8}$/.test(phone);
}
function isValidSpanishPostalCode(postalCode) {
    return /^[0-5][0-9]{4}$/.test(postalCode);
}
function isWithinSpainBounds(lat, lng) {
    // Covers mainland Spain, Balearic Islands, Canary Islands, Ceuta, and Melilla
    return lat >= 27.0 && lat <= 44.5 && lng >= -19.0 && lng <= 5.0;
}
/**
 * Rounds coordinates to ~550m precision so barbers evaluating an offer
 * only see the general neighborhood, never the exact street address.
 */
function roundApproximateCoords(lat, lng) {
    const step = 0.005;
    return {
        approximateLat: Math.round(lat / step) * step,
        approximateLng: Math.round(lng / step) * step,
    };
}
function computeHaversineKm(lat1, lng1, lat2, lng2) {
    const toRad = (deg) => (deg * Math.PI) / 180;
    const R = 6371;
    const dLat = toRad(lat2 - lat1);
    const dLng = toRad(lng2 - lng1);
    const a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
        Math.cos(toRad(lat1)) *
            Math.cos(toRad(lat2)) *
            Math.sin(dLng / 2) *
            Math.sin(dLng / 2);
    const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return Number((R * c).toFixed(3));
}
function calculateBookingPricing(subtotalCents, serviceMode, settings) {
    if (!Number.isInteger(subtotalCents) || subtotalCents <= 0) {
        throw new Error("subtotalCents must be a positive integer");
    }
    const homeFeeCents = serviceMode === "HOME" ? settings.homeServiceFeeCents : 0;
    const totalCents = subtotalCents + homeFeeCents;
    const commissionCents = Math.round((totalCents * settings.platformCommissionBps) / 10000);
    const barberNetCents = totalCents - commissionCents;
    return {
        subtotalCents,
        homeFeeCents,
        commissionCents,
        totalCents,
        barberNetCents,
        currency: "EUR",
    };
}
/**
 * Checks whether a requested appointment overlaps with any active/accepted booking
 * including a 15-minute turnaround/travel buffer.
 */
function hasScheduleConflict(requestedStartMs, requestedDurationMinutes, existingBookings, bufferMinutes = 15) {
    const bufferMs = bufferMinutes * 60 * 1000;
    const reqStart = requestedStartMs - bufferMs;
    const reqEnd = requestedStartMs + requestedDurationMinutes * 60 * 1000 + bufferMs;
    for (const booking of existingBookings) {
        if (!exports.SCHEDULE_BLOCKING_STATUSES.has(booking.status)) {
            continue;
        }
        const existingStart = booking.scheduledAtMs;
        const existingEnd = booking.scheduledAtMs + booking.estimatedDurationMinutes * 60 * 1000;
        if (reqStart < existingEnd && existingStart < reqEnd) {
            return true;
        }
    }
    return false;
}
/**
 * Enforces GDPR data minimization: exact customer address is only revealed
 * to the customer, an admin, or the assigned barber while the booking is active.
 */
function canRevealCustomerAddress(booking, requesterUid, isAdmin) {
    if (isAdmin)
        return true;
    if (booking.customerId === requesterUid)
        return true;
    if (booking.barberId === requesterUid &&
        exports.ACTIVE_ADDRESS_REVEAL_STATUSES.has(booking.status)) {
        return true;
    }
    return false;
}
function isImmediateExecutionWindow(scheduledAtMs, nowMs, windowMs = 90 * 60 * 1000) {
    return scheduledAtMs - nowMs <= windowMs;
}
/**
 * Filters barber candidates by approval, online/available freshness, service
 * coverage, mode compatibility, radius, exclusions, and schedule conflicts.
 */
function filterAndRankBarbers(candidates, query, nowMs, staleMaxAgeSeconds) {
    const excluded = new Set(query.excludedBarberIds ?? []);
    const maxAgeMs = staleMaxAgeSeconds * 1000;
    const results = [];
    for (const { location, existingBookings } of candidates) {
        if (excluded.has(location.barberId))
            continue;
        if (location.approvalStatus !== "APPROVED")
            continue;
        if (!location.online || !location.available)
            continue;
        if (nowMs - location.updatedAt > maxAgeMs)
            continue;
        if (location.activeBookingId &&
            isImmediateExecutionWindow(query.scheduledAtMs, nowMs)) {
            continue;
        }
        // Mode compatibility
        if (!location.serviceModes.includes(query.serviceMode))
            continue;
        if (query.serviceMode === "SHOP" && query.shopId && location.shopId !== query.shopId) {
            continue;
        }
        // All requested services must be supported by the barber
        const barberServiceSet = new Set(location.serviceIds);
        const supportsAllServices = query.serviceIds.every((id) => barberServiceSet.has(id));
        if (!supportsAllServices)
            continue;
        // Distance within barber's max travel radius
        const distanceKm = computeHaversineKm(query.lat, query.lng, location.lat, location.lng);
        if (distanceKm > location.maxRadiusKm)
            continue;
        // Schedule compatibility
        if (hasScheduleConflict(query.scheduledAtMs, query.estimatedDurationMinutes, existingBookings)) {
            continue;
        }
        // Conservative urban fallback ETA (28 km/h avg + 3 min prep)
        const etaMinutes = Math.max(3, Math.ceil((distanceKm / 28) * 60) + 3);
        results.push({
            barberId: location.barberId,
            distanceKm,
            etaMinutes,
            distanceSource: "geodesic_fallback",
            ratingAvg: location.ratingAvg ?? 0,
            maxRadiusKm: location.maxRadiusKm,
            lat: location.lat,
            lng: location.lng,
        });
    }
    // Sort primarily by ETA/distance, tie-break by higher rating
    results.sort((a, b) => {
        if (a.etaMinutes !== b.etaMinutes)
            return a.etaMinutes - b.etaMinutes;
        if (a.distanceKm !== b.distanceKm)
            return a.distanceKm - b.distanceKm;
        return b.ratingAvg - a.ratingAvg;
    });
    const limit = query.maxResults ?? 10;
    return results.slice(0, limit);
}
//# sourceMappingURL=domainLogic.js.map