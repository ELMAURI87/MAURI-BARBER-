# MAURI BARBER ADMIN

Panel web administrativo de MAURI BARBER, construido con React, TypeScript, Vite y Firebase. Usa el mismo proyecto Firebase que las aplicaciones Android Cliente y PRO:

- Proyecto: `gen-lang-client-0081282146`
- Firestore: `ai-studio-android-mauribar-f5fcfae2-1f5f-417e-ba6f-ca74b78e1910`
- Functions: `europe-west1`
- Hosting: `admin/dist`

## Seguridad

El panel no tiene registro público de administradores ni modo DEMO accesible desde la interfaz. El acceso requiere Firebase Authentication y, además, una comprobación server-side mediante `adminVerifyAccess`. La cuenta debe tener el Custom Claim `role: ADMIN` y pertenecer a la resolución administrativa autorizada del backend.

Las acciones sensibles no escriben directamente en Firestore desde el navegador. Se ejecutan mediante Cloud Functions callable con validación de rol, App Check cuando está habilitado, rate limiting y registro de auditoría:

- aprobación, rechazo y suspensión de profesionales;
- suspensión y reactivación de cuentas;
- cambios administrativos de reservas;
- reembolsos;
- configuración global, servicios y establecimientos;
- gestión de incidencias;
- consulta de Stripe Connect.

El panel muestra únicamente datos saneados: teléfonos enmascarados, identificadores Stripe enmascarados y ubicaciones RTDB autorizadas por sus reglas. No contiene claves privadas.

## Desarrollo local

Desde este directorio:

```bash
npm ci --ignore-scripts
cp .env.example .env.local
# Completar los valores de la aplicación Web registrada en Firebase Console.
npm run dev
```

`VITE_FIREBASE_API_KEY` y `VITE_FIREBASE_APP_ID` son obligatorios para iniciar Firebase Web. La API key web no es una clave privada, pero debe restringirse en Firebase/Google Cloud por API y, para Maps, por HTTP referrer. No copies secretos de Admin SDK al frontend.

## Validación y build

```bash
npm test
npm run build
npm run preview
```

El build produce `admin/dist`. No se deben sustituir colecciones vacías por datos ficticios: en producción las métricas en cero significan que Firebase no tiene registros visibles para el administrador o que debe revisarse la configuración/reglas.

## Firebase Hosting

La raíz ya contiene `firebase.json` con:

```json
{
  "hosting": {
    "public": "admin/dist",
    "rewrites": [{ "source": "**", "destination": "/index.html" }]
  }
}
```

Con una sesión Firebase autorizada y el proyecto seleccionado:

```bash
firebase login
npm --prefix admin ci --ignore-scripts
npm --prefix admin run build
firebase deploy --only hosting
```

El despliegue debe ejecutarse desde la raíz del repositorio para que Firebase utilice `.firebaserc` y publique en `gen-lang-client-0081282146`. Después del despliegue, Firebase CLI mostrará la URL real de Hosting. Esta tarea no publica automáticamente: en el entorno de desarrollo actual no hay una cuenta Firebase autorizada, por lo que todavía no existe una URL pública verificada.

## Administración de cuentas

La asignación inicial del Custom Claim `role: ADMIN` debe realizarse desde un entorno seguro de servidor mediante la función/proceso administrativo correspondiente. Nunca se debe añadir un formulario de alta de administradores al panel ni confiar únicamente en un valor enviado por el navegador.
