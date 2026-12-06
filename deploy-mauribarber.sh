#!/usr/bin/env bash
set -euo pipefail

PROJECT_ID="gen-lang-client-0081282146"

echo "============================================================"
echo "  MAURI BARBER — Despliegue completo en Firebase ($PROJECT_ID)"
echo "============================================================"

if ! command -v firebase >/dev/null 2>&1; then
  echo "Instalando firebase-tools..."
  npm install -g firebase-tools
fi

echo "1/5 Iniciando sesión y seleccionando proyecto..."
firebase login --no-localhost || true
firebase use "$PROJECT_ID"

echo "2/5 Configurando secretos en Cloud Secret Manager..."
echo "   -> Para pagos SOLO EN EFECTIVO, deja vacío y pulsa ENTER en los secretos de Stripe."
read -r -p "GOOGLE_ROUTES_API_KEY (pega tu clave de Google Maps/Routes o ENTER para omitir): " ROUTES_KEY
if [[ -n "${ROUTES_KEY}" ]]; then
  printf "%s" "$ROUTES_KEY" | firebase functions:secrets:set GOOGLE_ROUTES_API_KEY --data-file=- --project "$PROJECT_ID"
else
  printf "DISABLED" | firebase functions:secrets:set GOOGLE_ROUTES_API_KEY --data-file=- --project "$PROJECT_ID"
fi

read -r -p "STRIPE_SECRET_KEY (opcional; ENTER para modo solo efectivo): " STRIPE_SK
if [[ -n "${STRIPE_SK}" ]]; then
  printf "%s" "$STRIPE_SK" | firebase functions:secrets:set STRIPE_SECRET_KEY --data-file=- --project "$PROJECT_ID"
else
  printf "DISABLED" | firebase functions:secrets:set STRIPE_SECRET_KEY --data-file=- --project "$PROJECT_ID"
fi

read -r -p "STRIPE_WEBHOOK_SECRET (opcional; ENTER para modo solo efectivo): " STRIPE_WH
if [[ -n "${STRIPE_WH}" ]]; then
  printf "%s" "$STRIPE_WH" | firebase functions:secrets:set STRIPE_WEBHOOK_SECRET --data-file=- --project "$PROJECT_ID"
else
  printf "DISABLED" | firebase functions:secrets:set STRIPE_WEBHOOK_SECRET --data-file=- --project "$PROJECT_ID"
fi

echo "3/5 Compilando Cloud Functions..."
npm --prefix functions install
npm --prefix functions run build

echo "4/5 Compilando Panel Web Admin..."
if [[ ! -f admin/.env.local ]]; then
  cp admin/.env.example admin/.env.local
  echo "AVISO: Rellena admin/.env.local si aún no contiene tus claves web."
fi
npm --prefix admin install
npm --prefix admin run build

echo "5/5 Desplegando Reglas, Realtime Database, Storage, Functions y Hosting..."
firebase deploy --only firestore:rules,firestore:indexes,database,storage,functions,hosting --project "$PROJECT_ID"

echo "============================================================"
echo "  Despliegue completado."
echo "  Panel Admin URL: https://$PROJECT_ID.web.app"
echo "============================================================"
