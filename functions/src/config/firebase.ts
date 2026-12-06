import * as admin from "firebase-admin";
import { getFirestore } from "firebase-admin/firestore";
import { defineSecret } from "firebase-functions/params";
import Stripe from "stripe";

if (admin.apps.length === 0) {
  admin.initializeApp();
}

export const REGION = process.env.FIREBASE_REGION || "europe-west1";
export const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-mauribar-f5fcfae2-1f5f-417e-ba6f-ca74b78e1910";

export const APP_CHECK_ENFORCED = process.env.APP_CHECK_ENFORCED !== "false";

// Secret Manager bindings for Firebase Functions v2
export const STRIPE_SECRET_KEY = defineSecret("STRIPE_SECRET_KEY");
export const STRIPE_WEBHOOK_SECRET = defineSecret("STRIPE_WEBHOOK_SECRET");
export const GOOGLE_ROUTES_API_KEY = defineSecret("GOOGLE_ROUTES_API_KEY");

export const app = admin.app();
export const db = getFirestore(app, FIRESTORE_DATABASE_ID);
export const rtdb = admin.database(app);
export const auth = admin.auth(app);
export const messaging = admin.messaging(app);
export const storage = admin.storage(app);

export function createStripeClient(): Stripe {
  const apiKey = STRIPE_SECRET_KEY.value() || process.env.STRIPE_SECRET_KEY || "";
  if (!apiKey || apiKey === "DISABLED") {
    throw new Error(
      "Los pagos online con Stripe están desactivados (modo solo efectivo)."
    );
  }
  return new Stripe(apiKey, {
    apiVersion: "2025-02-24.acacia",
    typescript: true,
  });
}

export function getGoogleRoutesApiKey(): string {
  try {
    const raw = GOOGLE_ROUTES_API_KEY.value() || process.env.GOOGLE_ROUTES_API_KEY || "";
    return raw === "DISABLED" ? "" : raw;
  } catch {
    const raw = process.env.GOOGLE_ROUTES_API_KEY || "";
    return raw === "DISABLED" ? "" : raw;
  }
}

export function getStripeWebhookSecret(): string {
  try {
    const raw = STRIPE_WEBHOOK_SECRET.value() || process.env.STRIPE_WEBHOOK_SECRET || "";
    return raw === "DISABLED" ? "" : raw;
  } catch {
    const raw = process.env.STRIPE_WEBHOOK_SECRET || "";
    return raw === "DISABLED" ? "" : raw;
  }
}
