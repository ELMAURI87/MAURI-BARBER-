# MAURI BARBER — Arquitectura Central y Backend Compartido (Fase 1)

## 1. Visión General del Sistema

**Mauri Barber** es una plataforma española de contratación de servicios de barbería bajo demanda (domicilio y establecimiento físico) diseñada con una arquitectura **backend único compartido** para tres clientes:

1. **App Android Cliente** (próxima fase)
2. **App Android Barbero** (próxima fase)
3. **Panel Web de Administración** (próxima fase)

Todos los clientes comparten un único backend sobre **Firebase / Google Cloud** desplegado en región europea **`europe-west1`** (cumplimiento RGPD / UE):

- **Proyecto Firebase provisionado:** `gen-lang-client-0081282146`
- **Base de datos Firestore nombrada:** `ai-studio-android-mauribar-f5fcfae2-1f5f-417e-ba6f-ca74b78e1910`
- **Región de cómputo y datos:** `europe-west1` (Bélgica, UE)
- **Identificador de paquete Android cliente:** `com.mauridev.mauribarber.cliente`

---

## 2. Esquema de Base de Datos Cloud Firestore

Definición formal en [`/firebase-blueprint.json`](../firebase-blueprint.json), modelos Kotlin en [`MauriBarberModels.kt`](../app/src/main/java/com/example/core/model/MauriBarberModels.kt), reglas en [`/firestore.rules`](../firestore.rules) e índices compuestos en [`/firestore.indexes.json`](../firestore.indexes.json).

| # | Colección / Subcolección | Propósito | Política de Acceso |
|---|---|---|---|
| 1 | `users/{userId}` | Identidad, teléfono E.164, nombre, foto, rol (`CUSTOMER`, `BARBER`, `ADMIN`), tokens FCM y consentimiento RGPD. | Lectura/edición limitada solo propietario o `ADMIN`. Prohibido auto-asignarse `ADMIN` o falsificar `phoneVerified`. |
| 2 | `barbers/{barberId}` | Perfil profesional, estado (`PENDING`, `APPROVED`, `REJECTED`, `SUSPENDED`), servicios, modalidades (`HOME`/`SHOP`), disponibilidad y radio (`1..50 km`). | Descubrimiento autenticado solo cuando `approvalStatus == 'APPROVED'`. Nuevos barberos siempre nacen en `PENDING` y offline. |
| 2b | `barbers/{barberId}/private/payout` | `stripeAccountId` y estado de verificación Stripe Connect Express (aislado de consultas públicas). | Solo lectura propietario o `ADMIN`. Escritura exclusiva Admin SDK. |
| 3 | `shops/{shopId}` | Establecimientos físicos en España, código postal, coordenadas, geohash y horarios. | Lectura autenticada de locales activos; edición por barbero propietario (`verified` solo `ADMIN`). |
| 4 | `services/{serviceId}` | Catálogo oficial (`HAIRCUT`, `BEARD`, `SHAVE`, `TREATMENT`, `COMBO`), duración y precio base en céntimos EUR. | Lectura autenticada de servicios activos; escritura solo `ADMIN`. |
| 5 | `bookings/{bookingId}` | Reservas con precios calculados en servidor, máquina de estados, `statusHistory` auditable e `idempotencyKey`. | Lectura solo cliente, barbero asignado/ofertado o `ADMIN`. **Todas las escrituras ocurren exclusivamente vía Cloud Functions transaccionales.** |
| 5b | `bookings/{bookingId}/private/address` | Dirección exacta, portal/piso, notas de acceso y teléfono del cliente. | **Aislamiento RGPD:** visible al barbero **únicamente** cuando `barberId == auth.uid` y `status in ['accepted', 'barber_en_route', 'arrived', 'in_service']`. Se revoca automáticamente al completar o cancelar. |
| 6 | `reviews/{reviewId}` | Valoraciones (1-5) y comentarios. `reviewId == bookingId` garantiza máximo 1 reseña por reserva completada. | Creación verificada por cliente sobre reserva `completed`; inmutable tras publicación. |
| 7 | `payments/{paymentId}` | Registro contable de pagos con tarjeta (Stripe Connect) y efectivo. **Nunca almacena PAN ni CVV.** | Lectura participantes o `ADMIN`. Escritura exclusiva backend/webhook verificado. |
| 8 | `notifications/{notificationId}` | Historial de notificaciones push/in-app por usuario. | Lectura y marcado `read: true` solo propietario; creación exclusiva servidor. |
| 9 | `settings/{settingId}` | Configuración global (`settings/global`): comisión en puntos básicos, suplemento domicilio, timeout de ofertas, antigüedad máxima de GPS. | Lectura `global` autenticada; escritura solo `ADMIN`. |
| 10 | `support_tickets/{ticketId}` | Incidencias y reclamaciones con bloqueo de estados terminales (`RESOLVED`, `CLOSED`). | Creación/lectura por usuario propietario; resolución por `ADMIN`. |
| 11 | `admins/{uid}`, `audit_logs/{logId}`, `rate_limits/{id}`, `idempotency_keys/{id}` | Gobernanza, auditoría inmutable, limitación de tasa y protección contra reservas duplicadas. | Escritura exclusiva Admin SDK (`audit_logs` lectura solo `ADMIN`). |

---

## 3. Geolocalización en Tiempo Real (Firebase Realtime Database)

Reglas completas en [`/database.rules.json`](../database.rules.json):

- **`/barberLocations/{barberId}`**: coordenadas GPS (`lat`, `lng`, `geohash`), `online`, `available`, `maxRadiusKm`, `approvalStatus`, `updatedAt`.
  - Solo barberos con custom claims `role == 'BARBER' && barberApproved == true` pueden escribir cuando están `online: true` y `available: true`.
  - Cuando el barbero desactiva disponibilidad (`updateBarberAvailability`) o se desconecta (`onPresenceStatusChanged`), el nodo se elimina inmediatamente.
- **`/customerLocations/{bookingId}`**: ubicación temporal del cliente para facilitar el encuentro.
  - Accesible al barbero asignado **únicamente** si `/activeBookingAccess/{bookingId}` confirma `barberId == auth.uid && addressRevealed == true` en estado activo.
  - Eliminado automáticamente al completar, cancelar o expirar la reserva.
- **`/presence/{userId}`**: gestionado con `onDisconnect()` para detectar caídas de red o cierre forzado de la app y disparar `onPresenceStatusChanged`.
- **`/activeBookingAccess/{bookingId}`**: puente de autorización escrito exclusivamente desde Cloud Functions (`".write": false` para clientes).

---

## 4. Máquina de Estados de Reserva y Sistema de Asignación

Estados implementados en [`domainLogic.ts`](../functions/src/utils/domainLogic.ts) y [`bookingFunctions.ts`](../functions/src/functions/bookingFunctions.ts):

```text
requested ──► searching ──► offered ──► accepted ──► barber_en_route ──► arrived ──► in_service ──► completed
    │             │            │           │               │                │            │
    └──► cancelled ◄───────────┴───────────┴───────────────┴────────────────┴────────────┘
                  │            │
                  └──► expired ◄┘ (sin candidatos o sin respuesta tras maxDispatchAttempts)
```

### Flujo de Búsqueda y Despacho (`findNearbyBarbers`, `dispatchBooking`, `acceptBooking`, `rejectBooking`, `expireBookingOffer`)

1. Búsqueda por **geohash bounding boxes** (`geofire-common`) sobre `/barberLocations` cruzada con Firestore `barbers` y `bookings`.
2. Filtrado estricto por: aprobación `APPROVED`, `online && available`, frescura GPS (`staleLocationMaxAgeSeconds`), modalidad (`HOME`/`SHOP`), cobertura de todos los `serviceIds`, radio máximo de desplazamiento (`maxRadiusKm`) y detección de solapes de agenda con margen de 15 minutos.
3. Cálculo real de distancia y ETA por carretera mediante **Google Maps Platform Routes API v2** (`directions/v2:computeRoutes`, región `ES`), con fallback geodésico transparente si la clave aún no está configurada.
4. **Aceptación atómica (`acceptBooking`):** transacción Firestore que impide que dos barberos acepten la misma reserva y, solo al confirmarse, habilita `addressRevealed: true`.
5. **Expiración automática (`scheduledCleanupStaleData` cada 1 minuto + `expireBookingOffer`):** expira ofertas sin respuesta, reasigna al siguiente candidato y purga posiciones GPS obsoletas.

---

## 5. Pagos con Stripe Connect Express y Efectivo

Implementado en [`paymentFunctions.ts`](../functions/src/functions/paymentFunctions.ts):

- **`createStripeConnectAccount`**: crea/recupera cuentas Express en España (`country: 'ES'`) para barberos aprobados y devuelve un `AccountLink` seguro.
- **`createPaymentIntent`**: crea `PaymentIntent` en EUR con `application_fee_amount` (comisión configurable desde `settings/global`) y `transfer_data.destination` hacia la cuenta Stripe Connect del barbero, usando clave de idempotencia.
- **`handleStripeWebhook`**: verifica obligatoriamente la firma criptográfica (`stripe.webhooks.constructEvent`) antes de actualizar `payments` y `bookings` (`payment_intent.succeeded`, `payment_intent.payment_failed`, `charge.refunded`, `account.updated`). **Nunca se confía en respuestas del cliente APK para confirmar pagos.**
- **Pago en efectivo (`CASH`)**: al aceptar se registra en `payments` como `CASH_PENDING` y al completar (`completeBooking` con `cashCollected: true`) queda confirmado como `CASH_CONFIRMED` con `cashConfirmedBy` y marca temporal del servidor.
- **Reembolsos automáticos:** al cancelar una reserva ya pagada con tarjeta (`cancelBooking`), el backend emite un reembolso Stripe con reversión de transferencia (`reverse_transfer: true`, `refund_application_fee: true`).

---

## 6. Seguridad, Privacidad y RGPD (España / UE)

- **Roles y Custom Claims:** `CUSTOMER`, `BARBER`, `ADMIN` gestionados únicamente desde servidor (`setUserRoleAndClaims` y `approveBarber` con Firebase Admin SDK).
- **Firebase App Check:** exigido por defecto (`enforceAppCheck: APP_CHECK_ENFORCED`) en todas las Cloud Functions invocables.
- **Rate Limiting e Idempotencia:** limitación por ventana fija en `rate_limits` y bloqueo de reservas duplicadas en `idempotency_keys`.
- **Derecho de Supresión (Art. 17 RGPD — `deleteUserAccount`):** bloquea borrado si hay reservas activas, elimina ubicaciones temporales en RTDB, archivos en Storage, perfil PII y cuenta en Firebase Auth, conservando registros fiscales anonimizados conforme a la normativa española.

---

## 7. Inventario de Funciones de Servidor Implementadas (`/functions/src`)

| Función | Tipo | Descripción |
|---|---|---|
| `findNearbyBarbers` | `onCall` | Búsqueda por geohash + filtros + Google Routes ETA |
| `createBooking` | `onCall` | Creación idempotente, precios en servidor, aislamiento de dirección |
| `dispatchBooking` | `onCall` | Despacho secuencial al mejor barbero candidato |
| `acceptBooking` | `onCall` | Aceptación atómica transaccional y revelación de dirección |
| `rejectBooking` | `onCall` | Rechazo de oferta y re-despacho automático al siguiente candidato |
| `cancelBooking` | `onCall` | Cancelación, limpieza RTDB y reembolso Stripe automático si procede |
| `markBarberEnRoute` | `onCall` | Transición `accepted -> barber_en_route` |
| `markBarberArrived` | `onCall` | Transición `accepted/barber_en_route -> arrived` |
| `startService` | `onCall` | Transición `arrived -> in_service` |
| `completeBooking` | `onCall` | Finalización, confirmación de cobro en efectivo y borrado de ubicación RTDB |
| `expireBookingOffer` | `onCall` | Expiración de oferta vencida y paso al siguiente candidato |
| `updateBarberAvailability` | `onCall` | Control de disponibilidad solo para barberos `APPROVED`; borra GPS al desconectar |
| `createPaymentIntent` | `onCall` | PaymentIntent Stripe Connect con comisión configurable |
| `handleStripeWebhook` | `onRequest` | Webhook verificado por firma Stripe para cobros, reembolsos y cuentas Connect |
| `createStripeConnectAccount` | `onCall` | Alta y onboarding de cuenta Stripe Connect Express (`ES`) |
| `deleteUserAccount` | `onCall` | Borrado de cuenta y datos personales (Art. 17 RGPD) |
| `setUserRoleAndClaims` | `onCall` (Admin) | Asignación segura de roles y custom claims con Firebase Admin SDK |
| `approveBarber` | `onCall` (Admin) | Aprobación/rechazo/suspensión de barberos y sincronización de claim `barberApproved` |
| `onPresenceStatusChanged` | RTDB Trigger | Limpieza automática de `/barberLocations/{userId}` al desconectarse |
| `scheduledCleanupStaleData` | Cloud Scheduler (1 min) | Expiración automática de ofertas vencidas y purga de posiciones GPS obsoletas |

---

## 8. Verificación y Pruebas Superadas

- **Reglas de Firestore (`firestore.test.js` contra emulador local en puerto `8085`):** 5/5 suites aprobadas (bloqueo no autenticado, anti-escalación a `ADMIN`, anti-spoofing de email, inicio `PENDING` de barberos, aislamiento de `private/payout`, revelación de dirección solo tras `accepted` y revocación en `completed`, reseñas 1:1, pagos solo servidor, bloqueo de estado terminal en soporte y auditoría).
- **Lógica de backend TypeScript (`functions/test/domainLogic.test.ts`):** 9/9 pruebas unitarias aprobadas (máquina de estados, comisiones Stripe Connect, validaciones españolas E.164/CP/límites geográficos, enmascaramiento de coordenadas, conflictos de agenda y ranking de barberos).
- **Compilación Android (`:app`):** modelos compartidos Kotlin, Google Sign-In con Credential Manager y repositorio Firestore nombrado verificados sin errores.
