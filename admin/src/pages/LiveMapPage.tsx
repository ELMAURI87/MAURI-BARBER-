import React, { useEffect, useMemo, useRef, useState } from "react";
import { MapPin, Radio, ShieldCheck, Store } from "lucide-react";
import {
  ACTIVE_BOOKING_STATUSES,
  bookingStatusLabel,
  computeDashboardMetrics,
  formatDateTimeEs,
} from "../lib/adminAnalytics";
import { AdminSnapshot } from "../types/admin";

interface LiveMapPageProps {
  snapshot: AdminSnapshot;
}

type MapFilterMode = "ALL" | "AVAILABLE" | "IN_SERVICE" | "SHOPS" | "ACTIVE_BOOKINGS";

interface MapMarkerItem {
  id: string;
  kind: "AVAILABLE" | "IN_SERVICE" | "SHOP" | "ACTIVE_BOOKING";
  label: string;
  subtitle: string;
  city: string;
  lat: number;
  lng: number;
  updatedAtMs?: number;
}

const SPAIN_MAJOR_CITIES = [
  { name: "Madrid", lat: 40.4168, lng: -3.7038 },
  { name: "Barcelona", lat: 41.3874, lng: 2.1686 },
  { name: "Valencia", lat: 39.4699, lng: -0.3763 },
  { name: "Sevilla", lat: 37.3891, lng: -5.9845 },
  { name: "Bilbao", lat: 43.263, lng: -2.935 },
  { name: "Málaga", lat: 36.7213, lng: -4.4214 },
  { name: "Zaragoza", lat: 41.6488, lng: -0.8891 },
  { name: "Palma", lat: 39.5696, lng: 2.6502 },
];

/**
 * Projects mainland Spain + Balearic coordinates onto a crisp 660x440 SVG viewport.
 * Canary Islands coordinates (< 31°N) are projected cleanly into the bottom-left inset.
 */
function projectSpainCoord(lat: number, lng: number): { x: number; y: number } {
  if (lat < 31.5 && lng < -12) {
    // Canary Islands inset box: x in [24..160], y in [348..422]
    const x = 24 + ((lng - -18.5) / (-13.2 - -18.5)) * 136;
    const y = 422 - ((lat - 27.5) / (29.6 - 27.5)) * 74;
    return {
      x: Math.max(28, Math.min(156, x)),
      y: Math.max(352, Math.min(418, y)),
    };
  }
  // Peninsula + Balearics: lng [-9.8 .. 4.6], lat [35.6 .. 44.2]
  const x = 42 + ((lng - -9.8) / (4.6 - -9.8)) * 580;
  const y = 410 - ((lat - 35.6) / (44.2 - 35.6)) * 372;
  return {
    x: Math.max(24, Math.min(636, x)),
    y: Math.max(24, Math.min(416, y)),
  };
}

const MARKER_COLOR: Record<MapMarkerItem["kind"], string> = {
  AVAILABLE: "#10b981",
  IN_SERVICE: "#d4af37",
  SHOP: "#c87d4b",
  ACTIVE_BOOKING: "#38bdf8",
};

const MARKER_LABEL: Record<MapMarkerItem["kind"], string> = {
  AVAILABLE: "Barbero disponible",
  IN_SERVICE: "Barbero en servicio",
  SHOP: "Establecimiento",
  ACTIVE_BOOKING: "Reserva activa (zona aprox.)",
};

declare global {
  interface Window {
    google?: {
      maps?: {
        Map: new (el: HTMLElement, opts: Record<string, unknown>) => unknown;
        Marker: new (opts: Record<string, unknown>) => {
          setMap: (m: unknown) => void;
          addListener: (evt: string, cb: () => void) => void;
        };
        SymbolPath: { CIRCLE: unknown };
      };
    };
  }
}

export const LiveMapPage: React.FC<LiveMapPageProps> = ({ snapshot }) => {
  const [cityFilter, setCityFilter] = useState("ALL");
  const [modeFilter, setModeFilter] = useState<MapFilterMode>("ALL");
  const [selectedMarker, setSelectedMarker] = useState<MapMarkerItem | null>(null);
  const [googleMapReady, setGoogleMapReady] = useState(false);

  const googleMapContainerRef = useRef<HTMLDivElement | null>(null);
  const googleMapInstanceRef = useRef<unknown>(null);
  const googleMarkersRef = useRef<Array<{ setMap: (m: unknown) => void }>>([]);

  const mapsApiKey = (import.meta.env.VITE_GOOGLE_MAPS_API_KEY || "").trim();
  const hasGoogleMapsKey = mapsApiKey.length > 12;

  const metrics = useMemo(() => computeDashboardMetrics(snapshot), [snapshot]);

  const allMarkers = useMemo<MapMarkerItem[]>(() => {
    const list: MapMarkerItem[] = [];
    const barberById = new Map(snapshot.barbers.map((b) => [b.id, b]));

    // Live RTDB barber locations (fallback to approved online barber base coords)
    const seenBarbers = new Set<string>();
    for (const loc of Object.values(snapshot.liveLocations)) {
      if (!loc.online) continue;
      const profile = barberById.get(loc.barberId);
      seenBarbers.add(loc.barberId);
      const inService = Boolean(loc.activeBookingId || !loc.available);
      list.push({
        id: `barber_${loc.barberId}`,
        kind: inService ? "IN_SERVICE" : "AVAILABLE",
        label: profile?.displayName || `Barbero ${loc.barberId.slice(0, 6)}`,
        subtitle: inService
          ? `En servicio activo (${loc.activeBookingId || "ocupado"})`
          : `Disponible · Radio ${profile?.maxRadiusKm ?? 10} km`,
        city: profile?.city || "España",
        lat: loc.lat,
        lng: loc.lng,
        updatedAtMs: loc.updatedAtMs,
      });
    }

    for (const barber of snapshot.barbers) {
      if (
        barber.online &&
        !seenBarbers.has(barber.id) &&
        barber.baseLat !== null &&
        barber.baseLng !== null
      ) {
        list.push({
          id: `barber_${barber.id}`,
          kind: barber.activeBookingId ? "IN_SERVICE" : "AVAILABLE",
          label: barber.displayName,
          subtitle: barber.activeBookingId ? "En servicio" : "Disponible",
          city: barber.city || "España",
          lat: barber.baseLat,
          lng: barber.baseLng,
          updatedAtMs: barber.updatedAtMs,
        });
      }
    }

    // Verified establishments
    for (const shop of snapshot.shops) {
      if (!shop.active) continue;
      list.push({
        id: `shop_${shop.id}`,
        kind: "SHOP",
        label: shop.name,
        subtitle: `${shop.address} (${shop.postalCode})`,
        city: shop.city,
        lat: shop.latitude,
        lng: shop.longitude,
      });
    }

    // Active bookings (strictly approximate coords — exact street address stays private!)
    for (const bk of snapshot.bookings) {
      if (
        !ACTIVE_BOOKING_STATUSES.has(bk.status) ||
        bk.approximateLat === null ||
        bk.approximateLng === null
      ) {
        continue;
      }
      list.push({
        id: `booking_${bk.id}`,
        kind: "ACTIVE_BOOKING",
        label: `Reserva ${bk.id.slice(0, 10)}`,
        subtitle: `${bookingStatusLabel(bk.status)} · ${bk.publicAreaLabel}`,
        city: bk.city || "España",
        lat: bk.approximateLat,
        lng: bk.approximateLng,
        updatedAtMs: bk.updatedAtMs,
      });
    }

    return list;
  }, [snapshot]);

  const cities = useMemo(() => {
    const set = new Set<string>();
    for (const m of allMarkers) {
      if (m.city) set.add(m.city);
    }
    return Array.from(set).sort();
  }, [allMarkers]);

  const filteredMarkers = useMemo(() => {
    return allMarkers.filter((m) => {
      if (cityFilter !== "ALL" && m.city !== cityFilter) return false;
      if (modeFilter === "AVAILABLE" && m.kind !== "AVAILABLE") return false;
      if (modeFilter === "IN_SERVICE" && m.kind !== "IN_SERVICE") return false;
      if (modeFilter === "SHOPS" && m.kind !== "SHOP") return false;
      if (modeFilter === "ACTIVE_BOOKINGS" && m.kind !== "ACTIVE_BOOKING") return false;
      return true;
    });
  }, [allMarkers, cityFilter, modeFilter]);

  // Optional Google Maps JS loader when VITE_GOOGLE_MAPS_API_KEY is configured
  useEffect(() => {
    if (!hasGoogleMapsKey) return;
    if (window.google?.maps) {
      setGoogleMapReady(true);
      return;
    }
    const existing = document.getElementById("google-maps-js");
    if (existing) return;
    const script = document.createElement("script");
    script.id = "google-maps-js";
    script.src = `https://maps.googleapis.com/maps/api/js?key=${encodeURIComponent(
      mapsApiKey
    )}&language=es&region=ES`;
    script.async = true;
    script.onload = () => setGoogleMapReady(true);
    document.head.appendChild(script);
  }, [hasGoogleMapsKey, mapsApiKey]);

  useEffect(() => {
    if (!googleMapReady || !googleMapContainerRef.current || !window.google?.maps) {
      return;
    }
    const gmaps = window.google.maps;
    if (!googleMapInstanceRef.current) {
      googleMapInstanceRef.current = new gmaps.Map(googleMapContainerRef.current, {
        center: { lat: 40.2, lng: -3.7 },
        zoom: 6,
        disableDefaultUI: false,
        styles: [
          { elementType: "geometry", stylers: [{ color: "#121723" }] },
          { elementType: "labels.text.fill", stylers: [{ color: "#94a3b8" }] },
          { elementType: "labels.text.stroke", stylers: [{ color: "#090b10" }] },
          {
            featureType: "water",
            elementType: "geometry",
            stylers: [{ color: "#080c14" }],
          },
          {
            featureType: "road",
            elementType: "geometry",
            stylers: [{ color: "#222b3d" }],
          },
        ],
      });
    }

    for (const mk of googleMarkersRef.current) {
      mk.setMap(null);
    }
    googleMarkersRef.current = filteredMarkers.map((item) => {
      const marker = new gmaps.Marker({
        position: { lat: item.lat, lng: item.lng },
        map: googleMapInstanceRef.current,
        title: item.label,
        icon: {
          path: gmaps.SymbolPath.CIRCLE,
          scale: 8,
          fillColor: MARKER_COLOR[item.kind],
          fillOpacity: 1,
          strokeColor: "#090b10",
          strokeWeight: 2,
        },
      });
      marker.addListener("click", () => setSelectedMarker(item));
      return marker;
    });
  }, [googleMapReady, filteredMarkers]);

  return (
    <>
      <div className="card" style={{ padding: 14 }}>
        <div className="toolbar">
          <div className="filter-group">
            {(
              [
                ["ALL", "Todos"],
                ["AVAILABLE", "Disponibles"],
                ["IN_SERVICE", "En servicio"],
                ["SHOPS", "Locales"],
                ["ACTIVE_BOOKINGS", "Reservas activas"],
              ] as const
            ).map(([key, label]) => (
              <button
                key={key}
                type="button"
                className={`chip ${modeFilter === key ? "active" : ""}`}
                onClick={() => setModeFilter(key)}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="filter-group">
            <select
              className="select"
              aria-label="Filtrar mapa por ciudad"
              value={cityFilter}
              onChange={(e) => setCityFilter(e.target.value)}
            >
              <option value="ALL">Toda España</option>
              {cities.map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </select>
          </div>
        </div>
      </div>

      <div className="grid-map">
        {/* Interactive Map Card */}
        <div className="card" style={{ padding: 16 }}>
          <div className="card-header" style={{ marginBottom: 12 }}>
            <div>
              <h2 className="card-title">
                <Radio size={17} color="var(--emerald)" />
                Mapa operativo de España ({filteredMarkers.length} puntos activos)
              </h2>
              <p className="card-subtitle">
                {googleMapReady
                  ? "Google Maps en vivo · Coordenadas en tiempo real desde RTDB y Firestore"
                  : "Cartografía vectorial interactiva de España · Activa VITE_GOOGLE_MAPS_API_KEY para Google Maps"}
              </p>
            </div>
            <span className="badge badge-gold">
              <ShieldCheck size={13} /> Privacidad RGPD activa
            </span>
          </div>

          {googleMapReady ? (
            <div
              ref={googleMapContainerRef}
              style={{
                width: "100%",
                height: 460,
                borderRadius: 12,
                overflow: "hidden",
                border: "1px solid var(--border-subtle)",
              }}
            />
          ) : (
            <div
              style={{
                width: "100%",
                background:
                  "radial-gradient(circle at 50% 45%, #162033 0%, #0b0f18 100%)",
                borderRadius: 12,
                border: "1px solid var(--border-subtle)",
                overflow: "hidden",
              }}
            >
              <svg
                viewBox="0 0 660 440"
                style={{ width: "100%", height: "auto", display: "block" }}
                role="img"
                aria-label="Mapa operativo interactivo de España"
              >
                {/* Stylized Iberian Peninsula + Balearics silhouette */}
                <path
                  d="M115,82 L215,62 L335,66 L445,86 L525,112 L538,148 L495,198 L466,248 L442,306 L385,356 L310,384 L235,382 L175,358 L142,324 L118,274 L105,204 L95,134 Z"
                  fill="#192336"
                  stroke="rgba(212,175,55,0.38)"
                  strokeWidth="1.6"
                />
                {/* Balearic Islands */}
                <ellipse
                  cx="562"
                  cy="218"
                  rx="16"
                  ry="9"
                  fill="#192336"
                  stroke="rgba(212,175,55,0.35)"
                />
                <circle
                  cx="530"
                  cy="235"
                  r="5"
                  fill="#192336"
                  stroke="rgba(212,175,55,0.35)"
                />
                {/* Canary Islands inset */}
                <rect
                  x="20"
                  y="344"
                  width="144"
                  height="80"
                  rx="10"
                  fill="rgba(9,11,16,0.75)"
                  stroke="rgba(212,175,55,0.28)"
                  strokeDasharray="4 4"
                />
                <text x="30" y="361" fill="#6c768c" fontSize="10" fontWeight="700">
                  ISLAS CANARIAS
                </text>
                <circle cx="72" cy="390" r="6" fill="#22304a" />
                <circle cx="96" cy="396" r="7" fill="#22304a" />
                <circle cx="128" cy="384" r="5" fill="#22304a" />

                {/* Reference Cities */}
                {SPAIN_MAJOR_CITIES.map((city) => {
                  const pt = projectSpainCoord(city.lat, city.lng);
                  return (
                    <g key={city.name}>
                      <circle cx={pt.x} cy={pt.y} r="2.5" fill="rgba(255,255,255,0.28)" />
                      <text
                        x={pt.x + 6}
                        y={pt.y + 3}
                        fill="#7e8aa3"
                        fontSize="10"
                        fontWeight="600"
                      >
                        {city.name}
                      </text>
                    </g>
                  );
                })}

                {/* Live Operational Markers */}
                {filteredMarkers.map((item) => {
                  const pt = projectSpainCoord(item.lat, item.lng);
                  const color = MARKER_COLOR[item.kind];
                  const isSelected = selectedMarker?.id === item.id;
                  return (
                    <g
                      key={item.id}
                      style={{ cursor: "pointer" }}
                      onClick={() => setSelectedMarker(item)}
                    >
                      <title>{`${item.label} — ${item.subtitle}`}</title>
                      <circle
                        cx={pt.x}
                        cy={pt.y}
                        r={isSelected ? 15 : 11}
                        fill={color}
                        opacity="0.22"
                      />
                      <circle
                        cx={pt.x}
                        cy={pt.y}
                        r={isSelected ? 7.5 : 5.5}
                        fill={color}
                        stroke="#090b10"
                        strokeWidth="2"
                      />
                    </g>
                  );
                })}
              </svg>
            </div>
          )}

          {/* Legend */}
          <div
            style={{
              display: "flex",
              gap: 16,
              flexWrap: "wrap",
              marginTop: 12,
              fontSize: 12,
              color: "var(--text-secondary)",
            }}
          >
            {(
              [
                ["AVAILABLE", "Barberos disponibles"],
                ["IN_SERVICE", "En servicio"],
                ["SHOP", "Establecimientos"],
                ["ACTIVE_BOOKING", "Reservas activas (zona aprox.)"],
              ] as const
            ).map(([k, label]) => (
              <span key={k} style={{ display: "inline-flex", alignItems: "center", gap: 6 }}>
                <span
                  style={{
                    width: 10,
                    height: 10,
                    borderRadius: 99,
                    background: MARKER_COLOR[k],
                  }}
                />
                {label}
              </span>
            ))}
          </div>
        </div>

        {/* Right Side Panel: Selected Pin + Top Cities */}
        <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
          <div className="card card-gold" style={{ padding: 16 }}>
            <h3 className="card-title" style={{ marginBottom: 10 }}>
              <MapPin size={16} color="var(--gold)" />
              Detalle del marcador
            </h3>
            {selectedMarker ? (
              <div style={{ display: "flex", flexDirection: "column", gap: 8, fontSize: 13 }}>
                <span
                  className="badge badge-gold"
                  style={{ alignSelf: "flex-start" }}
                >
                  {MARKER_LABEL[selectedMarker.kind]}
                </span>
                <div style={{ fontWeight: 700, fontSize: 15 }}>
                  {selectedMarker.label}
                </div>
                <div style={{ color: "var(--text-secondary)" }}>
                  {selectedMarker.subtitle}
                </div>
                <div className="mono" style={{ color: "var(--text-muted)" }}>
                  {selectedMarker.city} · {selectedMarker.lat.toFixed(4)},{" "}
                  {selectedMarker.lng.toFixed(4)}
                </div>
                {selectedMarker.updatedAtMs && (
                  <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>
                    Última señal: {formatDateTimeEs(selectedMarker.updatedAtMs)}
                  </div>
                )}
              </div>
            ) : (
              <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                Selecciona cualquier punto del mapa para inspeccionar su estado y
                ubicación en España.
              </div>
            )}
          </div>

          <div className="card" style={{ padding: 16 }}>
            <h3 className="card-title" style={{ marginBottom: 12 }}>
              <Store size={16} color="var(--gold)" />
              Ciudades con mayor actividad
            </h3>
            {metrics.cityDistribution.length === 0 ? (
              <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>
                Sin actividad geográfica todavía.
              </div>
            ) : (
              <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                {metrics.cityDistribution.slice(0, 6).map((c) => (
                  <div
                    key={c.city}
                    style={{
                      display: "flex",
                      justifyContent: "space-between",
                      alignItems: "center",
                      padding: "8px 10px",
                      borderRadius: 8,
                      background: "var(--bg-slate)",
                      fontSize: 12.5,
                    }}
                  >
                    <strong>{c.city}</strong>
                    <span style={{ color: "var(--text-secondary)" }}>
                      {c.barbers} barb. · {c.bookings} res.
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </>
  );
};
