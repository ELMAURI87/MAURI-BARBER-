import { FieldValue } from "firebase-admin/firestore";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import Stripe from "stripe";
import { z } from "zod";
import {
  APP_CHECK_ENFORCED,
  createStripeClient,
  db,
  getStripeWebhookSecret,
  REGION,
  STRIPE_SECRET_KEY,
  STRIPE_WEBHOOK_SECRET,
} from "../config/firebase";
import {
  assertNotRateLimited,
  requireAuth,
  sendUserNotification,
  writeAuditLog,
} from "../utils/security";

const createPaymentIntentSchema = z.object({
  bookingId: z.string().min(1).max(128),
});

const createConnectAccountSchema = z.object({
  returnUrl: z.string().url().optional(),
  refreshUrl: z.string().url().optional(),
});

/**
 * Creates a Stripe Connect destination-charge PaymentIntent with platform commission.
 * Never receives or stores PAN/CVV; payment confirmation is strictly webhook-driven.
 */
export const createPaymentIntent = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [STRIPE_SECRET_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request, ["CUSTOMER", "ADMIN"]);
    await assertNotRateLimited(actor.uid, "createPaymentIntent", 10, 60);

    const parsed = createPaymentIntentSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const bookingRef = db.collection("bookings").doc(parsed.data.bookingId);
    const bookingSnap = await bookingRef.get();
    if (!bookingSnap.exists) {
      throw new HttpsError("not-found", "Reserva no encontrada.");
    }
    const booking = bookingSnap.data()!;

    if (actor.role !== "ADMIN" && booking.customerId !== actor.uid) {
      throw new HttpsError("permission-denied", "No puedes pagar una reserva ajena.");
    }
    if (booking.paymentMethod !== "CARD") {
      throw new HttpsError(
        "failed-precondition",
        "Esta reserva está configurada para pago en efectivo."
      );
    }
    if (booking.paymentStatus === "PAID") {
      throw new HttpsError("already-exists", "Esta reserva ya se encuentra pagada.");
    }
    const barberId = booking.barberId as string | null;
    if (!barberId) {
      throw new HttpsError(
        "failed-precondition",
        "Debe haber un barbero asignado antes de iniciar el pago con tarjeta."
      );
    }

    const payoutSnap = await db
      .collection("barbers")
      .doc(barberId)
      .collection("private")
      .doc("payout")
      .get();
    const stripeAccountId = payoutSnap.data()?.stripeAccountId as string | undefined;
    const payoutsEnabled = payoutSnap.data()?.chargesEnabled === true;

    if (!stripeAccountId || !payoutsEnabled) {
      throw new HttpsError(
        "failed-precondition",
        "El profesional aún no ha completado la verificación de cobros en Stripe Connect."
      );
    }

    const amountCents = Number(booking.totalCents);
    const commissionCents = Number(booking.commissionCents);
    const barberNetCents = amountCents - commissionCents;

    const stripe = createStripeClient();
    const paymentIntent = await stripe.paymentIntents.create(
      {
        amount: amountCents,
        currency: "eur",
        automatic_payment_methods: { enabled: true },
        application_fee_amount: commissionCents,
        transfer_data: {
          destination: stripeAccountId,
        },
        metadata: {
          bookingId: bookingSnap.id,
          customerId: String(booking.customerId),
          barberId,
          platform: "mauri_barber",
        },
      },
      {
        idempotencyKey: `pi_${bookingSnap.id}_${amountCents}`,
      }
    );

    const paymentDocId = paymentIntent.id;
    await db
      .collection("payments")
      .doc(paymentDocId)
      .set(
        {
          bookingId: bookingSnap.id,
          customerId: String(booking.customerId),
          barberId,
          method: "CARD",
          status: "PENDING",
          amountCents,
          commissionCents,
          barberNetCents,
          currency: "EUR",
          stripePaymentIntentId: paymentIntent.id,
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: actor.role,
      action: "PAYMENT_INTENT_CREATED",
      resourceType: "payment",
      resourceId: paymentDocId,
      metadata: {
        bookingId: bookingSnap.id,
        amountCents,
        commissionCents,
      },
    });

    return {
      paymentId: paymentDocId,
      clientSecret: paymentIntent.client_secret,
      amountCents,
      currency: "EUR",
    };
  }
);

/**
 * Creates or retrieves a Stripe Connect Express account in Spain (`ES`) for an approved barber
 * and generates a fresh onboarding AccountLink.
 */
export const createStripeConnectAccount = onCall(
  {
    region: REGION,
    enforceAppCheck: APP_CHECK_ENFORCED,
    secrets: [STRIPE_SECRET_KEY],
  },
  async (request) => {
    const actor = await requireAuth(request, ["BARBER"]);
    await assertNotRateLimited(actor.uid, "createStripeConnectAccount", 5, 300);

    if (!actor.barberApproved) {
      throw new HttpsError(
        "permission-denied",
        "Debes estar aprobado como barbero antes de configurar Stripe Connect."
      );
    }

    const parsed = createConnectAccountSchema.safeParse(request.data ?? {});
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const payoutRef = db
      .collection("barbers")
      .doc(actor.uid)
      .collection("private")
      .doc("payout");
    const [payoutSnap, userSnap] = await Promise.all([
      payoutRef.get(),
      db.collection("users").doc(actor.uid).get(),
    ]);

    const stripe = createStripeClient();
    let stripeAccountId = payoutSnap.data()?.stripeAccountId as string | undefined;

    if (!stripeAccountId) {
      const account = await stripe.accounts.create({
        type: "express",
        country: "ES",
        email: (userSnap.data()?.email as string | undefined) ?? actor.email ?? undefined,
        capabilities: {
          card_payments: { requested: true },
          transfers: { requested: true },
        },
        business_type: "individual",
        metadata: {
          barberId: actor.uid,
          platform: "mauri_barber",
        },
      });
      stripeAccountId = account.id;

      await payoutRef.set({
        barberId: actor.uid,
        stripeAccountId,
        chargesEnabled: account.charges_enabled,
        payoutsEnabled: account.payouts_enabled,
        detailsSubmitted: account.details_submitted,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    const returnUrl =
      parsed.data.returnUrl ||
      process.env.STRIPE_CONNECT_RETURN_URL ||
      "https://mauribarber.es/stripe/connect/return";
    const refreshUrl =
      parsed.data.refreshUrl ||
      process.env.STRIPE_CONNECT_REFRESH_URL ||
      "https://mauribarber.es/stripe/connect/refresh";

    const accountLink = await stripe.accountLinks.create({
      account: stripeAccountId,
      refresh_url: refreshUrl,
      return_url: returnUrl,
      type: "account_onboarding",
    });

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "BARBER",
      action: "STRIPE_CONNECT_ONBOARDING_STARTED",
      resourceType: "barber",
      resourceId: actor.uid,
      metadata: { stripeAccountId },
    });

    return {
      stripeAccountId,
      onboardingUrl: accountLink.url,
      expiresAt: accountLink.expires_at,
    };
  }
);

/**
 * Verified Stripe Webhook HTTPS endpoint.
 * Online payments are confirmed EXCLUSIVELY here after cryptographic signature verification.
 */
export const handleStripeWebhook = onRequest(
  {
    region: REGION,
    secrets: [STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET],
  },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).send("Method Not Allowed");
      return;
    }

    const signature = req.headers["stripe-signature"];
    const webhookSecret = getStripeWebhookSecret();
    if (!signature || typeof signature !== "string" || !webhookSecret) {
      res.status(400).send("Missing Stripe signature or webhook secret");
      return;
    }

    const stripe = createStripeClient();
    let event: Stripe.Event;
    try {
      event = stripe.webhooks.constructEvent(req.rawBody, signature, webhookSecret);
    } catch (err) {
      console.error("Stripe webhook signature verification failed", {
        error: err instanceof Error ? err.message : String(err),
      });
      res.status(400).send("Invalid Stripe webhook signature");
      return;
    }

    try {
      switch (event.type) {
        case "payment_intent.succeeded": {
          const pi = event.data.object as Stripe.PaymentIntent;
          const bookingId = pi.metadata?.bookingId;
          const chargeId = typeof pi.latest_charge === "string" ? pi.latest_charge : null;

          if (bookingId) {
            await db.runTransaction(async (tx) => {
              const paymentRef = db.collection("payments").doc(pi.id);
              const bookingRef = db.collection("bookings").doc(bookingId);
              tx.set(
                paymentRef,
                {
                  status: "SUCCEEDED",
                  stripePaymentIntentId: pi.id,
                  stripeChargeId: chargeId,
                  updatedAt: FieldValue.serverTimestamp(),
                },
                { merge: true }
              );
              tx.update(bookingRef, {
                paymentStatus: "PAID",
                updatedAt: FieldValue.serverTimestamp(),
              });
            });

            if (pi.metadata?.customerId) {
              await sendUserNotification({
                userId: pi.metadata.customerId,
                title: "Pago confirmado",
                body: "Tu pago con tarjeta ha sido confirmado correctamente.",
                type: "PAYMENT",
                bookingId,
              });
            }

            await writeAuditLog({
              actorId: "stripe_webhook",
              actorRole: "SYSTEM",
              action: "PAYMENT_SUCCEEDED_WEBHOOK",
              resourceType: "payment",
              resourceId: pi.id,
              metadata: { bookingId, amountCents: pi.amount_received },
            });
          }
          break;
        }

        case "payment_intent.payment_failed": {
          const pi = event.data.object as Stripe.PaymentIntent;
          const bookingId = pi.metadata?.bookingId;
          await db
            .collection("payments")
            .doc(pi.id)
            .set(
              {
                status: "FAILED",
                updatedAt: FieldValue.serverTimestamp(),
              },
              { merge: true }
            );
          if (bookingId) {
            await db.collection("bookings").doc(bookingId).update({
              paymentStatus: "FAILED",
              updatedAt: FieldValue.serverTimestamp(),
            });
          }
          if (pi.metadata?.customerId) {
            await sendUserNotification({
              userId: pi.metadata.customerId,
              title: "Error en el pago",
              body: "No se pudo procesar tu tarjeta. Inténtalo de nuevo o usa otro método.",
              type: "PAYMENT",
              bookingId,
            });
          }
          break;
        }

        case "charge.refunded": {
          const charge = event.data.object as Stripe.Charge;
          const piId =
            typeof charge.payment_intent === "string" ? charge.payment_intent : null;
          if (piId) {
            const paymentRef = db.collection("payments").doc(piId);
            const paymentSnap = await paymentRef.get();
            const isFullRefund = charge.amount_refunded >= charge.amount;
            await paymentRef.set(
              {
                status: isFullRefund ? "REFUNDED" : "PARTIALLY_REFUNDED",
                updatedAt: FieldValue.serverTimestamp(),
              },
              { merge: true }
            );
            const bookingId = paymentSnap.data()?.bookingId as string | undefined;
            if (bookingId && isFullRefund) {
              await db.collection("bookings").doc(bookingId).update({
                paymentStatus: "REFUNDED",
                updatedAt: FieldValue.serverTimestamp(),
              });
            }
            await writeAuditLog({
              actorId: "stripe_webhook",
              actorRole: "SYSTEM",
              action: "PAYMENT_REFUNDED_WEBHOOK",
              resourceType: "payment",
              resourceId: piId,
              metadata: { amountRefunded: charge.amount_refunded, bookingId },
            });
          }
          break;
        }

        case "account.updated": {
          const account = event.data.object as Stripe.Account;
          const barberId = account.metadata?.barberId;
          if (barberId) {
            await Promise.all([
              db
                .collection("barbers")
                .doc(barberId)
                .collection("private")
                .doc("payout")
                .set(
                  {
                    barberId,
                    stripeAccountId: account.id,
                    chargesEnabled: account.charges_enabled,
                    payoutsEnabled: account.payouts_enabled,
                    detailsSubmitted: account.details_submitted,
                    updatedAt: FieldValue.serverTimestamp(),
                  },
                  { merge: true }
                ),
              db.collection("barbers").doc(barberId).update({
                stripeOnboardingComplete: account.details_submitted,
                stripePayoutsEnabled: account.payouts_enabled && account.charges_enabled,
                updatedAt: FieldValue.serverTimestamp(),
              }),
            ]);
          }
          break;
        }

        default:
          break;
      }

      res.status(200).json({ received: true });
    } catch (err) {
      console.error("Stripe webhook processing error", {
        eventType: event.type,
        error: err instanceof Error ? err.message : String(err),
      });
      res.status(500).send("Webhook processing error");
    }
  }
);
