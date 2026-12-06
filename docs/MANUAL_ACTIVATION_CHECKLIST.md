# MAURI BARBER — Checklist de Activación Manual, Facturación y Credenciales Externas

Antes de desplegar el backend a producción y comenzar la Fase 2 (App Android Cliente y App Android Barbero), revisa y activa los siguientes servicios en **Firebase Console**, **Google Cloud Console** y **Stripe Dashboard**.

## Proyecto Firebase Provisionado

- **Project ID actual:** `gen-lang-client-0081282146`
- **Firestore Database ID:** `ai-studio-android-mauribar-f5fcfae2-1f5f-417e-ba6f-ca74b78e1910`
- **Storage Bucket:** `gen-lang-client-0081282146.firebasestorage.app`
- **Reglas de Firestore:** ya desplegadas y verificadas mediante pruebas locales.
- **Firebase Authentication (Google Sign-In):** ya provisionado y vinculado al certificado SHA-1/SHA-256 del proyecto Android.

> Si posteriormente deseas usar un proyecto independiente con ID `mauri-barber-dev`, créalo en Firebase Console, actualiza `.firebaserc`, sustituye `app/google-services.json` y ejecuta los comandos de despliegue indicados abajo.

---

## Servicios que Requieren Activación Manual, Facturación o Credenciales Externas

### 1. Facturación de Google Cloud — Plan Blaze (OBLIGATORIO)
- **Por qué es necesario:** Cloud Functions de 2.ª generación, Cloud Scheduler (`scheduledCleanupStaleData`), Firebase Secret Manager y las llamadas salientes a APIs externas (Stripe y Google Routes) requieren el plan de pago por uso **Blaze**.
- **Acción:** En Firebase Console → *Usage and billing* → actualizar a **Blaze** y configurar alertas de presupuesto.

### 2. Firebase Realtime Database (Activación manual)
- **Por qué es necesario:** Almacena ubicaciones temporales (`/barberLocations`, `/customerLocations`, `/presence`, `/activeBookingAccess`).
- **Acción:**
  1. Firebase Console → *Build → Realtime Database → Create Database*.
  2. Seleccionar región europea **`europe-west1`** (RGPD).
  3. Desplegar las reglas ya creadas: `firebase deploy --only database`.

### 3. Firebase Storage (Activación manual)
- **Por qué es necesario:** Avatares, portafolio de barberos, documentación KYC de verificación (DNI/NIE/Autónomo) y adjuntos de soporte.
- **Acción:**
  1. Firebase Console → *Build → Storage → Get started* en región europea (`eur3` / `europe-west1`).
  2. Desplegar las reglas ya creadas: `firebase deploy --only storage`.

### 4. Firebase Authentication — Teléfono SMS (Activación manual)
- **Por qué es necesario:** Validación real de teléfonos españoles (`+34...`) exigida antes de crear reservas y activar cuentas profesionales.
- **Acción:** Firebase Console → *Build → Authentication → Sign-in method → Phone* → Habilitar (y opcionalmente configurar números de prueba para desarrollo).

### 5. Firebase App Check (Activación manual)
- **Por qué es necesario:** Todas las Cloud Functions invocables exigen App Check por defecto (`APP_CHECK_ENFORCED=true`) para bloquear tráfico automatizado o clientes no oficiales.
- **Acción:**
  1. Firebase Console → *Build → App Check*.
  2. Registrar las apps Android con **Play Integrity** (y registrar tokens de depuración para emuladores/desarrollo).
  3. Registrar el panel web admin con **reCAPTCHA Enterprise**.
  4. Activar *Enforcement* en Firestore, Realtime Database, Storage y Cloud Functions una vez verificados los clientes.

### 6. Firebase Cloud Messaging (FCM)
- **Por qué es necesario:** Envío en tiempo real de ofertas de reserva, cambios de estado y avisos de pago.
- **Acción:** Confirmar que la API **Firebase Cloud Messaging API (V1)** esté habilitada en Google Cloud Console → *APIs & Services*.

### 7. Google Maps Platform (Credencial externa + facturación)
- **Por qué es necesario:** Cálculo de distancias y tiempos reales de llegada (`Routes API`) en backend y mapas en las apps móviles.
- **Acción:**
  1. En Google Cloud Console → *APIs & Services*, habilitar:
     - **Routes API** (para backend `findNearbyBarbers` y `dispatchBooking`)
     - **Maps SDK for Android** (para las futuras APKs)
     - **Places API (New)** (para autocompletado de direcciones en España)
  2. Crear una clave de servidor restringida exclusivamente a **Routes API** y guardarla en Secret Manager:
     ```bash
     firebase functions:secrets:set GOOGLE_ROUTES_API_KEY
     ```

### 8. Stripe Connect Express — España (Credenciales externas)
- **Por qué es necesario:** Cobros con tarjeta, comisiones de plataforma, reembolsos y transferencias a barberos en España (`ES`, `EUR`).
- **Acción:**
  1. Crear cuenta Stripe y activar **Stripe Connect** (tipo de cuentas conectadas: **Express**, país **España**).
  2. Guardar la clave secreta de Stripe en Firebase Secret Manager:
     ```bash
     firebase functions:secrets:set STRIPE_SECRET_KEY
     ```
  3. Desplegar Cloud Functions para obtener la URL pública de `handleStripeWebhook`.
  4. En Stripe Dashboard → *Developers → Webhooks*, crear un endpoint apuntando a la URL de `handleStripeWebhook` escuchando:
     - `payment_intent.succeeded`
     - `payment_intent.payment_failed`
     - `charge.refunded`
     - `account.updated`
  5. Guardar el signing secret (`whsec_...`) en Secret Manager:
     ```bash
     firebase functions:secrets:set STRIPE_WEBHOOK_SECRET
     ```

### 9. Comandos Finales de Despliegue del Backend
```bash
# 1. Desplegar índices compuestos de Firestore, reglas RTDB, Storage y Cloud Functions v2
firebase deploy --only firestore:indexes,database,storage,functions

# 2. Inicializar documento settings/global (desde Admin Panel o Admin SDK)
# Campos recomendados: platformCommissionBps=1500, homeServiceFeeCents=500,
# offerTimeoutSeconds=45, maxDispatchAttempts=5, staleLocationMaxAgeSeconds=120, defaultCurrency="EUR"
```
