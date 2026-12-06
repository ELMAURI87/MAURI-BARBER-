# Guía de configuración, APK de depuración y publicación — MAURI BARBER (Cliente)

## 1. Identidad de la aplicación
- **Nombre:** `Mauri Barber` (`MAURI BARBER`)
- **Application ID (Package):** `com.mauridev.mauribarber.cliente`
- **Idioma / Región / Moneda:** `es-ES` · España · `EUR` · Prefijo predeterminado `+34`
- **Proyecto Firebase compartido:** `gen-lang-client-0081282146`
- **Base de datos Firestore:** `ai-studio-android-mauribar-f5fcfae2-1f5f-417e-ba6f-ca74b78e1910` (región `europe-west1`)

## 2. Configuración de claves en AI Studio Secrets (sin `local.properties`)
Abre el panel **Secrets** en Google AI Studio y define las claves definidas en `/.env.example`:
- `MAPS_API_KEY`: clave de **Google Maps SDK for Android** restringida al paquete `com.mauridev.mauribarber.cliente` y a la huella SHA-1 de tu certificado de firma.
- `FIREBASE_RTDB_URL`: URL de tu instancia Realtime Database en `europe-west1`.
- **Pagos:** la aplicación cliente opera exclusivamente con **pago en efectivo al finalizar** (no requiere clave de Stripe).

> **Importante:** No crees ni edites `local.properties`. Las variables de Secrets se inyectan automáticamente en `BuildConfig` y en el `AndroidManifest.xml` al compilar.

## 3. Activación manual en Firebase Console (`gen-lang-client-0081282146`)
1. **Authentication → Sign-in method:** activa **Teléfono (SMS)** (añade números de prueba si lo deseas). **Google Sign-In** ya funciona como acceso alternativo inmediato mediante `CredentialManager`.
2. **Realtime Database:** crea la base de datos en `europe-west1` y despliega `/database.rules.json`:
   ```bash
   firebase deploy --only database
   ```
3. **Cloud Storage:** activa Storage y despliega `/storage.rules`:
   ```bash
   firebase deploy --only storage
   ```
4. **Cloud Functions v2 (plan Blaze):** configura los secretos de servidor (`STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, `GOOGLE_ROUTES_API_KEY`) en `/functions/.env` o Secret Manager y despliega:
   ```bash
   npm --prefix functions install
   npm --prefix functions run build
   firebase deploy --only functions,firestore:indexes
   ```
5. **App Check:** registra la app con **Play Integrity** para producción y añade el token de depuración en desarrollo.
6. **Catálogo inicial en Firestore:** crea los documentos reales de `services` (`active: true`, precios en céntimos `basePriceCents`, `currency: "EUR"`), `settings/global`, `shops` y `barbers` (`approvalStatus: "APPROVED"`).

## 4. APK de depuración instalable
La compilación estándar genera la APK instalable firmada con el `debug.keystore` del proyecto en:
```text
app/build/outputs/apk/debug/app-debug.apk
```
Comando equivalente:
```bash
gradle :app:assembleDebug
```
También puedes descargar la APK directamente desde el menú de exportación/ajustes de AI Studio.

## 5. Compilación de Release firmada (APK y AAB para Google Play)
Define las variables de entorno del almacén de claves de subida (`upload` keystore) y **no** subas el archivo `.jks` al repositorio:
```bash
export KEYSTORE_PATH="/ruta/segura/my-upload-key.jks"
export STORE_PASSWORD="***"
export KEY_PASSWORD="***"

# APK Release firmada
gradle :app:assembleRelease
# Salida: app/build/outputs/apk/release/app-release.apk

# Android App Bundle (AAB) para Google Play Console
gradle :app:bundleRelease
# Salida: app/build/outputs/bundle/release/app-release.aab
```

### Lista previa a publicar en Google Play
- Añadir las huellas **SHA-1** y **SHA-256** del certificado de Google Play App Signing en Firebase Console (`com.mauridev.mauribarber.cliente`) y en la restricción de `MAPS_API_KEY`.
- Verificar que la clave de Stripe en `STRIPE_PUBLISHABLE_KEY` sea `pk_live_...` y que el webhook `handleStripeWebhook` esté configurado en modo live con verificación de firma.
- Confirmar que el formulario de Seguridad de datos (Data Safety) en Play Console declara: nombre, teléfono, dirección de servicio, ubicación aproximada/precisa **solo durante el uso**, y la eliminación de cuenta in-app (`Perfil → Eliminar mi cuenta`, `deleteUserAccount`).

## CI/CD y actualización fuera de Play

El flujo aprobado de GitHub Actions y el procedimiento del actualizador están documentados en [`GITHUB_ACTIONS_RELEASE_GUIDE.md`](GITHUB_ACTIONS_RELEASE_GUIDE.md). El Cliente consulta únicamente `cliente-update.json`, valida su `packageName` y SHA-256 y abre el instalador oficial de Android después de una confirmación expresa. Este flujo todavía requiere prueba en dispositivo real antes de declararse certificado.
