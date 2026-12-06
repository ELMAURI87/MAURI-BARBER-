# Guía de Compilación y Despliegue — MAURI BARBER PRO (`:pro`)

## 1. Arquitectura Multi-Módulo Compartida
Este repositorio genera **dos APKs Android nativas independientes** conectadas al mismo proyecto Firebase (`gen-lang-client-0081282146`) y a la misma base de datos Firestore (`ai-studio-android-mauribar-f5fcfae2-1f5f-417e-ba6f-ca74b78e1910`):

| Aplicación | Módulo Gradle | Package ID (`applicationId`) | APK Debug |
| :--- | :--- | :--- | :--- |
| **MAURI BARBER (Cliente)** | `:app` | `com.mauridev.mauribarber.cliente` | `app/build/outputs/apk/debug/app-debug.apk` |
| **MAURI BARBER PRO (Barberos)** | `:pro` | `com.mauridev.mauribarberpro` | `pro/build/outputs/apk/debug/pro-debug.apk` |

## 2. Generación de APKs
```bash
# Compilar APK Cliente
gradle :app:assembleDebug

# Compilar APK Profesional
gradle :pro:assembleDebug

# Ejecutar pruebas unitarias de ambos módulos y reglas de seguridad
gradle :pro:testDebugUnitTest
gradle :app:testDebugUnitTest --tests "com.example.MauriBarberDomainTest"
npm --prefix functions test
```

## 3. Configuración en Firebase Console y Secretos
1. **Panel de Secretos en AI Studio (`.env`):**
   - `MAPS_API_KEY`: clave de Google Maps SDK para Android (restringida por paquete + SHA-1).
   - `FIREBASE_RTDB_URL`: `https://gen-lang-client-0081282146-default-rtdb.europe-west1.firebasedatabase.app`.
2. **Firebase Authentication:** activa el proveedor **Teléfono (SMS)** (y opcionalmente **Google**) en el proyecto `gen-lang-client-0081282146`.
3. **Firebase Realtime Database & Storage:** despliega `/database.rules.json` y `/storage.rules` junto con las Cloud Functions v2 de `/functions/`.
4. **Aprobación administrativa de barberos:** cada registro en MAURI BARBER PRO nace en `approvalStatus = "PENDING"`. Aprueba al profesional mediante la función `adminSetBarberApproval` para habilitar disponibilidad GPS y recepción de solicitudes.
5. **Stripe Connect Express:** configura `STRIPE_SECRET_KEY` y `STRIPE_WEBHOOK_SECRET` en Cloud Functions v2 para que `createStripeConnectAccount` abra el alta segura alojada por Stripe.

## 4. Lista de Comprobación en Dispositivo Real
- **Solicitudes en segundo plano y push FCM:** comprobar que al enviar una oferta desde Cliente con PRO en segundo plano aparece la notificación del canal `pro_booking_offers` y al tocarla abre la pantalla de solicitud.
- **GPS con pantalla apagada:** activar `ESTOY DISPONIBLE`, bloquear pantalla 2 minutos y verificar en RTDB `/barberLocations/{uid}` actualizaciones cada ~30 s (y cada 5–10 s tras pulsar `EN CAMINO`).
- **Recuperación de red y desconexión:** activar modo avión 20 s (debe mostrar `Reconectando...` sin expulsar al barbero) y mantener desconexión > 120 s (debe expirar heartbeat y limpiar visibilidad).
- **Aceptación simultánea desde dos barberos:** pulsar `ACEPTAR` al mismo tiempo desde dos cuentas; la transacción atómica `acceptBooking` asigna exactamente a un barbero y devuelve error controlado al segundo.
- **Sincronización con APK Cliente:** avanzar los 5 estados (`Aceptada` → `En camino` → `He llegado` → `Servicio iniciado` → `Servicio finalizado`) y verificar la actualización en vivo en `:app`.

## CI/CD y actualización fuera de Play

El flujo aprobado de GitHub Actions y el procedimiento del actualizador están documentados en [`GITHUB_ACTIONS_RELEASE_GUIDE.md`](GITHUB_ACTIONS_RELEASE_GUIDE.md). PRO consulta únicamente `pro-update.json`, valida su `packageName` y SHA-256 y abre el instalador oficial de Android después de una confirmación expresa. Este flujo todavía requiere prueba en dispositivo real antes de declararse certificado.
