import { getGoogleRoutesApiKey } from "../config/firebase";

export interface RouteMetrics {
  distanceKm: number;
  etaMinutes: number;
  source: "google_routes" | "geodesic_fallback";
}

interface GoogleComputeRoutesResponse {
  routes?: Array<{
    distanceMeters?: number;
    duration?: string;
  }>;
}

/**
 * Calls Google Maps Platform Routes API v2 (`directions/v2:computeRoutes`)
 * to obtain real-time driving distance and ETA in Spain.
 * Falls back cleanly to pre-computed geodesic metrics if the API key is not yet
 * configured or if the external service times out.
 */
export async function computeRealRouteMetrics(
  origin: { lat: number; lng: number },
  destination: { lat: number; lng: number },
  fallback: { distanceKm: number; etaMinutes: number }
): Promise<RouteMetrics> {
  const apiKey = getGoogleRoutesApiKey();
  if (!apiKey) {
    return {
      distanceKm: fallback.distanceKm,
      etaMinutes: fallback.etaMinutes,
      source: "geodesic_fallback",
    };
  }

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 3500);

  try {
    const response = await fetch(
      "https://routes.googleapis.com/directions/v2:computeRoutes",
      {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-Goog-Api-Key": apiKey,
          "X-Goog-FieldMask": "routes.duration,routes.distanceMeters",
        },
        body: JSON.stringify({
          origin: {
            location: {
              latLng: { latitude: origin.lat, longitude: origin.lng },
            },
          },
          destination: {
            location: {
              latLng: { latitude: destination.lat, longitude: destination.lng },
            },
          },
          travelMode: "DRIVE",
          routingPreference: "TRAFFIC_AWARE",
          regionCode: "ES",
        }),
        signal: controller.signal,
      }
    );

    if (!response.ok) {
      return {
        distanceKm: fallback.distanceKm,
        etaMinutes: fallback.etaMinutes,
        source: "geodesic_fallback",
      };
    }

    const payload = (await response.json()) as GoogleComputeRoutesResponse;
    const route = payload.routes?.[0];
    if (!route || typeof route.distanceMeters !== "number" || !route.duration) {
      return {
        distanceKm: fallback.distanceKm,
        etaMinutes: fallback.etaMinutes,
        source: "geodesic_fallback",
      };
    }

    const durationSeconds = parseInt(route.duration.replace("s", ""), 10);
    if (!Number.isFinite(durationSeconds)) {
      return {
        distanceKm: fallback.distanceKm,
        etaMinutes: fallback.etaMinutes,
        source: "geodesic_fallback",
      };
    }

    return {
      distanceKm: Number((route.distanceMeters / 1000).toFixed(2)),
      etaMinutes: Math.max(1, Math.ceil(durationSeconds / 60)),
      source: "google_routes",
    };
  } catch {
    return {
      distanceKm: fallback.distanceKm,
      etaMinutes: fallback.etaMinutes,
      source: "geodesic_fallback",
    };
  } finally {
    clearTimeout(timeout);
  }
}
