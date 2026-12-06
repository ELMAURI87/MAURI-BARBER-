import React, { useEffect, useState } from "react";
import {
  getRedirectResult,
  GoogleAuthProvider,
  signInWithEmailAndPassword,
  signInWithPopup,
  signInWithRedirect,
} from "firebase/auth";
import {
  AlertTriangle,
  Lock,
  LogIn,
  ShieldAlert,
  ShieldCheck,
} from "lucide-react";
import {
  FirebaseServices,
  SHARED_FIRESTORE_DATABASE_ID,
  SHARED_PROJECT_ID,
} from "../lib/firebase";

interface AdminAuthGateProps {
  firebaseServices: FirebaseServices | null;
  verifying: boolean;
  deniedMessage: string | null;
  onSignOutDenied: () => void;
}

/**
 * Exclusive administrator authentication screen.
 * SECURITY: Public signup / admin self-registration is strictly prohibited and omitted.
 * Access requires Firebase Auth custom claim `role == "ADMIN"` verified on the backend.
 */
export const AdminAuthGate: React.FC<AdminAuthGateProps> = ({
  firebaseServices,
  verifying,
  deniedMessage,
  onSignOutDenied,
}) => {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);

  useEffect(() => {
    if (!firebaseServices) return;
    getRedirectResult(firebaseServices.auth).catch((err) => {
      if (err instanceof Error && err.message) {
        setAuthError(err.message);
      }
    });
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      if (
        params.get("autoGoogleRedirect") === "1" &&
        window.location.hostname === `${SHARED_PROJECT_ID}.firebaseapp.com`
      ) {
        params.delete("autoGoogleRedirect");
        const cleanUrl = `${window.location.pathname}${params.toString() ? `?${params.toString()}` : ""}`;
        window.history.replaceState({}, "", cleanUrl);
        const provider = new GoogleAuthProvider();
        provider.setCustomParameters({ prompt: "select_account" });
        signInWithRedirect(firebaseServices.auth, provider).catch((err) => {
          if (err instanceof Error && err.message) {
            setAuthError(err.message);
          }
        });
      }
    }
  }, [firebaseServices]);

  const startSameOriginGoogleRedirect = async () => {
    if (!firebaseServices) return;
    if (
      typeof window !== "undefined" &&
      window.location.hostname === `${SHARED_PROJECT_ID}.web.app`
    ) {
      window.location.assign(
        `https://${SHARED_PROJECT_ID}.firebaseapp.com/?autoGoogleRedirect=1`
      );
      return;
    }
    const provider = new GoogleAuthProvider();
    provider.setCustomParameters({ prompt: "select_account" });
    await signInWithRedirect(firebaseServices.auth, provider);
  };

  const handleGoogleLogin = async () => {
    if (!firebaseServices) return;
    setAuthError(null);
    setSubmitting(true);
    try {
      const provider = new GoogleAuthProvider();
      provider.setCustomParameters({ prompt: "select_account" });
      await signInWithPopup(firebaseServices.auth, provider);
    } catch (err) {
      const code = (err as { code?: string })?.code ?? "";
      if (
        code === "auth/popup-blocked" ||
        code === "auth/operation-not-supported-in-this-environment"
      ) {
        try {
          await startSameOriginGoogleRedirect();
          return;
        } catch (redirErr) {
          setAuthError(
            redirErr instanceof Error
              ? redirErr.message
              : "No se pudo completar el acceso con Google."
          );
          return;
        }
      }
      setAuthError(
        code === "auth/popup-closed-by-user"
          ? "La ventana de Google se cerró antes de completar el inicio de sesión. Vuelve a intentarlo o usa el acceso por redirección."
          : err instanceof Error
            ? err.message
            : "No se pudo completar el acceso con Google."
      );
    } finally {
      setSubmitting(false);
    }
  };

  const handleGoogleRedirectLogin = async () => {
    if (!firebaseServices) return;
    setAuthError(null);
    setSubmitting(true);
    try {
      await startSameOriginGoogleRedirect();
    } catch (err) {
      setAuthError(
        err instanceof Error ? err.message : "No se pudo redirigir al inicio de sesión de Google."
      );
      setSubmitting(false);
    }
  };

  const handleEmailLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!firebaseServices) return;
    setAuthError(null);
    setSubmitting(true);
    try {
      await signInWithEmailAndPassword(firebaseServices.auth, email.trim(), password);
    } catch {
      setAuthError(
        "Credenciales inválidas o proveedor correo/contraseña no habilitado en Firebase Auth."
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-screen">
      <div className="auth-card">
        <div style={{ display: "flex", alignItems: "center", gap: 14 }}>
          <div className="brand-emblem" style={{ width: 48, height: 48, fontSize: 18 }}>
            MB
          </div>
          <div>
            <div className="brand-title" style={{ fontSize: 18 }}>
              MAURI BARBER ADMIN
            </div>
            <div className="brand-sub">Acceso exclusivo · España (EUR)</div>
          </div>
        </div>

        <p style={{ margin: 0, fontSize: 13.5, color: "var(--text-secondary)", lineHeight: 1.55 }}>
          Panel privado conectado al backend compartido{" "}
          <span className="mono" style={{ color: "var(--gold)" }}>
            {SHARED_PROJECT_ID}
          </span>
          . El registro público de administradores está bloqueado; el rol{" "}
          <span className="mono">ADMIN</span> se valida en servidor mediante Custom Claims.
        </p>

        {deniedMessage && (
          <div
            style={{
              background: "var(--crimson-bg)",
              border: "1px solid rgba(239,68,68,0.45)",
              borderRadius: 12,
              padding: 14,
              display: "flex",
              flexDirection: "column",
              gap: 10,
            }}
          >
            <div style={{ display: "flex", alignItems: "center", gap: 8, color: "#fca5a5", fontWeight: 700, fontSize: 13 }}>
              <ShieldAlert size={18} />
              Acceso denegado
            </div>
            <div style={{ fontSize: 12.5, color: "#fecaca", lineHeight: 1.5 }}>
              {deniedMessage}
            </div>
            <button type="button" className="btn btn-crimson btn-sm" onClick={onSignOutDenied}>
              Cerrar sesión e intentar con cuenta autorizada
            </button>
          </div>
        )}

        {!firebaseServices ? (
          <div
            style={{
              background: "var(--amber-bg)",
              border: "1px solid rgba(245,158,11,0.4)",
              borderRadius: 12,
              padding: 14,
              display: "flex",
              flexDirection: "column",
              gap: 8,
            }}
          >
            <div style={{ display: "flex", alignItems: "center", gap: 8, color: "#fcd34d", fontWeight: 700, fontSize: 13 }}>
              <AlertTriangle size={17} />
              Variables web de Firebase pendientes
            </div>
            <div style={{ fontSize: 12.5, color: "#fde68a", lineHeight: 1.55 }}>
              Copia <span className="mono">admin/.env.example</span> a{" "}
              <span className="mono">admin/.env.local</span> y añade{" "}
              <span className="mono">VITE_FIREBASE_API_KEY</span> y{" "}
              <span className="mono">VITE_FIREBASE_APP_ID</span> de tu App Web en Firebase
              Console (BD:{" "}
              <span className="mono">{SHARED_FIRESTORE_DATABASE_ID.slice(0, 26)}…</span>).
            </div>
          </div>
        ) : verifying ? (
          <div
            style={{
              padding: 20,
              textAlign: "center",
              background: "var(--bg-slate)",
              borderRadius: 12,
              border: "1px solid var(--border-gold)",
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              gap: 10,
            }}
          >
            <ShieldCheck size={28} color="var(--gold)" />
            <div style={{ fontSize: 14, fontWeight: 700 }}>
              Verificando privilegios ADMIN en el servidor…
            </div>
            <div style={{ fontSize: 12, color: "var(--text-muted)" }}>
              Comprobando Custom Claims y membresía administrativa
            </div>
          </div>
        ) : (
          <>
            <button
              type="button"
              className="btn btn-gold"
              style={{ width: "100%", padding: "12px 16px" }}
              onClick={handleGoogleLogin}
              disabled={submitting}
            >
              <LogIn size={17} />
              Iniciar sesión con Google (Administrador)
            </button>
            <button
              type="button"
              className="btn"
              style={{ width: "100%", padding: "10px 14px", fontSize: 12.5 }}
              onClick={handleGoogleRedirectLogin}
              disabled={submitting}
            >
              Acceder con Google sin ventana emergente (recomendado en móvil)
            </button>

            <div
              style={{
                display: "flex",
                alignItems: "center",
                gap: 10,
                color: "var(--text-muted)",
                fontSize: 11.5,
              }}
            >
              <div className="divider" />
              <span>o correo corporativo</span>
              <div className="divider" />
            </div>

            <form onSubmit={handleEmailLogin} style={{ display: "flex", flexDirection: "column", gap: 12 }}>
              <div className="field">
                <label htmlFor="admin-email">Correo de administrador</label>
                <input
                  id="admin-email"
                  type="email"
                  required
                  className="input"
                  placeholder="admin@mauribarber.es"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  autoComplete="username"
                />
              </div>
              <div className="field">
                <label htmlFor="admin-pass">Contraseña</label>
                <input
                  id="admin-pass"
                  type="password"
                  required
                  className="input"
                  placeholder="••••••••••••"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete="current-password"
                />
              </div>
              {authError && (
                <div style={{ fontSize: 12.5, color: "#fca5a5" }}>{authError}</div>
              )}
              <button
                type="submit"
                className="btn"
                style={{ width: "100%", padding: "11px 16px" }}
                disabled={submitting}
              >
                <Lock size={15} />
                {submitting ? "Autenticando…" : "Acceder al panel"}
              </button>
            </form>
          </>
        )}

      </div>
    </div>
  );
};
