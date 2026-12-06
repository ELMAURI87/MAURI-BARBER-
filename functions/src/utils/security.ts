import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { CallableRequest, HttpsError } from "firebase-functions/v2/https";
import { auth, db, messaging } from "../config/firebase";
import {
  DEFAULT_PLATFORM_SETTINGS,
  NotificationType,
  PlatformSettings,
  UserRole,
} from "../types/domain";

export interface AuthenticatedContext {
  uid: string;
  role: UserRole;
  email: string | null;
  phoneNumber: string | null;
  barberApproved: boolean;
}

const BOOTSTRAPPED_ADMIN_EMAIL = "mauricioflores87icloud@gmail.com";

export async function requireAuth(
  request: CallableRequest<unknown>,
  allowedRoles?: UserRole[]
): Promise<AuthenticatedContext> {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }

  const uid = request.auth.uid;
  const token = request.auth.token;
  const claimRole = token.role as UserRole | undefined;
  const isBootstrappedAdmin =
    token.email === BOOTSTRAPPED_ADMIN_EMAIL && token.email_verified === true;

  let role: UserRole = claimRole ?? "CUSTOMER";
  let barberApproved = token.barberApproved === true;

  if (!claimRole) {
    if (isBootstrappedAdmin) {
      role = "ADMIN";
    } else {
      const [adminDoc, userDoc] = await Promise.all([
        db.collection("admins").doc(uid).get(),
        db.collection("users").doc(uid).get(),
      ]);
      if (adminDoc.exists) {
        role = "ADMIN";
      } else if (userDoc.exists) {
        const userRole = userDoc.data()?.role as UserRole | undefined;
        if (userRole === "BARBER" || userRole === "CUSTOMER") {
          role = userRole;
        }
      }
    }
  }

  if (role === "BARBER" && !barberApproved) {
    const barberDoc = await db.collection("barbers").doc(uid).get();
    barberApproved = barberDoc.exists && barberDoc.data()?.approvalStatus === "APPROVED";
  }

  if (allowedRoles && !allowedRoles.includes(role)) {
    // Re-check authoritative server-side custom claims in case the client JWT is stale
    // right after an administrator approved the barber or updated their role.
    try {
      const freshAuthUser = await auth.getUser(uid);
      const freshRole = freshAuthUser.customClaims?.role as UserRole | undefined;
      if (freshRole && allowedRoles.includes(freshRole)) {
        role = freshRole;
        if (freshAuthUser.customClaims?.barberApproved === true) {
          barberApproved = true;
        }
      }
    } catch {
      // Ignore Auth lookup errors and fall through to Firestore verification / denial
    }

    if (!allowedRoles.includes(role) && allowedRoles.includes("BARBER")) {
      const barberDoc = await db.collection("barbers").doc(uid).get();
      if (barberDoc.exists && barberDoc.data()?.approvalStatus === "APPROVED") {
        role = "BARBER";
        barberApproved = true;
      }
    }
  }

  if (allowedRoles && !allowedRoles.includes(role)) {
    throw new HttpsError(
      "permission-denied",
      `Insufficient role. Required one of: ${allowedRoles.join(", ")}.`
    );
  }

  return {
    uid,
    role,
    email: (token.email as string | undefined) ?? null,
    phoneNumber: (token.phone_number as string | undefined) ?? null,
    barberApproved,
  };
}

/**
 * Enforces fixed-window rate limiting stored in Firestore `rate_limits` collection.
 */
export async function assertNotRateLimited(
  uid: string,
  action: string,
  maxRequests: number,
  windowSeconds: number
): Promise<void> {
  const nowMs = Date.now();
  const windowId = Math.floor(nowMs / (windowSeconds * 1000));
  const docId = `${action}_${uid}_${windowId}`;
  const docRef = db.collection("rate_limits").doc(docId);

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(docRef);
    const currentCount = snap.exists ? Number(snap.data()?.count ?? 0) : 0;
    if (currentCount >= maxRequests) {
      throw new HttpsError(
        "resource-exhausted",
        `Rate limit exceeded for ${action}. Please retry shortly.`
      );
    }
    tx.set(
      docRef,
      {
        uid,
        action,
        count: currentCount + 1,
        windowStart: Timestamp.fromMillis(windowId * windowSeconds * 1000),
        expiresAt: Timestamp.fromMillis((windowId + 1) * windowSeconds * 1000),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  });
}

export async function writeAuditLog(params: {
  actorId: string;
  actorRole: UserRole | "SYSTEM";
  action: string;
  resourceType: string;
  resourceId: string;
  metadata?: Record<string, unknown>;
}): Promise<void> {
  await db.collection("audit_logs").add({
    actorId: params.actorId,
    actorRole: params.actorRole,
    action: params.action,
    resourceType: params.resourceType,
    resourceId: params.resourceId,
    metadata: params.metadata ?? {},
    timestamp: FieldValue.serverTimestamp(),
  });
}

export async function loadPlatformSettings(): Promise<PlatformSettings> {
  const snap = await db.collection("settings").doc("global").get();
  if (!snap.exists) {
    return DEFAULT_PLATFORM_SETTINGS;
  }
  const d = snap.data() ?? {};
  return {
    platformCommissionBps:
      typeof d.platformCommissionBps === "number"
        ? d.platformCommissionBps
        : DEFAULT_PLATFORM_SETTINGS.platformCommissionBps,
    homeServiceFeeCents:
      typeof d.homeServiceFeeCents === "number"
        ? d.homeServiceFeeCents
        : DEFAULT_PLATFORM_SETTINGS.homeServiceFeeCents,
    offerTimeoutSeconds:
      typeof d.offerTimeoutSeconds === "number"
        ? d.offerTimeoutSeconds
        : DEFAULT_PLATFORM_SETTINGS.offerTimeoutSeconds,
    maxDispatchAttempts:
      typeof d.maxDispatchAttempts === "number"
        ? d.maxDispatchAttempts
        : DEFAULT_PLATFORM_SETTINGS.maxDispatchAttempts,
    staleLocationMaxAgeSeconds:
      typeof d.staleLocationMaxAgeSeconds === "number"
        ? d.staleLocationMaxAgeSeconds
        : DEFAULT_PLATFORM_SETTINGS.staleLocationMaxAgeSeconds,
    defaultCurrency: "EUR",
    supportEmail:
      typeof d.supportEmail === "string"
        ? d.supportEmail
        : DEFAULT_PLATFORM_SETTINGS.supportEmail,
  };
}

export async function sendUserNotification(params: {
  userId: string;
  title: string;
  body: string;
  type: NotificationType;
  bookingId?: string;
  data?: Record<string, string>;
}): Promise<void> {
  const notificationPayload: Record<string, unknown> = {
    userId: params.userId,
    title: params.title,
    body: params.body,
    type: params.type,
    read: false,
    createdAt: FieldValue.serverTimestamp(),
  };
  if (params.bookingId) {
    notificationPayload.bookingId = params.bookingId;
  }

  await db.collection("notifications").add(notificationPayload);

  const userSnap = await db.collection("users").doc(params.userId).get();
  const tokens = (userSnap.data()?.fcmTokens as string[] | undefined) ?? [];
  if (tokens.length === 0) return;

  try {
    const response = await messaging.sendEachForMulticast({
      tokens,
      notification: {
        title: params.title,
        body: params.body,
      },
      data: {
        type: params.type,
        ...(params.bookingId ? { bookingId: params.bookingId } : {}),
        ...(params.data ?? {}),
      },
      android: {
        priority: params.type === "BOOKING_OFFER" ? "high" : "normal",
      },
    });

    // Prune invalid tokens to keep fcmTokens clean and bounded
    const invalidTokens: string[] = [];
    response.responses.forEach((res, idx) => {
      if (!res.success) {
        const code = res.error?.code;
        if (
          code === "messaging/invalid-registration-token" ||
          code === "messaging/registration-token-not-registered"
        ) {
          invalidTokens.push(tokens[idx]);
        }
      }
    });
    if (invalidTokens.length > 0) {
      await db
        .collection("users")
        .doc(params.userId)
        .update({
          fcmTokens: FieldValue.arrayRemove(...invalidTokens),
          updatedAt: FieldValue.serverTimestamp(),
        });
    }
  } catch (err) {
    console.warn("FCM multicast delivery warning", {
      userId: params.userId,
      error: err instanceof Error ? err.message : String(err),
    });
  }
}
