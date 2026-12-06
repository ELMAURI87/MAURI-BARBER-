import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  computeDashboardMetrics,
  formatEur,
  isAuditedOverrideRequired,
  maskPhoneNumber,
  maskStripeIdentifier,
} from "./adminAnalytics";
import { createDemoSnapshot } from "./demoDataset";
import { AdminSnapshot, DEFAULT_ADMIN_SETTINGS } from "../types/admin";

describe("MAURI BARBER ADMIN — Analytics & Security Guards", () => {
  it("never fabricates stats when production database is empty", () => {
    const emptySnapshot: AdminSnapshot = {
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
    const m = computeDashboardMetrics(emptySnapshot);
    assert.equal(m.totalCustomers, 0);
    assert.equal(m.totalBarbers, 0);
    assert.equal(m.connectedBarbers, 0);
    assert.equal(m.pendingBarbers, 0);
    assert.equal(m.activeBookings, 0);
    assert.equal(m.completedBookings, 0);
    assert.equal(m.cancelledBookings, 0);
    assert.equal(m.grossRevenueCents, 0);
    assert.equal(m.platformCommissionsCents, 0);
    assert.equal(m.cityDistribution.length, 0);
    assert.equal(m.activityEvolution.length, 14);
  });

  it("aggregates exact KPIs, EUR commissions, and city rankings on isolated demo snapshot", () => {
    const now = Date.UTC(2026, 11, 5, 16, 0, 0);
    const demo = createDemoSnapshot(now);
    const m = computeDashboardMetrics(demo, now);

    assert.equal(m.totalCustomers, 4);
    assert.equal(m.totalBarbers, 5);
    assert.equal(m.connectedBarbers, 3);
    assert.equal(m.pendingBarbers, 1);
    assert.equal(m.activeBookings, 1);
    assert.equal(m.completedBookings, 3);
    assert.equal(m.cancelledBookings, 1);
    // Confirmed payments: 2900 + 1600 + 4100 = 8600 cents (86.00 EUR)
    assert.equal(m.grossRevenueCents, 8600);
    assert.equal(m.onlineRevenueCents, 7000);
    assert.equal(m.cashRevenueCents, 1600);
    // Commissions: 435 + 240 + 615 = 1290 cents
    assert.equal(m.platformCommissionsCents, 1290);
    assert.equal(m.openTickets, 1);
    assert.ok(m.cityDistribution.some((c) => c.city === "Madrid"));
    assert.ok(formatEur(8600).includes("86,00"));
  });

  it("masks phone numbers and Stripe IDs to prevent raw PII/credential exposure", () => {
    assert.equal(maskPhoneNumber("+34612345678"), "+346 ••• •678");
    assert.equal(maskPhoneNumber(null), null);
    assert.equal(maskStripeIdentifier("pi_3Q9abc1234567890"), "pi_••••7890");
    assert.equal(maskStripeIdentifier("acct_1NxyzABCDEF"), "acct_••••CDEF");
  });

  it("flags completed or paid bookings as requiring mandatory audited override", () => {
    const demo = createDemoSnapshot();
    const completedBk = demo.bookings.find((b) => b.status === "completed")!;
    const activeBk = demo.bookings.find((b) => b.status === "barber_en_route")!;

    assert.equal(isAuditedOverrideRequired(completedBk), true);
    assert.equal(isAuditedOverrideRequired(activeBk), false);
  });
});
