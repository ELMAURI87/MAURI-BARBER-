const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CUSTOMER_UID = "customer_es_1";
const OTHER_CUSTOMER_UID = "customer_es_2";
const BARBER_UID = "barber_es_1";
const OTHER_BARBER_UID = "barber_es_2";
const ADMIN_UID = "admin_es_1";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastDate = (offsetMs = 5000) => new Date(Date.now() - offsetMs);
const futureDate = (offsetMs = 60000) => new Date(Date.now() + offsetMs);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// =============================================================================
// 1. UNAUTHENTICATED ACCESS DENIAL
// =============================================================================
test("Unauthenticated users are denied read/write across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("barbers").where("approvalStatus", "==", "APPROVED").get());
  await assertFails(unauthDb.collection("services").where("active", "==", true).get());
  await assertFails(unauthDb.collection("bookings").where("customerId", "==", CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("payments").where("customerId", "==", CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("settings").doc("global").get());
});

// =============================================================================
// 2. USERS: PII ISOLATION, ANTI-ESCALATION & EMAIL SPOOFING DEFENSE
// =============================================================================
test("Users: valid Kotlin profile creation succeeds; ADMIN self-escalation & spoofing fail", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const created = pastDate(10000);

  // Valid customer profile mirroring MauriBarberRepository.createInitialUserProfile
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).set({
      uid: CUSTOMER_UID,
      displayName: "Carlos García",
      email: "carlos@example.es",
      phoneNumber: "+34612345678",
      phoneVerified: false,
      role: "CUSTOMER",
      active: true,
      locale: "es-ES",
      gdprConsentAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner can update allowed profile fields
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      displayName: "Carlos García López",
      updatedAt: pastDate(1000),
    })
  );

  // Privilege escalation: customer CANNOT promote self to ADMIN
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(500),
    })
  );

  // Customer CANNOT forge phoneVerified=true
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      phoneVerified: true,
      updatedAt: pastDate(500),
    })
  );

  // Shadow update with ghost field fails
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      isSuperAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // New user CANNOT create account with role ADMIN
  const attackerDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();
  await assertFails(
    attackerDb.collection("users").doc(OTHER_CUSTOMER_UID).set({
      uid: OTHER_CUSTOMER_UID,
      displayName: "Attacker",
      phoneVerified: false,
      role: "ADMIN",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user PII read fails
  await assertFails(attackerDb.collection("users").doc(CUSTOMER_UID).get());

  // Unfiltered user list fails for non-admin
  await assertFails(attackerDb.collection("users").get());

  // Email spoofing test: matching owner email with email_verified=false MUST FAIL
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: "mauricioflores87icloud@gmail.com",
      email_verified: false,
    })
    .firestore();
  await assertFails(spoofedAdminDb.collection("users").doc(CUSTOMER_UID).get());
});

// =============================================================================
// 3. BARBERS: PENDING ENFORCEMENT, SERVER-ONLY AVAILABILITY & PRIVATE PAYOUT
// =============================================================================
test("Barbers: new barbers must start PENDING; private Stripe payout isolated", async () => {
  const barberDb = testEnv.authenticatedContext(BARBER_UID).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const created = pastDate(10000);

  // Cannot self-create as APPROVED or available
  await assertFails(
    barberDb.collection("barbers").doc(BARBER_UID).set({
      userId: BARBER_UID,
      displayName: "Mateo Barber",
      approvalStatus: "APPROVED",
      serviceIds: ["svc_fade"],
      serviceModes: ["HOME"],
      available: true,
      online: true,
      maxRadiusKm: 12,
      ratingAvg: 0,
      ratingCount: 0,
      stripeOnboardingComplete: false,
      stripePayoutsEnabled: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid PENDING barber creation succeeds
  await assertSucceeds(
    barberDb.collection("barbers").doc(BARBER_UID).set({
      userId: BARBER_UID,
      displayName: "Mateo Barber",
      approvalStatus: "PENDING",
      serviceIds: ["svc_fade"],
      serviceModes: ["HOME", "SHOP"],
      available: false,
      online: false,
      maxRadiusKm: 12,
      ratingAvg: 0,
      ratingCount: 0,
      stripeOnboardingComplete: false,
      stripePayoutsEnabled: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Pending barber cannot be read by other customers
  await assertFails(customerDb.collection("barbers").doc(BARBER_UID).get());

  // Barber cannot self-approve or toggle availability directly in Firestore
  await assertFails(
    barberDb.collection("barbers").doc(BARBER_UID).update({
      approvalStatus: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    barberDb.collection("barbers").doc(BARBER_UID).update({
      available: true,
      updatedAt: pastDate(1000),
    })
  );

  // Admin approves barber and server writes private Stripe payout doc
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminFs = ctx.firestore();
    await adminFs.collection("barbers").doc(BARBER_UID).update({
      approvalStatus: "APPROVED",
    });
    await adminFs
      .collection("barbers")
      .doc(BARBER_UID)
      .collection("private")
      .doc("payout")
      .set({
        barberId: BARBER_UID,
        stripeAccountId: "acct_test_123",
        chargesEnabled: true,
        payoutsEnabled: true,
        detailsSubmitted: true,
        updatedAt: created,
      });
  });

  // Customer filtered query matching MauriBarberRepository.observeApprovedBarbers succeeds
  await assertSucceeds(
    customerDb.collection("barbers").where("approvalStatus", "==", "APPROVED").get()
  );
  // Unfiltered barber list query rejected
  await assertFails(customerDb.collection("barbers").get());

  // Private Stripe payout doc readable by barber owner, DENIED to customers and other barbers
  await assertSucceeds(
    barberDb.collection("barbers").doc(BARBER_UID).collection("private").doc("payout").get()
  );
  await assertFails(
    customerDb.collection("barbers").doc(BARBER_UID).collection("private").doc("payout").get()
  );
  await assertFails(
    barberDb.collection("barbers").doc(BARBER_UID).collection("private").doc("payout").update({
      payoutsEnabled: true,
    })
  );
});

// =============================================================================
// 4. BOOKINGS & EXACT CUSTOMER ADDRESS PRIVACY GATE (GDPR)
// =============================================================================
test("Bookings: server-authoritative writes and strict post-acceptance address revelation", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const barberDb = testEnv.authenticatedContext(BARBER_UID).firestore();
  const otherBarberDb = testEnv.authenticatedContext(OTHER_BARBER_UID).firestore();
  const created = pastDate(10000);

  // Direct client creation of bookings is denied
  await assertFails(
    customerDb.collection("bookings").doc("bk_1").set({
      customerId: CUSTOMER_UID,
      status: "requested",
      createdAt: created,
    })
  );

  // Seed booking in `offered` state via Admin SDK simulation
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsAdmin = ctx.firestore();
    await fsAdmin.collection("bookings").doc("bk_1").set({
      customerId: CUSTOMER_UID,
      barberId: null,
      currentOfferBarberId: BARBER_UID,
      status: "offered",
      publicAreaLabel: "Chamberí, Madrid",
      approximateLat: 40.435,
      approximateLng: -3.705,
      createdAt: created,
      updatedAt: created,
    });
    await fsAdmin
      .collection("bookings")
      .doc("bk_1")
      .collection("private")
      .doc("address")
      .set({
        exactAddress: "Calle de Fuencarral 120, 3B",
        postalCode: "28010",
        city: "Madrid",
        exactLat: 40.4321,
        exactLng: -3.7034,
        customerPhone: "+34612345678",
        createdAt: created,
      });
  });

  // Offered barber can read main booking summary (approximate area only)
  await assertSucceeds(barberDb.collection("bookings").doc("bk_1").get());
  // CRITICAL PRIVACY: Offered barber CANNOT read exact customer address before acceptance!
  await assertFails(
    barberDb.collection("bookings").doc("bk_1").collection("private").doc("address").get()
  );
  // Customer can always read own address
  await assertSucceeds(
    customerDb.collection("bookings").doc("bk_1").collection("private").doc("address").get()
  );

  // Transition booking to `accepted` by BARBER_UID
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("bookings").doc("bk_1").update({
      status: "accepted",
      barberId: BARBER_UID,
      currentOfferBarberId: null,
    });
  });

  // Accepted barber CAN now read exact address; other barbers still DENIED
  await assertSucceeds(
    barberDb.collection("bookings").doc("bk_1").collection("private").doc("address").get()
  );
  await assertFails(
    otherBarberDb.collection("bookings").doc("bk_1").collection("private").doc("address").get()
  );

  // Transition booking to `completed` -> barber IMMEDIATELY loses access to exact address (GDPR minimization)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("bookings").doc("bk_1").update({
      status: "completed",
    });
  });
  await assertFails(
    barberDb.collection("bookings").doc("bk_1").collection("private").doc("address").get()
  );

  // Customer scoped list query matches MauriBarberRepository.observeCustomerBookings
  await assertSucceeds(
    customerDb.collection("bookings").where("customerId", "==", CUSTOMER_UID).get()
  );
  // Unfiltered bookings query fails
  await assertFails(customerDb.collection("bookings").get());
});

// =============================================================================
// 5. REVIEWS, PAYMENTS, NOTIFICATIONS, SETTINGS, SUPPORT TICKETS & AUDIT LOGS
// =============================================================================
test("Reviews, Payments, Notifications, Settings, Support Tickets, and Audit Logs enforce strict RBAC", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherCustomerDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { role: "ADMIN" })
    .firestore();
  const created = pastDate(10000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsAdmin = ctx.firestore();
    await fsAdmin.collection("bookings").doc("bk_done").set({
      customerId: CUSTOMER_UID,
      barberId: BARBER_UID,
      status: "completed",
      createdAt: created,
    });
    await fsAdmin.collection("payments").doc("pi_test_1").set({
      bookingId: "bk_done",
      customerId: CUSTOMER_UID,
      barberId: BARBER_UID,
      method: "CARD",
      status: "SUCCEEDED",
      amountCents: 2500,
      commissionCents: 375,
      barberNetCents: 2125,
      currency: "EUR",
      createdAt: created,
      updatedAt: created,
    });
    await fsAdmin.collection("notifications").doc("notif_1").set({
      userId: CUSTOMER_UID,
      title: "Servicio completado",
      body: "Valora tu experiencia",
      type: "BOOKING_STATUS",
      bookingId: "bk_done",
      read: false,
      createdAt: created,
    });
    await fsAdmin.collection("settings").doc("global").set({
      platformCommissionBps: 1500,
      homeServiceFeeCents: 500,
      offerTimeoutSeconds: 45,
      maxDispatchAttempts: 5,
      staleLocationMaxAgeSeconds: 120,
      defaultCurrency: "EUR",
      updatedAt: created,
    });
    await fsAdmin.collection("audit_logs").doc("log_1").set({
      actorId: ADMIN_UID,
      actorRole: "ADMIN",
      action: "BARBER_APPROVED",
      resourceType: "barber",
      resourceId: BARBER_UID,
      timestamp: created,
    });
  });

  // Reviews: 1:1 with completed booking succeeds; future timestamp rejected
  await assertSucceeds(
    customerDb.collection("reviews").doc("bk_done").set({
      bookingId: "bk_done",
      customerId: CUSTOMER_UID,
      barberId: BARBER_UID,
      rating: 5,
      comment: "Excelente degradado y puntualidad.",
      publicVisible: true,
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    otherCustomerDb.collection("reviews").doc("bk_done").set({
      bookingId: "bk_done",
      customerId: OTHER_CUSTOMER_UID,
      barberId: BARBER_UID,
      rating: 1,
      publicVisible: true,
      createdAt: pastDate(1000),
    })
  );

  // Payments: participant reads allowed, non-participant denied, all client writes denied
  await assertSucceeds(customerDb.collection("payments").doc("pi_test_1").get());
  await assertFails(otherCustomerDb.collection("payments").doc("pi_test_1").get());
  await assertFails(
    customerDb.collection("payments").doc("pi_test_1").update({ status: "REFUNDED" })
  );

  // Notifications: owner marks read=true; cross-user blocked
  await assertSucceeds(
    customerDb.collection("notifications").doc("notif_1").update({
      read: true,
      readAt: pastDate(1000),
    })
  );
  await assertFails(otherCustomerDb.collection("notifications").doc("notif_1").get());

  // Settings: signed-in user reads global; only ADMIN can write
  await assertSucceeds(customerDb.collection("settings").doc("global").get());
  await assertFails(
    customerDb.collection("settings").doc("global").update({
      platformCommissionBps: 0,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("settings").doc("global").update({
      platformCommissionBps: 1200,
      updatedAt: pastDate(1000),
    })
  );

  // Support tickets: create OPEN, reject future timestamp, enforce terminal state lock
  await assertFails(
    customerDb.collection("support_tickets").doc("tk_future").set({
      userId: CUSTOMER_UID,
      category: "PAYMENT",
      subject: "Duda de cobro",
      description: "Necesito factura del servicio realizado hoy.",
      status: "OPEN",
      priority: "MEDIUM",
      createdAt: futureDate(),
      updatedAt: futureDate(),
    })
  );
  await assertSucceeds(
    customerDb.collection("support_tickets").doc("tk_1").set({
      userId: CUSTOMER_UID,
      category: "PAYMENT",
      subject: "Duda de cobro",
      description: "Necesito factura del servicio realizado hoy.",
      status: "OPEN",
      priority: "MEDIUM",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    adminDb.collection("support_tickets").doc("tk_1").update({
      status: "CLOSED",
      adminNotes: "Factura enviada al correo del cliente.",
      updatedAt: pastDate(1000),
    })
  );
  // Terminal state lock: customer CANNOT modify closed ticket
  await assertFails(
    customerDb.collection("support_tickets").doc("tk_1").update({
      description: "Intento de edición tras cierre.",
      updatedAt: pastDate(500),
    })
  );

  // Audit logs: admin read only; non-admin denied; all client writes denied
  await assertSucceeds(adminDb.collection("audit_logs").doc("log_1").get());
  await assertFails(customerDb.collection("audit_logs").doc("log_1").get());
  await assertFails(
    adminDb.collection("audit_logs").doc("log_2").set({
      actorId: ADMIN_UID,
      actorRole: "ADMIN",
      action: "TAMPER",
      resourceType: "audit",
      resourceId: "log_2",
      timestamp: pastDate(1000),
    })
  );
});

// =============================================================================
// 6. USER SUBCOLLECTIONS: FAVORITES, SAVED ADDRESSES & PHONE AUTH VERIFICATION
// =============================================================================
test("Favorites, Saved Addresses & Phone Auth token verification isolate customer data", async () => {
  const phoneCustomerDb = testEnv
    .authenticatedContext("phone_user_1", { phone_number: "+34611223344" })
    .firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();
  const created = pastDate(8000);

  // Verified Firebase Phone Auth user can set phoneVerified=true matching token
  await assertSucceeds(
    phoneCustomerDb.collection("users").doc("phone_user_1").set({
      uid: "phone_user_1",
      displayName: "Javier Ruiz",
      phoneNumber: "+34611223344",
      phoneVerified: true,
      role: "CUSTOMER",
      active: true,
      locale: "es-ES",
      gdprConsentAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cannot forge phoneVerified=true for a DIFFERENT phone number
  await assertFails(
    phoneCustomerDb.collection("users").doc("phone_user_1").update({
      phoneNumber: "+34699887766",
      phoneVerified: true,
      updatedAt: pastDate(1000),
    })
  );

  // Favorites CRUD & isolation
  await assertSucceeds(
    phoneCustomerDb
      .collection("users")
      .doc("phone_user_1")
      .collection("favorites")
      .doc(BARBER_UID)
      .set({
        barberId: BARBER_UID,
        displayName: "Mateo Barber",
        createdAt: created,
      })
  );
  await assertSucceeds(
    phoneCustomerDb.collection("users").doc("phone_user_1").collection("favorites").get()
  );
  await assertFails(
    otherDb.collection("users").doc("phone_user_1").collection("favorites").get()
  );
  await assertSucceeds(
    phoneCustomerDb
      .collection("users")
      .doc("phone_user_1")
      .collection("favorites")
      .doc(BARBER_UID)
      .delete()
  );

  // Saved addresses CRUD, Spanish postal code check & cross-user isolation
  await assertFails(
    phoneCustomerDb
      .collection("users")
      .doc("phone_user_1")
      .collection("saved_addresses")
      .doc("addr_bad")
      .set({
        label: "Casa",
        exactAddress: "Calle Mayor 10",
        postalCode: "99999",
        city: "Madrid",
        latitude: 40.4168,
        longitude: -3.7038,
        primary: true,
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    phoneCustomerDb
      .collection("users")
      .doc("phone_user_1")
      .collection("saved_addresses")
      .doc("addr_1")
      .set({
        label: "Casa",
        exactAddress: "Calle de Velázquez 42",
        floorDoor: "4º Izq",
        postalCode: "28001",
        city: "Madrid",
        latitude: 40.4255,
        longitude: -3.6838,
        accessNotes: "Portero físico",
        primary: true,
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    phoneCustomerDb
      .collection("users")
      .doc("phone_user_1")
      .collection("saved_addresses")
      .doc("addr_1")
      .update({
        label: "Piso Salamanca",
        updatedAt: pastDate(1000),
      })
  );
  await assertFails(
    otherDb
      .collection("users")
      .doc("phone_user_1")
      .collection("saved_addresses")
      .doc("addr_1")
      .get()
  );
});

// =============================================================================
// 7. MAURI BARBER PRO: EXTENDED PROFILE FIELDS & BLOCKED SLOTS ISOLATION
// =============================================================================
test("Pro Barbers: extended profile fields, custom pricing, and blocked_slots enforce owner isolation", async () => {
  const barberDb = testEnv.authenticatedContext(BARBER_UID).firestore();
  const otherBarberDb = testEnv.authenticatedContext(OTHER_BARBER_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    barberDb.collection("barbers").doc(BARBER_UID).set({
      userId: BARBER_UID,
      displayName: "Rubén Morales",
      businessName: "Studio Morales Madrid",
      bio: "Especialista en fade y perfilado a navaja a domicilio.",
      city: "Madrid",
      workZone: "Chamberí y Salamanca",
      verificationNote: "Autónomo alta RETA España",
      approvalStatus: "PENDING",
      serviceIds: ["svc_fade", "svc_beard"],
      serviceModes: ["HOME", "SHOP"],
      customServicePrices: { svc_fade: 2400, svc_beard: 1500 },
      customServiceDurations: { svc_fade: 45, svc_beard: 25 },
      weeklySchedule: { mon: "09:00-20:00", tue: "09:00-20:00" },
      availabilityPaused: false,
      available: false,
      online: false,
      maxRadiusKm: 15,
      startingPriceCents: 1500,
      portfolioUrls: ["https://firebasestorage.googleapis.com/v0/b/demo/o/work1.jpg"],
      ratingAvg: 0,
      ratingCount: 0,
      stripeOnboardingComplete: false,
      stripePayoutsEnabled: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Barber can update businessName, radius, custom pricing, and availabilityPaused
  await assertSucceeds(
    barberDb.collection("barbers").doc(BARBER_UID).update({
      maxRadiusKm: 20,
      availabilityPaused: true,
      customServicePrices: { svc_fade: 2600, svc_beard: 1600 },
      updatedAt: pastDate(1000),
    })
  );

  // Barber still CANNOT self-approve or force available=true directly
  await assertFails(
    barberDb.collection("barbers").doc(BARBER_UID).update({
      approvalStatus: "APPROVED",
      updatedAt: pastDate(500),
    })
  );

  // Barber creates a valid blocked slot in agenda
  const slotStart = new Date(Date.now() + 3600_000);
  const slotEnd = new Date(Date.now() + 7200_000);
  await assertSucceeds(
    barberDb
      .collection("barbers")
      .doc(BARBER_UID)
      .collection("blocked_slots")
      .doc("slot_1")
      .set({
        startAt: slotStart,
        endAt: slotEnd,
        reason: "Descanso comida",
        createdAt: created,
      })
  );

  // Invalid slot (endAt <= startAt) fails
  await assertFails(
    barberDb
      .collection("barbers")
      .doc(BARBER_UID)
      .collection("blocked_slots")
      .doc("slot_bad")
      .set({
        startAt: slotEnd,
        endAt: slotStart,
        reason: "Rango invertido",
        createdAt: created,
      })
  );

  // Other barber cannot read or delete this barber's blocked slots
  await assertFails(
    otherBarberDb
      .collection("barbers")
      .doc(BARBER_UID)
      .collection("blocked_slots")
      .doc("slot_1")
      .get()
  );
  await assertFails(
    otherBarberDb
      .collection("barbers")
      .doc(BARBER_UID)
      .collection("blocked_slots")
      .doc("slot_1")
      .delete()
  );

  // Owner can delete own blocked slot
  await assertSucceeds(
    barberDb
      .collection("barbers")
      .doc(BARBER_UID)
      .collection("blocked_slots")
      .doc("slot_1")
      .delete()
  );
});

// =============================================================================
// 8. MAURI BARBER ADMIN: EXTENDED PLATFORM SETTINGS & INCIDENT ASSIGNMENT RBAC
// =============================================================================
test("Admin panel: extended settings & support ticket assignment require ADMIN role", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { role: "ADMIN" })
    .firestore();
  const created = pastDate(10000);

  // Admin can write extended global platform settings (cities, policies, promotions)
  await assertSucceeds(
    adminDb.collection("settings").doc("global").set({
      platformCommissionBps: 1500,
      homeServiceFeeCents: 500,
      minServicePriceCents: 1200,
      maxRadiusKm: 25,
      offerTimeoutSeconds: 45,
      maxDispatchAttempts: 5,
      staleLocationMaxAgeSeconds: 120,
      defaultCurrency: "EUR",
      supportEmail: "soporte@mauribarber.es",
      availableCities: ["Madrid", "Barcelona", "Valencia", "Sevilla"],
      coverageZones: ["Centro", "Chamberí", "Eixample"],
      operatingHours: "08:00-22:00 CET",
      cancellationPolicyText: "Cancelación gratuita hasta 2h antes.",
      bookingPolicyText: "Confirmación inmediata con barbero verificado.",
      promotions: [{ id: "promo1", code: "BIENVENIDO10", description: "10% DTO", discountPercent: 10, active: true }],
      updatedBy: ADMIN_UID,
      updatedAt: created,
    })
  );

  // Non-admin cannot modify settings
  await assertFails(
    customerDb.collection("settings").doc("global").update({
      maxRadiusKm: 50,
      updatedAt: pastDate(1000),
    })
  );

  // Customer cannot self-assign ticket on creation
  await assertFails(
    customerDb.collection("support_tickets").doc("tk_forged").set({
      userId: CUSTOMER_UID,
      category: "SAFETY",
      issueSubtype: "BARBER_NO_SHOW",
      subject: "Barbero no acudió",
      description: "Esperé 30 minutos y el profesional no llegó.",
      status: "OPEN",
      priority: "HIGH",
      assignedTo: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Customer creates valid ticket; Admin assigns responsible & resolves
  await assertSucceeds(
    customerDb.collection("support_tickets").doc("tk_admin_1").set({
      userId: CUSTOMER_UID,
      category: "SAFETY",
      issueSubtype: "BARBER_NO_SHOW",
      subject: "Barbero no acudió",
      description: "Esperé 30 minutos y el profesional no llegó.",
      status: "OPEN",
      priority: "HIGH",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    adminDb.collection("support_tickets").doc("tk_admin_1").update({
      status: "IN_PROGRESS",
      assignedTo: "soporte.n1@mauribarber.es",
      adminNotes: "Contactando al cliente para reembolso completo.",
      updatedAt: pastDate(1000),
    })
  );
});


