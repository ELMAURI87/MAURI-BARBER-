// MAURI BARBER — Shared Firebase Cloud Functions v2 Backend (Region: europe-west1)

export {
  findNearbyBarbers,
  createBooking,
  dispatchBooking,
  acceptBooking,
  rejectBooking,
  cancelBooking,
  markBarberEnRoute,
  markBarberArrived,
  startService,
  completeBooking,
  expireBookingOffer,
} from "./functions/bookingFunctions";

export {
  updateBarberAvailability,
  onPresenceStatusChanged,
  scheduledCleanupStaleData,
  onReviewCreated,
} from "./functions/barberAndGeoFunctions";

export {
  createPaymentIntent,
  handleStripeWebhook,
  createStripeConnectAccount,
} from "./functions/paymentFunctions";

export {
  deleteUserAccount,
  setUserRoleAndClaims,
  approveBarber,
} from "./functions/accountAndAdminFunctions";

export {
  adminVerifyAccess,
  adminSetUserSuspension,
  adminListBarberDocuments,
  adminUpdateBookingStatus,
  adminIssueRefund,
  adminUpdatePlatformSettings,
  adminUpsertService,
  adminUpsertShop,
  adminUpdateSupportTicket,
  adminGetStripeConnectSummary,
} from "./functions/adminPanelFunctions";
