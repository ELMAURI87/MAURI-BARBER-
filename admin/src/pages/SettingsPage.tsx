import React, { useState } from "react";
import { Bell, FileText, Globe, Plus, Save, Scissors } from "lucide-react";
import { formatEur } from "../lib/adminAnalytics";
import {
  AdminSnapshot,
  PlatformSettingsConfig,
  ServiceCatalogItem,
  ServiceCategory,
  ServiceMode,
} from "../types/admin";

interface SettingsPageProps {
  snapshot: AdminSnapshot;
  onSaveSettings: (next: PlatformSettingsConfig) => Promise<void>;
  onUpsertService: (service: {
    serviceId: string;
    name: string;
    category: ServiceCategory;
    description: string | null;
    durationMinutes: number;
    basePriceCents: number;
    allowedModes: ServiceMode[];
    active: boolean;
  }) => Promise<void>;
}

export const SettingsPage: React.FC<SettingsPageProps> = ({
  snapshot,
  onSaveSettings,
  onUpsertService,
}) => {
  const s = snapshot.settings;

  const [citiesText, setCitiesText] = useState(s.availableCities.join(", "));
  const [zonesText, setZonesText] = useState(s.coverageZones.join(", "));
  const [operatingHours, setOperatingHours] = useState(s.operatingHours);
  const [maxRadiusKm, setMaxRadiusKm] = useState(String(s.maxRadiusKm));
  const [offerTimeoutSeconds, setOfferTimeoutSeconds] = useState(
    String(s.offerTimeoutSeconds)
  );
  const [maxDispatchAttempts, setMaxDispatchAttempts] = useState(
    String(s.maxDispatchAttempts)
  );
  const [staleSeconds, setStaleSeconds] = useState(String(s.staleLocationMaxAgeSeconds));
  const [supportEmail, setSupportEmail] = useState(s.supportEmail);
  const [cancellationPolicyText, setCancellationPolicyText] = useState(
    s.cancellationPolicyText
  );
  const [bookingPolicyText, setBookingPolicyText] = useState(s.bookingPolicyText);
  const [legalTermsText, setLegalTermsText] = useState(s.legalTermsText);
  const [privacyPolicyText, setPrivacyPolicyText] = useState(s.privacyPolicyText);
  const [notifApproved, setNotifApproved] = useState(
    s.notificationTemplates.barber_approved || ""
  );
  const [notifCancelled, setNotifCancelled] = useState(
    s.notificationTemplates.booking_cancelled || ""
  );

  // Service catalog form state
  const [serviceId, setServiceId] = useState("");
  const [serviceName, setServiceName] = useState("");
  const [serviceCategory, setServiceCategory] = useState<ServiceCategory>("HAIRCUT");
  const [serviceDuration, setServiceDuration] = useState("45");
  const [servicePriceEur, setServicePriceEur] = useState("24.00");
  const [serviceDescription, setServiceDescription] = useState("");
  const [allowHome, setAllowHome] = useState(true);
  const [allowShop, setAllowShop] = useState(true);
  const [serviceActive, setServiceActive] = useState(true);

  const [busy, setBusy] = useState(false);

  const handleSaveGlobal = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      const availableCities = citiesText
        .split(",")
        .map((c) => c.trim())
        .filter((c) => c.length >= 2);
      const coverageZones = zonesText
        .split(",")
        .map((z) => z.trim())
        .filter((z) => z.length >= 2);

      await onSaveSettings({
        ...snapshot.settings,
        availableCities,
        coverageZones,
        operatingHours: operatingHours.trim(),
        maxRadiusKm: Math.max(1, Math.min(50, parseInt(maxRadiusKm, 10) || 25)),
        offerTimeoutSeconds: Math.max(
          15,
          Math.min(300, parseInt(offerTimeoutSeconds, 10) || 45)
        ),
        maxDispatchAttempts: Math.max(
          1,
          Math.min(20, parseInt(maxDispatchAttempts, 10) || 5)
        ),
        staleLocationMaxAgeSeconds: Math.max(
          30,
          Math.min(900, parseInt(staleSeconds, 10) || 120)
        ),
        supportEmail: supportEmail.trim(),
        cancellationPolicyText: cancellationPolicyText.trim(),
        bookingPolicyText: bookingPolicyText.trim(),
        legalTermsText: legalTermsText.trim(),
        privacyPolicyText: privacyPolicyText.trim(),
        notificationTemplates: {
          ...snapshot.settings.notificationTemplates,
          barber_approved: notifApproved.trim(),
          booking_cancelled: notifCancelled.trim(),
        },
      });
    } finally {
      setBusy(false);
    }
  };

  const handleEditService = (svc: ServiceCatalogItem) => {
    setServiceId(svc.id);
    setServiceName(svc.name);
    setServiceCategory(svc.category);
    setServiceDuration(String(svc.durationMinutes));
    setServicePriceEur((svc.basePriceCents / 100).toFixed(2));
    setServiceDescription(svc.description || "");
    setAllowHome(svc.allowedModes.includes("HOME"));
    setAllowShop(svc.allowedModes.includes("SHOP"));
    setServiceActive(svc.active);
  };

  const handleSubmitService = async (e: React.FormEvent) => {
    e.preventDefault();
    const modes: ServiceMode[] = [];
    if (allowHome) modes.push("HOME");
    if (allowShop) modes.push("SHOP");
    if (modes.length === 0) modes.push("HOME");

    const cleanId =
      serviceId.trim() ||
      `svc_${serviceName
        .trim()
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, "_")
        .slice(0, 28)}`;

    setBusy(true);
    try {
      await onUpsertService({
        serviceId: cleanId,
        name: serviceName.trim(),
        category: serviceCategory,
        description: serviceDescription.trim() || null,
        durationMinutes: Math.max(5, Math.min(240, parseInt(serviceDuration, 10) || 30)),
        basePriceCents: Math.max(
          100,
          Math.min(100000, Math.round((Number(servicePriceEur) || 15) * 100))
        ),
        allowedModes: modes,
        active: serviceActive,
      });
      setServiceId("");
      setServiceName("");
      setServiceDescription("");
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      {/* Global Operations & Legal Config */}
      <form className="card" onSubmit={handleSaveGlobal}>
        <div className="card-header">
          <div>
            <h2 className="card-title">
              <Globe size={17} color="var(--gold)" />
              Parámetros operativos, cobertura y textos legales
            </h2>
            <p className="card-subtitle">
              Persistido en <span className="mono">settings/global</span> con validación de
              servidor y auditoría
            </p>
          </div>
          <button type="submit" className="btn btn-gold" disabled={busy}>
            <Save size={15} />
            {busy ? "Guardando…" : "Guardar configuración global"}
          </button>
        </div>

        <div className="grid-2" style={{ marginBottom: 16 }}>
          <div className="field">
            <label htmlFor="cfg-cities">Ciudades disponibles en España (separadas por coma)</label>
            <input
              id="cfg-cities"
              className="input"
              value={citiesText}
              onChange={(e) => setCitiesText(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-zones">Zonas de cobertura prioritarias</label>
            <input
              id="cfg-zones"
              className="input"
              value={zonesText}
              onChange={(e) => setZonesText(e.target.value)}
            />
          </div>
        </div>

        <div className="grid-3" style={{ marginBottom: 16 }}>
          <div className="field">
            <label htmlFor="cfg-hours">Horarios de servicio</label>
            <input
              id="cfg-hours"
              className="input"
              value={operatingHours}
              onChange={(e) => setOperatingHours(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-radius">Radio máximo desplazamiento (km)</label>
            <input
              id="cfg-radius"
              type="number"
              min="1"
              max="50"
              className="input"
              value={maxRadiusKm}
              onChange={(e) => setMaxRadiusKm(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-timeout">Tiempo aceptación oferta (segundos)</label>
            <input
              id="cfg-timeout"
              type="number"
              min="15"
              max="300"
              className="input"
              value={offerTimeoutSeconds}
              onChange={(e) => setOfferTimeoutSeconds(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-attempts">Máx. reintentos de despacho</label>
            <input
              id="cfg-attempts"
              type="number"
              min="1"
              max="20"
              className="input"
              value={maxDispatchAttempts}
              onChange={(e) => setMaxDispatchAttempts(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-stale">Caducidad heartbeat GPS (segundos)</label>
            <input
              id="cfg-stale"
              type="number"
              min="30"
              max="900"
              className="input"
              value={staleSeconds}
              onChange={(e) => setStaleSeconds(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-email">Email de soporte</label>
            <input
              id="cfg-email"
              type="email"
              className="input"
              value={supportEmail}
              onChange={(e) => setSupportEmail(e.target.value)}
            />
          </div>
        </div>

        <div className="divider" style={{ margin: "16px 0" }} />

        <h3 className="card-title" style={{ marginBottom: 12 }}>
          <Bell size={16} color="var(--gold)" />
          Plantillas de notificaciones push
        </h3>
        <div className="grid-2" style={{ marginBottom: 16 }}>
          <div className="field">
            <label htmlFor="cfg-notif-app">Barbero aprobado</label>
            <textarea
              id="cfg-notif-app"
              className="textarea"
              value={notifApproved}
              onChange={(e) => setNotifApproved(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-notif-can">Reserva cancelada</label>
            <textarea
              id="cfg-notif-can"
              className="textarea"
              value={notifCancelled}
              onChange={(e) => setNotifCancelled(e.target.value)}
            />
          </div>
        </div>

        <h3 className="card-title" style={{ marginBottom: 12 }}>
          <FileText size={16} color="var(--gold)" />
          Políticas de reserva, cancelación y textos legales (RGPD España)
        </h3>
        <div className="grid-2">
          <div className="field">
            <label htmlFor="cfg-cancel">Política de cancelaciones</label>
            <textarea
              id="cfg-cancel"
              className="textarea"
              value={cancellationPolicyText}
              onChange={(e) => setCancellationPolicyText(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-bookpol">Política de reservas y privacidad</label>
            <textarea
              id="cfg-bookpol"
              className="textarea"
              value={bookingPolicyText}
              onChange={(e) => setBookingPolicyText(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-legal">Términos y condiciones legales</label>
            <textarea
              id="cfg-legal"
              className="textarea"
              value={legalTermsText}
              onChange={(e) => setLegalTermsText(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cfg-privacy">Aviso de privacidad RGPD / LOPDGDD</label>
            <textarea
              id="cfg-privacy"
              className="textarea"
              value={privacyPolicyText}
              onChange={(e) => setPrivacyPolicyText(e.target.value)}
            />
          </div>
        </div>
      </form>

      {/* Services Catalog Management */}
      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">
                <Scissors size={16} color="var(--gold)" />
                Catálogo de tipos de servicio ({snapshot.services.length})
              </h2>
              <p className="card-subtitle">Haz clic en un servicio para editar su tarifa base</p>
            </div>
          </div>

          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Servicio</th>
                  <th>Categoría</th>
                  <th>Tarifa / Duración</th>
                  <th>Estado</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {snapshot.services.length === 0 ? (
                  <tr>
                    <td colSpan={5}>
                      <div className="empty-state">Aún no hay servicios en el catálogo.</div>
                    </td>
                  </tr>
                ) : (
                  snapshot.services.map((svc) => (
                    <tr key={svc.id}>
                      <td>
                        <div style={{ fontWeight: 700 }}>{svc.name}</div>
                        <div className="mono" style={{ color: "var(--text-muted)" }}>
                          {svc.id}
                        </div>
                      </td>
                      <td>
                        <span className="badge badge-muted">{svc.category}</span>
                      </td>
                      <td>
                        <strong style={{ color: "var(--gold)" }}>
                          {formatEur(svc.basePriceCents)}
                        </strong>{" "}
                        · {svc.durationMinutes} min
                      </td>
                      <td>
                        <span
                          className={`badge ${
                            svc.active ? "badge-emerald" : "badge-crimson"
                          }`}
                        >
                          {svc.active ? "Activo" : "Inactivo"}
                        </span>
                      </td>
                      <td>
                        <button
                          type="button"
                          className="btn btn-sm"
                          onClick={() => handleEditService(svc)}
                        >
                          Editar
                        </button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>

        <form className="card" onSubmit={handleSubmitService}>
          <div className="card-header">
            <h2 className="card-title">
              <Plus size={16} color="var(--gold)" />
              {serviceId ? `Editar servicio (${serviceId})` : "Crear nuevo servicio"}
            </h2>
          </div>

          <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
            <div className="field">
              <label htmlFor="svc-name">Nombre del servicio</label>
              <input
                id="svc-name"
                required
                minLength={2}
                className="input"
                placeholder="Ej: Corte Clásico + Lavado"
                value={serviceName}
                onChange={(e) => setServiceName(e.target.value)}
              />
            </div>

            <div className="grid-3">
              <div className="field">
                <label htmlFor="svc-cat">Categoría</label>
                <select
                  id="svc-cat"
                  className="select"
                  value={serviceCategory}
                  onChange={(e) => setServiceCategory(e.target.value as ServiceCategory)}
                >
                  <option value="HAIRCUT">HAIRCUT</option>
                  <option value="BEARD">BEARD</option>
                  <option value="SHAVE">SHAVE</option>
                  <option value="TREATMENT">TREATMENT</option>
                  <option value="COMBO">COMBO</option>
                </select>
              </div>
              <div className="field">
                <label htmlFor="svc-dur">Duración (min)</label>
                <input
                  id="svc-dur"
                  type="number"
                  min="5"
                  max="240"
                  required
                  className="input"
                  value={serviceDuration}
                  onChange={(e) => setServiceDuration(e.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="svc-price">Precio base (€)</label>
                <input
                  id="svc-price"
                  type="number"
                  step="0.50"
                  min="1"
                  max="1000"
                  required
                  className="input"
                  value={servicePriceEur}
                  onChange={(e) => setServicePriceEur(e.target.value)}
                />
              </div>
            </div>

            <div className="field">
              <label htmlFor="svc-desc">Descripción</label>
              <textarea
                id="svc-desc"
                className="textarea"
                placeholder="Detalles del servicio visibles en la app cliente y pro…"
                value={serviceDescription}
                onChange={(e) => setServiceDescription(e.target.value)}
              />
            </div>

            <div style={{ display: "flex", gap: 16, flexWrap: "wrap", fontSize: 13 }}>
              <label style={{ display: "flex", alignItems: "center", gap: 6 }}>
                <input
                  type="checkbox"
                  checked={allowHome}
                  onChange={(e) => setAllowHome(e.target.checked)}
                />
                A domicilio
              </label>
              <label style={{ display: "flex", alignItems: "center", gap: 6 }}>
                <input
                  type="checkbox"
                  checked={allowShop}
                  onChange={(e) => setAllowShop(e.target.checked)}
                />
                En local
              </label>
              <label style={{ display: "flex", alignItems: "center", gap: 6 }}>
                <input
                  type="checkbox"
                  checked={serviceActive}
                  onChange={(e) => setServiceActive(e.target.checked)}
                />
                Activo en catálogo
              </label>
            </div>

            <div style={{ display: "flex", gap: 8, justifyContent: "flex-end" }}>
              {serviceId && (
                <button
                  type="button"
                  className="btn"
                  onClick={() => {
                    setServiceId("");
                    setServiceName("");
                    setServiceDescription("");
                  }}
                >
                  Limpiar
                </button>
              )}
              <button type="submit" className="btn btn-gold" disabled={busy}>
                <Save size={14} />
                {serviceId ? "Actualizar servicio" : "Añadir al catálogo"}
              </button>
            </div>
          </div>
        </form>
      </div>
    </>
  );
};
