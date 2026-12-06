# CI/CD y actualizaciones Android — MAURI BARBER

## Alcance y estado

El repositorio contiene tres workflows separados:

- `.github/workflows/ci.yml`: se ejecuta en pull requests y pushes a `main` o `feature/**`. Ejecuta tests y compilación debug independientes de `:app` y `:pro`, además de tests/build de ADMIN y Functions. No crea Releases ni despliega Firebase.
- `.github/workflows/release.yml`: sólo se inicia manualmente (`workflow_dispatch`). Los jobs Cliente y PRO son independientes: cada uno prepara sus credenciales, ejecuta sus tests y genera su APK release firmada. El job `publish` sólo empieza si ambos jobs pasan y usa el environment protegido `release-approved`.
- `.github/workflows/admin-hosting.yml`: sólo se inicia manualmente y usa el environment protegido `firebase-production`. Valida ADMIN y Functions y, tras la aprobación del environment, despliega únicamente Hosting.

Estos workflows no sustituyen una prueba en un dispositivo Android real. Hasta completar la comprobación de instalación, actualización, permisos y rollback en dispositivos, el actualizador debe considerarse implementado pero no certificado en campo.

## Secrets de GitHub

Configurar los siguientes secrets en el repositorio o, preferiblemente, en el environment que corresponda. Nunca guardar sus valores en Git:

| Secret | Uso |
|---|---|
| `CLIENT_GOOGLE_SERVICES_JSON_B64` | `google-services.json` del applicationId Cliente, codificado en Base64 |
| `PRO_GOOGLE_SERVICES_JSON_B64` | `google-services.json` del applicationId PRO, codificado en Base64 |
| `RELEASE_KEYSTORE_B64` | Keystore de subida común si las dos aplicaciones se publican con él; Base64 |
| `RELEASE_STORE_PASSWORD` | Contraseña del almacén |
| `RELEASE_KEY_PASSWORD` | Contraseña del alias `upload` |
| `CLIENT_MAPS_API_KEY` | Clave Maps Android restringida a `com.mauridev.mauribarber.cliente` y SHA-1 |
| `PRO_MAPS_API_KEY` | Clave Maps Android restringida a `com.mauridev.mauribarberpro` y SHA-1 |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | Cuenta de servicio limitada a despliegue de Hosting del proyecto existente |
| `ADMIN_FIREBASE_API_KEY`, `ADMIN_FIREBASE_APP_ID` | Configuración pública de la App Web ADMIN |
| `ADMIN_FIREBASE_STORAGE_BUCKET`, `ADMIN_FIREBASE_MESSAGING_SENDER_ID` | Configuración de la App Web ADMIN |
| `ADMIN_RECAPTCHA_ENTERPRISE_SITE_KEY` | App Check web, si está habilitado |
| `ADMIN_MAPS_API_KEY` | Maps JavaScript con referrer restringido; queda pendiente hasta habilitar la API correspondiente |

La clave Maps web vacía no debe sustituirse por una clave sin restricciones. Si no está disponible, compilar ADMIN sin mapa activo o dejar el despliegue pendiente.

## Protecciones recomendadas de GitHub

Proteger `main` exige pull request, status checks de `CI — validación` y prohibir push directo. Crear dos environments con revisores obligatorios:

1. `release-approved`: revisión explícita antes de publicar una GitHub Release.
2. `firebase-production`: revisión explícita antes de desplegar ADMIN.

La aprobación del environment no convierte un workflow fallido en publicable: `publish` tiene `needs: [client, pro]` y el despliegue ejecuta validación antes de `firebase deploy`.

## Publicar una versión aprobada

1. Crear un PR con el código y documentación. Esperar que CI pase en Cliente, PRO, ADMIN y Functions.
2. Incrementar `versionCode` respecto de la última versión de cada aplicación y elegir un `versionName`. El workflow inyecta ambos valores como propiedades Gradle; el código fuente conserva valores por defecto para builds locales.
3. En **Actions → Release aprobada — Android → Run workflow**, introducir por ejemplo:
   - `tag`: `v1.1.0`
   - `version_code`: `2`
   - `version_name`: `1.1.0`
   - `release_notes`: texto que se mostrará en ambas apps.
4. Aprobar el environment `release-approved` sólo después de revisar que los tests y la firma sean correctos.
5. El workflow adjunta `MAURI-BARBER-CLIENTE.apk`, `MAURI-BARBER-PRO.apk` y sus ficheros SHA-256. También adjunta `cliente-update.json` y `pro-update.json`.

No se genera una APK release si falla un test, la configuración de firma o cualquiera de los dos jobs. El workflow no sube keystores, JSON Firebase ni ficheros `.env`.

## Cómo detectan y descargan actualizaciones las apps

Cada app consulta exclusivamente su manifiesto:

- Cliente: `https://github.com/ELMAURI87/MAURI-BARBER-/releases/latest/download/cliente-update.json`
- PRO: `https://github.com/ELMAURI87/MAURI-BARBER-/releases/latest/download/pro-update.json`

El manifiesto contiene `packageName`, `versionCode`, `versionName`, `releaseNotes`, `apkUrl` y `sha256`. La app:

1. exige que el `packageName` coincida con su propio identificador;
2. compara `versionCode` con el instalado;
3. exige URL HTTPS y SHA-256 hexadecimal de 64 caracteres;
4. descarga la APK en caché privada, nunca en una ruta compartida;
5. calcula SHA-256 y rechaza la APK si no coincide;
6. muestra novedades y pide pulsar **Descargar e instalar**;
7. abre el instalador oficial de Android mediante `FileProvider` y `ACTION_VIEW`;
8. si Android exige permiso, abre la pantalla oficial **Permitir desde esta fuente** y muestra instrucciones.

No hay instalación silenciosa, no se concede permiso automáticamente y cada APK tiene un manifiesto y nombre de asset propios. La actualización sólo puede completarse si Android muestra su confirmación nativa.

## Despliegue autorizado de ADMIN

En **Actions → ADMIN — Hosting autorizado → Run workflow**, iniciar el workflow y aprobar `firebase-production`. Se ejecutan `npm test`, `npm run build`, tests/build de Functions y después `firebase deploy --only hosting`. No despliega Firestore, RTDB, Storage ni Functions como efecto lateral.

La cuenta de servicio debe pertenecer al proyecto `gen-lang-client-0081282146` y tener sólo los permisos necesarios para Hosting. No activar Blaze, pagos, Stripe live ni APIs adicionales desde este workflow.

## Validación pendiente en dispositivo

Antes de declarar el sistema operativo en producción, probar en un Android compatible, para cada aplicación: detección de una versión superior, rechazo de hash manipulado, descarga completa, permiso de fuente desconocida, confirmación del instalador, actualización sobre la versión anterior conservando datos y comportamiento cuando se cancela o no hay red. Registrar el modelo, versión Android, resultado y fecha en la checklist de release.
