import { FirebaseApp, getApps, initializeApp } from "firebase/app";
import { initializeAppCheck, ReCaptchaEnterpriseProvider } from "firebase/app-check";
import { Auth, getAuth } from "firebase/auth";
import { Database, getDatabase } from "firebase/database";
import { Firestore, getFirestore } from "firebase/firestore";
import { Functions, getFunctions } from "firebase/functions";
import { FirebaseStorage, getStorage } from "firebase/storage";

export const SHARED_PROJECT_ID =
  import.meta.env.VITE_FIREBASE_PROJECT_ID || "gen-lang-client-0081282146";

export const SHARED_FIRESTORE_DATABASE_ID =
  import.meta.env.VITE_FIRESTORE_DATABASE_ID ||
  "ai-studio-android-mauribar-f5fcfae2-1f5f-417e-ba6f-ca74b78e1910";

export const SHARED_DATABASE_URL =
  import.meta.env.VITE_FIREBASE_DATABASE_URL ||
  "https://gen-lang-client-0081282146-default-rtdb.europe-west1.firebasedatabase.app";

export const SHARED_FUNCTIONS_REGION =
  import.meta.env.VITE_FIREBASE_FUNCTIONS_REGION || "europe-west1";

const rawApiKey = (import.meta.env.VITE_FIREBASE_API_KEY || "").trim();
const rawAppId = (import.meta.env.VITE_FIREBASE_APP_ID || "").trim();

export const isFirebaseWebConfigured =
  rawApiKey.length > 10 &&
  !rawApiKey.includes("TU_WEB_API_KEY") &&
  rawAppId.length > 10 &&
  !rawAppId.includes("TU_WEB_APP_ID");

export interface FirebaseServices {
  app: FirebaseApp;
  auth: Auth;
  db: Firestore;
  rtdb: Database;
  functions: Functions;
  storage: FirebaseStorage;
  appCheckActive: boolean;
}

let cachedServices: FirebaseServices | null = null;

export function getFirebaseServices(): FirebaseServices | null {
  if (!isFirebaseWebConfigured) {
    return null;
  }
  if (cachedServices) {
    return cachedServices;
  }

  const firebaseConfig = {
    apiKey: rawApiKey,
    authDomain:
      import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ||
      `${SHARED_PROJECT_ID}.firebaseapp.com`,
    databaseURL: SHARED_DATABASE_URL,
    projectId: SHARED_PROJECT_ID,
    storageBucket:
      import.meta.env.VITE_FIREBASE_STORAGE_BUCKET ||
      `${SHARED_PROJECT_ID}.firebasestorage.app`,
    messagingSenderId:
      import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || "890242176716",
    appId: rawAppId,
  };

  const app = getApps().length > 0 ? getApps()[0] : initializeApp(firebaseConfig);

  let appCheckActive = false;
  const recaptchaSiteKey = (
    import.meta.env.VITE_RECAPTCHA_ENTERPRISE_SITE_KEY || ""
  ).trim();
  if (recaptchaSiteKey.length > 5 && typeof window !== "undefined") {
    try {
      initializeAppCheck(app, {
        provider: new ReCaptchaEnterpriseProvider(recaptchaSiteKey),
        isTokenAutoRefreshEnabled: true,
      });
      appCheckActive = true;
    } catch {
      // App Check already initialized during HMR
    }
  }

  cachedServices = {
    app,
    auth: getAuth(app),
    db: getFirestore(app, SHARED_FIRESTORE_DATABASE_ID),
    rtdb: getDatabase(app, SHARED_DATABASE_URL),
    functions: getFunctions(app, SHARED_FUNCTIONS_REGION),
    storage: getStorage(app),
    appCheckActive,
  };

  return cachedServices;
}
