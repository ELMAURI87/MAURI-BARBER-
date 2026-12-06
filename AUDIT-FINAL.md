# MAURI BARBER — auditoría final de integración y entrega

**Fecha:** 2026-12-06
**Rama:** `feature/admin-control-panel`
**Proyecto Firebase declarado:** `gen-lang-client-0081282146`

## Estado ejecutivo

La arquitectura de tres productos está preparada en el monorepo: MAURI BARBER CLIENTE (`com.mauridev.mauribarber.cliente`), MAURI BARBER PRO (`com.mauridev.mauribarberpro`) y MAURI BARBER ADMIN. Los tres apuntan al mismo proyecto Firebase declarado, con Firestore nombrado, RTDB en `europe-west1` y Cloud Functions en `europe-west1`.

**No se declara la entrega desplegada.** No hay APKs generadas ni URL pública Hosting verificada porque el entorno no tiene Android SDK disponible y Firebase CLI/sesión autorizada no están disponibles.

## Verificaciones realizadas

- ADMIN: `npm ci --ignore-scripts`, `npm test` (4/4), `npm run build` y `git diff --check`: correctos.
- Functions: `npm ci --ignore-scripts`, `npm run build`, `npm test` (12/12): correctos.
- Integración estática: los callables usados por Cliente, PRO y ADMIN tienen exports equivalentes en Functions; las colecciones principales (`users`, `barbers`, `services`, `shops`, `bookings`, `payments`, `reviews`, `notifications`, `support_tickets`, `settings`) y las rutas RTDB revisadas son coherentes.
- Seguridad: ADMIN requiere autenticación, rol/claim `ADMIN` resuelto server-side y `adminVerifyAccess`; las operaciones administrativas sensibles son callable Functions y quedan auditadas. Las reglas Firestore/RTDB/Storage separan datos privados y operaciones server-authoritative.
- Pagos: PaymentIntents, webhooks firmados y reembolsos están server-side. Stripe se obtiene desde Secret Manager y el cliente falla cerrado si no hay secreto. No se activaron pagos reales.

## Hallazgo y corrección de Firebase Android

El repositorio no contiene un `google-services.json` correcto para los dos paquetes Android. El JSON encontrado en `public/assets/aistudio/` correspondía a `com.mauridev.mauribarber`, un paquete distinto, por lo que se eliminó para evitar una vinculación errónea y exposición pública innecesaria.

Se añadieron `app/.env.example` y `pro/.env.example` con la URL RTDB compartida y placeholders no secretos. Se añadió `**/google-services.json` a `.gitignore`. Antes de compilar, hay que descargar desde el proyecto Firebase existente un JSON para cada paquete o suministrar la configuración equivalente mediante el flujo seguro de build. No se deben inventar API keys ni copiar secretos al repositorio.

## Bloqueos de build y despliegue

La orden Android intentada fue:

```bash
./gradlew :app:testDebugUnitTest :pro:testDebugUnitTest :app:assembleDebug :pro:assembleDebug :app:assembleRelease :pro:assembleRelease --no-daemon
```

El proceso se bloqueó antes de compilar por ausencia de Android SDK/`ANDROID_HOME`/`local.properties`. No se generaron APKs. Tampoco hay keystore release verificado; la firma release espera `KEYSTORE_PATH`, `STORE_PASSWORD` y `KEY_PASSWORD`. Con SDK y configuración Firebase correctos, se deben generar y renombrar:

- `MAURI-BARBER-CLIENTE.apk`
- `MAURI-BARBER-PRO.apk`

Después hay que comprobar sus `applicationId` con `aapt` o `apkanalyzer` y probar instalación simultánea.

Firebase CLI tampoco está disponible (`firebase: command not found`), por lo que no se pudo comprobar autenticación, desplegar Hosting/Functions ni verificar acceso ADMIN y carga de datos en una URL pública.

## Procedimiento pendiente autorizado

1. Proporcionar en el entorno de build el Android SDK compatible y la configuración Firebase Android correcta para ambos paquetes; no subir JSONs ni secretos al repositorio.
2. Ejecutar tests/build debug y release, comprobar IDs e instalación.
3. Preparar `admin/.env.local` con la App Web real del mismo proyecto.
4. Con Firebase CLI y una cuenta con permisos, verificar el proyecto seleccionado y ejecutar `npm --prefix admin run build` y `firebase deploy --only hosting` desde la raíz.
5. Abrir la URL resultante, verificar autenticación ADMIN, `adminVerifyAccess` y lectura real de datos.
6. Solo después de esas comprobaciones crear una etiqueta/release y adjuntar APKs. No publicar en Google Play ni activar cobros reales.

## Costes y mantenimiento

Firebase puede generar costes por lecturas/escrituras Firestore, RTDB, Storage, Functions, Hosting, App Check y mensajería según cuotas y uso del proyecto. Google Maps/Routes y Stripe tienen tarifas propias; Stripe añade comisiones por pago y posibles costes de Connect según país/configuración. Revisar cuotas y facturación en las consolas oficiales antes de producción.

Mantenimiento mínimo: revisar reglas y claims, rotar secretos de Secret Manager, monitorizar Functions y Stripe webhooks, revisar cuotas Firebase/Maps/Stripe, actualizar dependencias con pruebas y conservar `google-services.json` fuera de Git.
