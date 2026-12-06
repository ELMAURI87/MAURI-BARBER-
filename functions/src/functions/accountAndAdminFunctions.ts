import { FieldValue } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { z } from "zod";
import {
  APP_CHECK_ENFORCED,
  auth,
  db,
  REGION,
  rtdb,
  storage,
} from "../config/firebase";
import { BarberApprovalStatus, UserRole } from "../types/domain";
import {
  assertNotRateLimited,
  requireAuth,
  sendUserNotification,
  writeAuditLog,
} from "../utils/security";

const setUserRoleSchema = z.object({
  targetUid: z.string().min(1).max(128),
  role: z.enum(["CUSTOMER", "BARBER", "ADMIN"]),
});

const approveBarberSchema = z.object({
  barberId: z.string().min(1).max(128),
  decision: z.enum(["APPROVED", "REJECTED", "SUSPENDED"]),
  reason: z.string().max(300).optional(),
});

const deleteUserSchema = z.object({
  targetUid: z.string().min(1).max(128).optional(),
});

/**
 * Exclusively assigns roles (including ADMIN) via Firebase Admin SDK custom claims
 * and mirrors admin membership in `/admins/{uid}`. Clients can NEVER self-promote.
 */
export const setUserRoleAndClaims = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "setUserRoleAndClaims", 20, 60);

    const parsed = setUserRoleSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }
    const { targetUid, role } = parsed.data;

    const existingUser = await auth.getUser(targetUid);
    const existingClaims = existingUser.customClaims ?? {};

    await auth.setCustomUserClaims(targetUid, {
      ...existingClaims,
      role,
      barberApproved: role === "BARBER" ? existingClaims.barberApproved === true : false,
    });

    const batch = db.batch();
    batch.set(
      db.collection("users").doc(targetUid),
      {
        role: role as UserRole,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    const adminDocRef = db.collection("admins").doc(targetUid);
    if (role === "ADMIN") {
      batch.set(adminDocRef, {
        uid: targetUid,
        grantedBy: actor.uid,
        grantedAt: FieldValue.serverTimestamp(),
      });
    } else {
      batch.delete(adminDocRef);
    }
    await batch.commit();

    await writeAuditLog({
      actorId: actor.uid,
      actorRole: "ADMIN",
      action: "USER_ROLE_UPDATED",
      resourceType: "user",
      resourceId: targetUid,
      metadata: { role },
    });

    return { targetUid, role };
  }
);

/**
 * Administrative barber approval workflow.
 * Updates Firestore approvalStatus and synchronizes `barberApproved` custom claim so RTDB
 * security rules allow/deny GPS publishing atomically.
 */
export const approveBarber = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request, ["ADMIN"]);
    await assertNotRateLimited(actor.uid, "approveBarber", 30, 60);

    const parsed = approveBarberSchema.safeParse(request.data);
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }
    const { barberId, decision, reason } = parsed.data;

    const barberRef = db.collection("barbers").doc(barberId);
    const barberSnap = await barberRef.get();
    if (!barberSnap.exists) {
      throw new HttpsError("not-found", "Perfil de barbero no encontrado.");
    }

    const approved = decision === "APPROVED";
    const authUser = await auth.getUser(barberId);
    await auth.setCustomUserClaims(barberId, {
      ...(authUser.customClaims ?? {}),
      role: "BARBER",
      barberApproved: approved,
    });

    const updateFields: Record<string, unknown> = {
      approvalStatus: decision as BarberApprovalStatus,
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (!approved) {
      updateFields.available = false;
      updateFields.online = false;
    }

    await Promise.all([
      barberRef.update(updateFields),
      approved
        ? db.collection("users").doc(barberId).set(
            {
              role: "BARBER",
              updatedAt: FieldValue.serverTimestamp(),
            },
            { merge: true }
          )
        : Promise.resolve(),
      !approved ? rtdb.ref(`barberLocations/${barberId}`).remove() : Promise.resolve(),
      sendUserNotification({
        userId: barberId,
        title: approved ? "¡Cuenta de barbero aprobada!" : "Actualización de tu solicitud",
        body: approved
          ? "Ya puedes activar tu disponibilidad y empezar a recibir reservas."
          : `Estado de cuenta actualizado a ${decision}.${reason ? ` Motivo: ${reason}` : ""}`,
        type: "BARBER_APPROVAL",
      }),
      writeAuditLog({
        actorId: actor.uid,
        actorRole: "ADMIN",
        action: `BARBER_${decision}`,
        resourceType: "barber",
        resourceId: barberId,
        metadata: { reason: reason ?? null },
      }),
    ]);

    return { barberId, approvalStatus: decision };
  }
);

/**
 * GDPR / RGPD Right to Erasure (Art. 17):
 * Blocks deletion while active bookings are in progress, removes temporary RTDB locations
 * & presence, deletes personal files from Storage, removes user/barber PII docs,
 * anonymizes personal address subcollections, and deletes the Firebase Auth account.
 */
export const deleteUserAccount = onCall(
  { region: REGION, enforceAppCheck: APP_CHECK_ENFORCED },
  async (request) => {
    const actor = await requireAuth(request);
    await assertNotRateLimited(actor.uid, "deleteUserAccount", 3, 300);

    const parsed = deleteUserSchema.safeParse(request.data ?? {});
    if (!parsed.success) {
      throw new HttpsError("invalid-argument", parsed.error.message);
    }

    const targetUid = parsed.data.targetUid ?? actor.uid;
    if (targetUid !== actor.uid && actor.role !== "ADMIN") {
      throw new HttpsError(
        "permission-denied",
        "Solo puedes eliminar tu propia cuenta."
      );
    }

    // Prevent account deletion during active in-flight bookings
    const [activeAsCustomer, activeAsBarber] = await Promise.all([
      db
        .collection("bookings")
        .where("customerId", "==", targetUid)
        .where("status", "in", [
          "requested",
          "searching",
          "offered",
          "accepted",
          "barber_en_route",
          "arrived",
          "in_service",
        ])
        .limit(1)
        .get(),
      db
        .collection("bookings")
        .where("barberId", "==", targetUid)
        .where("status", "in", ["accepted", "barber_en_route", "arrived", "in_service"])
        .limit(1)
        .get(),
    ]);

    if (!activeAsCustomer.empty || !activeAsBarber.empty) {
      throw new HttpsError(
        "failed-precondition",
        "No puedes eliminar la cuenta mientras tengas una reserva activa. Cancela o finaliza primero el servicio."
      );
    }

    // 1. Delete temporary RTDB geolocation and presence nodes
    await Promise.all([
      rtdb.ref(`barberLocations/${targetUid}`).remove(),
      rtdb.ref(`presence/${targetUid}`).remove(),
    ]);

    // 2. Delete user-uploaded files in Storage
    try {
      const bucket = storage.bucket();
      await Promise.all([
        bucket.deleteFiles({ prefix: `users/${targetUid}/` }).catch(() => undefined),
        bucket.deleteFiles({ prefix: `barbers/${targetUid}/` }).catch(() => undefined),
      ]);
    } catch {
      // Bucket may not yet be activated in fresh dev projects
    }

    // 3. Delete personal Firestore documents & notifications; purge private address subdocs
    const [notificationsSnap, customerBookingsSnap] = await Promise.all([
      db.collection("notifications").where("userId", "==", targetUid).limit(200).get(),
      db.collection("bookings").where("customerId", "==", targetUid).limit(200).get(),
    ]);

    const batch = db.batch();
    batch.delete(db.collection("users").doc(targetUid));
    batch.delete(db.collection("barbers").doc(targetUid));
    batch.delete(db.collection("barbers").doc(targetUid).collection("private").doc("payout"));
    batch.delete(db.collection("admins").doc(targetUid));

    for (const notif of notificationsSnap.docs) {
      batch.delete(notif.ref);
    }
    for (const bookingDoc of customerBookingsSnap.docs) {
      // Remove exact street address & phone while retaining anonymized fiscal booking record
      batch.delete(bookingDoc.ref.collection("private").doc("address"));
    }
    await batch.commit();

    // Parent document deletion does not remove Firestore subcollections. Purge
    // customer-owned favorites and saved addresses explicitly.
    await Promise.all([
      db.recursiveDelete(db.collection("users").doc(targetUid).collection("favorites")),
      db.recursiveDelete(db.collection("users").doc(targetUid).collection("saved_addresses")),
    ]);

    // 4. Write immutable GDPR audit log before deleting Firebase Auth account
    await writeAuditLog({
      actorId: actor.uid,
      actorRole: actor.role,
      action: "USER_ACCOUNT_DELETED_GDPR",
      resourceType: "user",
      resourceId: targetUid,
    });

    // 5. Delete Firebase Auth identity
    await auth.deleteUser(targetUid);

    return { deletedUid: targetUid, gdprErased: true };
  }
);
