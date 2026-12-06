"use strict";
var __importDefault = (this && this.__importDefault) || function (mod) {
    return (mod && mod.__esModule) ? mod : { "default": mod };
};
Object.defineProperty(exports, "__esModule", { value: true });
const strict_1 = __importDefault(require("node:assert/strict"));
const node_test_1 = require("node:test");
const domain_1 = require("../src/types/domain");
const domainLogic_1 = require("../src/utils/domainLogic");
(0, node_test_1.describe)("Mauri Barber — Booking State Machine", () => {
    (0, node_test_1.it)("allows valid sequential transitions across the full lifecycle", () => {
        const happyPath = [
            "requested",
            "searching",
            "offered",
            "accepted",
            "barber_en_route",
            "arrived",
            "in_service",
            "completed",
        ];
        for (let i = 0; i < happyPath.length - 1; i++) {
            strict_1.default.equal((0, domainLogic_1.canTransitionBookingStatus)(happyPath[i], happyPath[i + 1]), true, `Expected ${happyPath[i]} -> ${happyPath[i + 1]} to be allowed`);
        }
    });
    (0, node_test_1.it)("blocks state shortcuts and mutations from terminal states", () => {
        strict_1.default.equal((0, domainLogic_1.canTransitionBookingStatus)("requested", "completed"), false);
        strict_1.default.equal((0, domainLogic_1.canTransitionBookingStatus)("offered", "in_service"), false);
        strict_1.default.equal((0, domainLogic_1.canTransitionBookingStatus)("completed", "cancelled"), false);
        strict_1.default.equal((0, domainLogic_1.canTransitionBookingStatus)("cancelled", "accepted"), false);
        strict_1.default.equal((0, domainLogic_1.canTransitionBookingStatus)("expired", "offered"), false);
        strict_1.default.equal((0, domainLogic_1.isTerminalBookingStatus)("completed"), true);
        strict_1.default.equal((0, domainLogic_1.isTerminalBookingStatus)("cancelled"), true);
        strict_1.default.equal((0, domainLogic_1.isTerminalBookingStatus)("expired"), true);
        strict_1.default.equal((0, domainLogic_1.isTerminalBookingStatus)("in_service"), false);
    });
});
(0, node_test_1.describe)("Mauri Barber — Pricing & Stripe Connect Commission Math", () => {
    (0, node_test_1.it)("applies home service fee and configurable commission BPS for HOME bookings", () => {
        const pricing = (0, domainLogic_1.calculateBookingPricing)(2000, "HOME", domain_1.DEFAULT_PLATFORM_SETTINGS);
        strict_1.default.equal(pricing.subtotalCents, 2000);
        strict_1.default.equal(pricing.homeFeeCents, 500);
        strict_1.default.equal(pricing.totalCents, 2500);
        strict_1.default.equal(pricing.commissionCents, 375); // 15% of 2500
        strict_1.default.equal(pricing.barberNetCents, 2125);
        strict_1.default.equal(pricing.currency, "EUR");
    });
    (0, node_test_1.it)("omits home service fee for SHOP bookings", () => {
        const pricing = (0, domainLogic_1.calculateBookingPricing)(2000, "SHOP", domain_1.DEFAULT_PLATFORM_SETTINGS);
        strict_1.default.equal(pricing.homeFeeCents, 0);
        strict_1.default.equal(pricing.totalCents, 2000);
        strict_1.default.equal(pricing.commissionCents, 300);
        strict_1.default.equal(pricing.barberNetCents, 1700);
    });
});
(0, node_test_1.describe)("Mauri Barber — Spanish Validation & GDPR Privacy", () => {
    (0, node_test_1.it)("validates Spanish E.164 phones, postal codes, and Spain bounds", () => {
        strict_1.default.equal((0, domainLogic_1.isValidSpanishPhone)("+34612345678"), true);
        strict_1.default.equal((0, domainLogic_1.isValidSpanishPhone)("+34722112233"), true);
        strict_1.default.equal((0, domainLogic_1.isValidSpanishPhone)("+33612345678"), false);
        strict_1.default.equal((0, domainLogic_1.isValidE164Phone)("+34612345678"), true);
        strict_1.default.equal((0, domainLogic_1.isValidSpanishPostalCode)("28010"), true);
        strict_1.default.equal((0, domainLogic_1.isValidSpanishPostalCode)("99001"), false);
        strict_1.default.equal((0, domainLogic_1.isWithinSpainBounds)(40.4168, -3.7038), true); // Madrid
        strict_1.default.equal((0, domainLogic_1.isWithinSpainBounds)(28.1235, -15.4363), true); // Las Palmas
        strict_1.default.equal((0, domainLogic_1.isWithinSpainBounds)(48.8566, 2.3522), false); // Paris
    });
    (0, node_test_1.it)("rounds approximate coordinates so exact street position is masked before acceptance", () => {
        const { approximateLat, approximateLng } = (0, domainLogic_1.roundApproximateCoords)(40.4321, -3.7034);
        strict_1.default.notEqual(approximateLat, 40.4321);
        strict_1.default.ok((0, domainLogic_1.computeHaversineKm)(40.4321, -3.7034, approximateLat, approximateLng) < 0.6);
    });
    (0, node_test_1.it)("reveals customer address ONLY to assigned barber during active post-acceptance statuses", () => {
        const preAccept = { customerId: "cust_1", barberId: "barber_1", status: "offered" };
        const accepted = { customerId: "cust_1", barberId: "barber_1", status: "accepted" };
        const completed = { customerId: "cust_1", barberId: "barber_1", status: "completed" };
        strict_1.default.equal((0, domainLogic_1.canRevealCustomerAddress)(preAccept, "barber_1", false), false);
        strict_1.default.equal((0, domainLogic_1.canRevealCustomerAddress)(preAccept, "cust_1", false), true);
        strict_1.default.equal((0, domainLogic_1.canRevealCustomerAddress)(accepted, "barber_1", false), true);
        strict_1.default.equal((0, domainLogic_1.canRevealCustomerAddress)(accepted, "other_barber", false), false);
        strict_1.default.equal((0, domainLogic_1.canRevealCustomerAddress)(completed, "barber_1", false), false);
        strict_1.default.equal((0, domainLogic_1.canRevealCustomerAddress)(completed, "admin_1", true), true);
    });
});
(0, node_test_1.describe)("Mauri Barber — Nearby Barber Matching & Schedule Conflict Detection", () => {
    const nowMs = Date.UTC(2026, 11, 5, 12, 0, 0);
    const makeBarber = (overrides) => ({
        barberId: "b_default",
        lat: 40.42,
        lng: -3.70,
        geohash: "ezjm",
        online: true,
        available: true,
        approvalStatus: "APPROVED",
        maxRadiusKm: 10,
        serviceModes: ["HOME", "SHOP"],
        serviceIds: ["svc_fade", "svc_beard"],
        updatedAt: nowMs - 15_000,
        ratingAvg: 4.8,
        shopId: null,
        activeBookingId: null,
        ...overrides,
    });
    (0, node_test_1.it)("detects overlapping schedules including 15-minute turnaround buffer", () => {
        const existing = [
            {
                bookingId: "bk_active",
                status: "accepted",
                scheduledAtMs: nowMs + 30 * 60_000,
                estimatedDurationMinutes: 45,
            },
        ];
        // Overlaps turnaround buffer
        strict_1.default.equal((0, domainLogic_1.hasScheduleConflict)(nowMs, 20, existing), true);
        // Ends well before buffer (2 hours later)
        strict_1.default.equal((0, domainLogic_1.hasScheduleConflict)(nowMs + 120 * 60_000, 30, existing), false);
        // Cancelled booking does NOT block
        strict_1.default.equal((0, domainLogic_1.hasScheduleConflict)(nowMs + 30 * 60_000, 30, [
            { ...existing[0], status: "cancelled" },
        ]), false);
    });
    (0, node_test_1.it)("filters out unapproved, stale, out-of-radius, incompatible, and busy barbers and ranks by ETA", () => {
        const candidates = [
            // Closest eligible
            { location: makeBarber({ barberId: "b_near", lat: 40.418, lng: -3.703, ratingAvg: 4.7 }), existingBookings: [] },
            // Farther eligible
            { location: makeBarber({ barberId: "b_mid", lat: 40.450, lng: -3.690, ratingAvg: 5.0 }), existingBookings: [] },
            // Pending approval -> excluded
            { location: makeBarber({ barberId: "b_pending", approvalStatus: "PENDING" }), existingBookings: [] },
            // Stale GPS (5 min old > 120s) -> excluded
            { location: makeBarber({ barberId: "b_stale", updatedAt: nowMs - 300_000 }), existingBookings: [] },
            // Out of radius (maxRadiusKm 1 km, barber ~4 km away) -> excluded
            { location: makeBarber({ barberId: "b_far", lat: 40.455, lng: -3.690, maxRadiusKm: 1 }), existingBookings: [] },
            // Missing requested service -> excluded
            { location: makeBarber({ barberId: "b_nosvc", serviceIds: ["svc_fade"] }), existingBookings: [] },
            // Schedule conflict -> excluded
            {
                location: makeBarber({ barberId: "b_busy", lat: 40.417, lng: -3.704 }),
                existingBookings: [
                    {
                        bookingId: "bk_conflict",
                        status: "accepted",
                        scheduledAtMs: nowMs + 10 * 60_000,
                        estimatedDurationMinutes: 40,
                    },
                ],
            },
        ];
        const ranked = (0, domainLogic_1.filterAndRankBarbers)(candidates, {
            lat: 40.4168,
            lng: -3.7038,
            serviceIds: ["svc_fade", "svc_beard"],
            serviceMode: "HOME",
            scheduledAtMs: nowMs,
            estimatedDurationMinutes: 35,
        }, nowMs, 120);
        strict_1.default.deepEqual(ranked.map((r) => r.barberId), ["b_near", "b_mid"]);
    });
    (0, node_test_1.it)("prevents simultaneous acceptance by a second barber once booking transitions to accepted", () => {
        // Booking starts in offered; first barber transitions offered -> accepted
        strict_1.default.equal((0, domainLogic_1.canTransitionBookingStatus)("offered", "accepted"), true);
        // Once accepted by barber A, a competing transaction from barber B trying accepted -> accepted MUST fail
        strict_1.default.equal((0, domainLogic_1.canTransitionBookingStatus)("accepted", "accepted"), false);
    });
    (0, node_test_1.it)("excludes barbers whose blocked agenda slot overlaps the requested appointment", () => {
        const blockedSlot = {
            bookingId: "blocked_lunch",
            status: "accepted",
            scheduledAtMs: nowMs + 15 * 60_000,
            estimatedDurationMinutes: 60,
        };
        strict_1.default.equal((0, domainLogic_1.hasScheduleConflict)(nowMs, 30, [blockedSlot]), true);
        strict_1.default.equal((0, domainLogic_1.hasScheduleConflict)(nowMs + 120 * 60_000, 30, [blockedSlot]), false);
    });
    (0, node_test_1.it)("allows future scheduled bookings for an active barber when there is no schedule overlap", () => {
        const busyRightNow = makeBarber({
            barberId: "b_active_now",
            lat: 40.417,
            lng: -3.704,
            activeBookingId: "bk_current",
        });
        const currentSlot = {
            bookingId: "bk_current",
            status: "in_service",
            scheduledAtMs: nowMs - 10 * 60_000,
            estimatedDurationMinutes: 45,
        };
        // Immediate request: excluded due to activeBookingId
        const immediateRanked = (0, domainLogic_1.filterAndRankBarbers)([{ location: busyRightNow, existingBookings: [currentSlot] }], {
            lat: 40.4168,
            lng: -3.7038,
            serviceIds: ["svc_fade"],
            serviceMode: "HOME",
            scheduledAtMs: nowMs,
            estimatedDurationMinutes: 30,
        }, nowMs, 120);
        strict_1.default.equal(immediateRanked.length, 0);
        // Future scheduled request (+4 hours): eligible because it is outside the immediate window and has no overlap
        const futureRanked = (0, domainLogic_1.filterAndRankBarbers)([{ location: busyRightNow, existingBookings: [currentSlot] }], {
            lat: 40.4168,
            lng: -3.7038,
            serviceIds: ["svc_fade"],
            serviceMode: "HOME",
            scheduledAtMs: nowMs + 4 * 3600_000,
            estimatedDurationMinutes: 30,
        }, nowMs, 120);
        strict_1.default.deepEqual(futureRanked.map((r) => r.barberId), ["b_active_now"]);
    });
});
//# sourceMappingURL=domainLogic.test.js.map