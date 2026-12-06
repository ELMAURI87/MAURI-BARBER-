# Cambios de MAURI BARBER Cliente

Rama: `feature/cliente-production-readiness`

## Cambios implementados

- Se dejó el acceso del Cliente exclusivamente en Firebase Phone Auth: se eliminaron el auto-login, botones y fallback de Google de la pantalla de autenticación y del gestor de sesión.
- La reserva conserva el barbero elegido desde el perfil o la barbería y envía `preferredBarberId` al callable `createBooking`.
- El backend guarda esa preferencia y el matching solo la utiliza si el profesional supera las comprobaciones autoritativas de aprobación, disponibilidad, radio, servicios y conflictos de agenda; si no es elegible, no se fuerza la asignación.
- Se evitó confirmar una reserva HOME con coordenadas predeterminadas: la pantalla exige ubicación explícita seleccionada por dirección/GPS/mapa.
- Al cerrar sesión se elimina del documento del usuario el token FCM actual antes de cerrar Firebase Auth, sin impedir el cierre si FCM no está disponible.
- La eliminación RGPD purga también las subcolecciones `favorites` y `saved_addresses`, que no desaparecen al borrar solo el documento padre.
- Se actualizó la prueba UI para verificar que el botón Google no existe.

## Validación ejecutada

En `/home/ubuntu/work/MAURI-BARBER-/functions`:

```text
npm ci --ignore-scripts       OK
npm run build                 OK
npm test                      OK — 12/12
```

En `/home/ubuntu/work/MAURI-BARBER-`:

```text
git diff --check              OK
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon  BLOQUEADO
```

El último comando no llegó a compilar: inicialmente faltaba `javac`; se instaló OpenJDK 21 completo. Después Gradle informó que no existe Android SDK (`ANDROID_HOME` vacío y sin `local.properties`). No se generó APK debug/release. Tampoco se descargó ni inventó `app/google-services.json`; el registro Android de Firebase y sus SHA siguen requiriendo acceso autorizado.

## Pendientes

- Proporcionar o habilitar acceso autorizado para obtener el `google-services.json` del proyecto Firebase existente `gen-lang-client-0081282146`, si se necesita una build funcional conectada.
- Ejecutar la compilación Android debug/release, pruebas y revisión de APK en un entorno con Android SDK compatible.
- Completar el flujo de tarjeta en UI con el SDK de Stripe y confirmación server-authoritative; en esta iteración la pantalla sigue ofreciendo efectivo, sin simular tarjeta.
- Revisar reglas y despliegues únicamente después de autorización explícita; no se ejecutó ningún despliegue.
