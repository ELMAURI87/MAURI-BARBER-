import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  BarberLocationRecord,
  BookingStatus,
  DEFAULT_PLATFORM_SETTINGS,
  ExistingBookingSlot,
} from "../src/types/domain";
import {
  calculateBookingPricing,
  canRevealCustomerAddress,
  canTransitionBookingStatus,
  computeHaversineKm,
  filterAndRankBarbers,
  hasScheduleConflict,
  isTerminalBookingStatus,
  isValidE164Phone,
  isValidSpanishPhone,
  isValidSpanishPostalCode,
  isWithinSpainBounds,
  roundApproximateCoords,
} from "../src/utils/domainLogic";

describe("Mauri Barber — Booking State Machine", () => {
  it("allows valid sequential transitions across the full lifecycle", () => {
    const happyPath: BookingStatus[] = [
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
      assert.equal(
        canTransitionBookingStatus(happyPath[i], happyPath[i + 1]),
        true,
        `Expected ${happyPath[i]} -> ${happyPath[i + 1]} to be allowed`
      );
    }
  });

  it("blocks state shortcuts and mutations from terminal states", () => {
    assert.equal(canTransitionBookingStatus("requested", "completed"), false);
    assert.equal(canTransitionBookingStatus("offered", "in_service"), false);
    assert.equal(canTransitionBookingStatus("completed", "cancelled"), false);
    assert.equal(canTransitionBookingStatus("cancelled", "accepted"), false);
    assert.equal(canTransitionBookingStatus("expired", "offered"), false);
    assert.equal(isTerminalBookingStatus("completed"), true);
    assert.equal(isTerminalBookingStatus("cancelled"), true);
    assert.equal(isTerminalBookingStatus("expired"), true);
    assert.equal(isTerminalBookingStatus("in_service"), false);
  });
});

describe("Mauri Barber — Pricing & Stripe Connect Commission Math", () => {
  it("applies home service fee and configurable commission BPS for HOME bookings", () => {
    const pricing = calculateBookingPricing(2000, "HOME", DEFAULT_PLATFORM_SETTINGS);
    assert.equal(pricing.subtotalCents, 2000);
    assert.equal(pricing.homeFeeCents, 500);
    assert.equal(pricing.totalCents, 2500);
    assert.equal(pricing.commissionCents, 375); // 15% of 2500
    assert.equal(pricing.barberNetCents, 2125);
    assert.equal(pricing.currency, "EUR");
  });

  it("omits home service fee for SHOP bookings", () => {
    const pricing = calculateBookingPricing(2000, "SHOP", DEFAULT_PLATFORM_SETTINGS);
    assert.equal(pricing.homeFeeCents, 0);
    assert.equal(pricing.totalCents, 2000);
    assert.equal(pricing.commissionCents, 300);
    assert.equal(pricing.barberNetCents, 1700);
  });
});

describe("Mauri Barber — Spanish Validation & GDPR Privacy", () => {
  it("validates Spanish E.164 phones, postal codes, and Spain bounds", () => {
    assert.equal(isValidSpanishPhone("+34612345678"), true);
    assert.equal(isValidSpanishPhone("+34722112233"), true);
    assert.equal(isValidSpanishPhone("+33612345678"), false);
    assert.equal(isValidE164Phone("+34612345678"), true);
    assert.equal(isValidSpanishPostalCode("28010"), true);
    assert.equal(isValidSpanishPostalCode("99001"), false);
    assert.equal(isWithinSpainBounds(40.4168, -3.7038), true); // Madrid
    assert.equal(isWithinSpainBounds(28.1235, -15.4363), true); // Las Palmas
    assert.equal(isWithinSpainBounds(48.8566, 2.3522), false); // Paris
  });

  it("rounds approximate coordinates so exact street position is masked before acceptance", () => {
    const { approximateLat, approximateLng } = roundApproximateCoords(40.4321, -3.7034);
    assert.notEqual(approximateLat, 40.4321);
    assert.ok(computeHaversineKm(40.4321, -3.7034, approximateLat, approximateLng) < 0.6);
  });

  it("reveals customer address ONLY to assigned barber during active post-acceptance statuses", () => {
    const preAccept = { customerId: "cust_1", barberId: "barber_1", status: "offered" as BookingStatus };
    const accepted = { customerId: "cust_1", barberId: "barber_1", status: "accepted" as BookingStatus };
    const completed = { customerId: "cust_1", barberId: "barber_1", status: "completed" as BookingStatus };

    assert.equal(canRevealCustomerAddress(preAccept, "barber_1", false), false);
    assert.equal(canRevealCustomerAddress(preAccept, "cust_1", false), true);
    assert.equal(canRevealCustomerAddress(accepted, "barber_1", false), true);
    assert.equal(canRevealCustomerAddress(accepted, "other_barber", false), false);
    assert.equal(canRevealCustomerAddress(completed, "barber_1", false), false);
    assert.equal(canRevealCustomerAddress(completed, "admin_1", true), true);
  });
});

describe("Mauri Barber — Nearby Barber Matching & Schedule Conflict Detection", () => {
  const nowMs = Date.UTC(2026, 11, 5, 12, 0, 0);

  const makeBarber = (overrides: Partial<BarberLocationRecord>): BarberLocationRecord => ({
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

  it("detects overlapping schedules including 15-minute turnaround buffer", () => {
    const existing: ExistingBookingSlot[] = [
      {
        bookingId: "bk_active",
        status: "accepted",
        scheduledAtMs: nowMs + 30 * 60_000,
        estimatedDurationMinutes: 45,
      },
    ];
    // Overlaps turnaround buffer
    assert.equal(hasScheduleConflict(nowMs, 20, existing), true);
    // Ends well before buffer (2 hours later)
    assert.equal(hasScheduleConflict(nowMs + 120 * 60_000, 30, existing), false);
    // Cancelled booking does NOT block
    assert.equal(
      hasScheduleConflict(nowMs + 30 * 60_000, 30, [
        { ...existing[0], status: "cancelled" },
      ]),
      false
    );
  });

  it("filters out unapproved, stale, out-of-radius, incompatible, and busy barbers and ranks by ETA", () => {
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
            status: "accepted" as BookingStatus,
            scheduledAtMs: nowMs + 10 * 60_000,
            estimatedDurationMinutes: 40,
          },
        ],
      },
    ];

    const ranked = filterAndRankBarbers(
      candidates,
      {
        lat: 40.4168,
        lng: -3.7038,
        serviceIds: ["svc_fade", "svc_beard"],
        serviceMode: "HOME",
        scheduledAtMs: nowMs,
        estimatedDurationMinutes: 35,
      },
      nowMs,
      120
    );

    assert.deepEqual(
      ranked.map((r) => r.barberId),
      ["b_near", "b_mid"]
    );
  });

  it("prevents simultaneous acceptance by a second barber once booking transitions to accepted", () => {
    // Booking starts in offered; first barber transitions offered -> accepted
    assert.equal(canTransitionBookingStatus("offered", "accepted"), true);
    // Once accepted by barber A, a competing transaction from barber B trying accepted -> accepted MUST fail
    assert.equal(canTransitionBookingStatus("accepted", "accepted"), false);
  });

  it("excludes barbers whose blocked agenda slot overlaps the requested appointment", () => {
    const blockedSlot: ExistingBookingSlot = {
      bookingId: "blocked_lunch",
      status: "accepted",
      scheduledAtMs: nowMs + 15 * 60_000,
      estimatedDurationMinutes: 60,
    };
    assert.equal(hasScheduleConflict(nowMs, 30, [blockedSlot]), true);
    assert.equal(hasScheduleConflict(nowMs + 120 * 60_000, 30, [blockedSlot]), false);
  });

  it("allows future scheduled bookings for an active barber when there is no schedule overlap", () => {
    const busyRightNow = makeBarber({
      barberId: "b_active_now",
      lat: 40.417,
      lng: -3.704,
      activeBookingId: "bk_current",
    });
    const currentSlot: ExistingBookingSlot = {
      bookingId: "bk_current",
      status: "in_service",
      scheduledAtMs: nowMs - 10 * 60_000,
      estimatedDurationMinutes: 45,
    };

    // Immediate request: excluded due to activeBookingId
    const immediateRanked = filterAndRankBarbers(
      [{ location: busyRightNow, existingBookings: [currentSlot] }],
      {
        lat: 40.4168,
        lng: -3.7038,
        serviceIds: ["svc_fade"],
        serviceMode: "HOME",
        scheduledAtMs: nowMs,
        estimatedDurationMinutes: 30,
      },
      nowMs,
      120
    );
    assert.equal(immediateRanked.length, 0);

    // Future scheduled request (+4 hours): eligible because it is outside the immediate window and has no overlap
    const futureRanked = filterAndRankBarbers(
      [{ location: busyRightNow, existingBookings: [currentSlot] }],
      {
        lat: 40.4168,
        lng: -3.7038,
        serviceIds: ["svc_fade"],
        serviceMode: "HOME",
        scheduledAtMs: nowMs + 4 * 3600_000,
        estimatedDurationMinutes: 30,
      },
      nowMs,
      120
    );
    assert.deepEqual(
      futureRanked.map((r) => r.barberId),
      ["b_active_now"]
    );
  });
});


