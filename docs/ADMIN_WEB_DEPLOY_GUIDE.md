# MAURI BARBER ADMIN — Guía de Despliegue, Dominio y Pruebas de Acceso

Panel web privado **React + TypeScript** ubicado en `/admin/`, conectado al mismo proyecto Firebase que **MAURI BARBER Cliente** (`:app`) y **MAURI BARBER PRO** (`:pro`), compartiendo autenticación, Firestore, Realtime Database, Storage y Cloud Functions v2 (`europe-west1`).

---

## 1. Arquitectura Compartida (Sin Base de Datos Independiente)

- **Proyecto Firebase:** `gen-lang-client-0081282146` (tu proyecto compartido de MAURI BARBER).
- **Base de datos Firestore (con nombre):** `ai-studio-android-mauribar-f5fcfae2-1f5f-417e-ba6f-ca74b78e1910`.
- **Realtime Database:** `https://gen-lang-client-0081282146-default-rtdb.europe-west1.firebasedatabase.app`.
- **Región Cloud Functions v2:** `europe-west1` (España / UE).
- **Moneda e idioma:** `EUR` · `es-ES` · España.

> **Cero datos inventados en producción:** Al iniciar sesión como administrador autorizado, todas las métricas proceden exclusivamente de Firestore y RTDB en tiempo real. El **ENTORNO DEMO** solo se abre si se activa explícitamente y muestra un banner permanente que aísla sus datos en memoria sin tocar Firebase.

---

## 2. Configuración Inicial del Panel Web (`/admin/`)

1. **Registrar App Web en Firebase Console:**
   - Ve a **Firebase Console → Configuración del proyecto → Tus apps → Añadir app → Web (`</>`)**.
   - Nombre sugerido: `MAURI BARBER ADMIN`.
   - Copia `apiKey` y `appId`.

2. **Crear archivo local de variables (`admin/.env.local`):**
   ```bash
   cp admin/.env.example admin/.env.local
   ```
   Completa:
   - `VITE_FIREBASE_API_KEY`: Web API Key de tu App Web.
   - `VITE_FIREBASE_APP_ID`: App ID web (`1:890242176716:web:...`).
   - `VITE_RECAPTCHA_ENTERPRISE_SITE_KEY`: clave pública de **reCAPTCHA Enterprise** registrada en **Firebase App Check → Apps → Web**.
   - `VITE_GOOGLE_MAPS_API_KEY`: clave de **Google Maps JavaScript API** restringida en Google Cloud Console por **HTTP Referrer** exclusivamente a tu dominio (`https://admin.mauribarber.es/*` y `https://gen-lang-client-0081282146.web.app/*`).

3. **Compilar y verificar pruebas locales:**
   ```bash
   npm --prefix admin install
   npm --prefix admin test
   npm --prefix admin run build
   ```
   Esto genera el bundle de producción optimizado en `/admin/dist`.

---

## 3. Despliegue en Firebase Hosting + Backend Compartido

Desde la raíz del proyecto:

```bash
# 1. Compilar y probar Cloud Functions v2 (incluye endpoints exclusivos de admin)
npm --prefix functions run build
npm --prefix functions test

# 2. Compilar el panel web admin
npm --prefix admin run build

# 3. Desplegar reglas, funciones y hosting web de administración
firebase deploy --only firestore:rules,database,storage,functions,hosting
```

`firebase.json` ya incluye cabeceras de seguridad HTTP estrictas para `/admin/dist`:
- `X-Frame-Options: DENY` (anti-clickjacking)
- `X-Content-Type-Options: nosniff`
- `Referrer-Policy: strict-origin-when-cross-origin`
- Reescritura SPA hacia `/index.html`.

---

## 4. Configuración de Dominio Personalizado (`admin.mauribarber.es`)

1. Abre **Firebase Console → Hosting → Añadir dominio personalizado**.
2. Introduce `admin.mauribarber.es`.
3. Añade en tu proveedor DNS (Cloudflare, Ionos, DonDominio, GoDaddy, etc.) los registros solicitados por Firebase:
   - Registro **TXT** de verificación de propiedad del dominio.
   - Registros **A** apuntando a las IPs dedicadas de Firebase Hosting (si usas Cloudflare, configura el proxy en **Solo DNS / nube gris** hasta que se emita el certificado SSL).
4. Añade `admin.mauribarber.es` en **Firebase Console → Authentication → Settings → Authorized domains** para habilitar Google Sign-In.
5. Añade `https://admin.mauribarber.es/*` en las restricciones HTTP Referrer de **Google Maps JS API** y en **reCAPTCHA Enterprise**.
6. Espera a que Firebase aprovisione automáticamente el certificado TLS/HTTPS.

---

## 5. Gestión de Cuentas Administradoras (Sin Registro Público)

- El panel **no tiene botón ni formulario de registro público**.
- Las reglas de Firestore bloquean que cualquier usuario cree o actualice su documento con `role: "ADMIN"`.
- El propietario inicial verificado (`mauricioflores87icloud@gmail.com`) obtiene sincronización automática de su Custom Claim `role: "ADMIN"` y documento `/admins/{uid}` al llamar a `adminVerifyAccess`.
- Para añadir un nuevo administrador, un administrador existente debe invocar la función de servidor `setUserRoleAndClaims({ targetUid: "<UID>", role: "ADMIN" })` (queda registrado en `audit_logs`).

---

## 6. Plan de Pruebas de Acceso y Seguridad

Ejecuta estas verificaciones tras cada despliegue:

| # | Prueba | Resultado esperado |
|---|---|---|
| 1 | **Usuario sin autenticar** intenta consultar Firestore (`users`, `bookings`, `audit_logs`) o invocar `adminVerifyAccess` | Rechazado (`PERMISSION_DENIED` / `unauthenticated`). |
| 2 | **Cuenta cliente (`role: CUSTOMER`)** inicia sesión con Google en el panel web | `adminVerifyAccess` devuelve `permission-denied`; pantalla muestra **Acceso denegado** y bloquea la carga de datos. |
| 3 | **Cuenta barbero (`role: BARBER`)** intenta acceder al panel web o llamar a `approveBarber` | Bloqueado por `requireAuth(request, ["ADMIN"])` en servidor; no puede auto-aprobarse. |
| 4 | **Cuenta administrador (`role: ADMIN`)** inicia sesión | Token verificado en servidor, carga datos reales de Firestore/RTDB y escribe `ADMIN_PANEL_ACCESS_VERIFIED` en `audit_logs`. |
| 5 | **Aprobar / Suspender barbero** desde *Gestión de Barberos* | Actualiza `barbers/{id}`, sincroniza Custom Claim `barberApproved`, desconecta RTDB si suspende, notifica al barbero y graba en `audit_logs`. |
| 6 | **Modificar reserva finalizada o emitir reembolso** | Obliga a introducir motivo (mín. 10 caracteres), ejecuta en servidor (`adminUpdateBookingStatus` / `adminIssueRefund`) y registra entrada inmutable en `audit_logs`. |
| 7 | **Privacidad RGPD y pagos** | Clientes solo muestran teléfono enmascarado (`+346 ••• •678`); Stripe Connect solo muestra estado e ID enmascarado (`acct_••••XXXX`); sin contraseñas, OTPs ni IBANs. |
| 8 | **Reglas y pruebas automatizadas** | `npm --prefix admin test`, `npm --prefix functions test` y `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js` pasan al 100%. |
