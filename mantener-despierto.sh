#!/usr/bin/env bash
# Mantiene despierto el servicio gratis de Render (se duerme a los 15 min sin tráfico).
# Hace un login real: despierta la API y calienta las conexiones a TiDB.
# Uso:  ./mantener-despierto.sh            una llamada y muestra el resultado
# Se programa con un temporizador de systemd (ver docs/DEMO.md) y se apaga solo al pasar LIMITE.
URL="${API_URL:-https://conectatec-api.onrender.com}"
LIMITE="${LIMITE:-2026-12-09 15:00}"
LOG="$HOME/.local/state/conectatec-despierto.log"
mkdir -p "$(dirname "$LOG")"

if [ "$(date +%s)" -gt "$(date -d "$LIMITE" +%s)" ]; then
  echo "$(date '+%F %T') pasó el límite ($LIMITE): se apaga el temporizador" >> "$LOG"
  systemctl --user disable --now conectatec-despierto.timer >/dev/null 2>&1
  exit 0
fi

# La contraseña de las cuentas de prueba se lee del archivo local, nunca va en el repositorio
[ -f "$HOME/Projects/conectatec.env" ] && source "$HOME/Projects/conectatec.env"
if [ -n "$SEMILLA_PASSWORD" ]; then
  R=$(curl -s -m 120 -o /dev/null -w '%{http_code} %{time_total}s' -H 'Content-Type: application/json' \
      -d "{\"username\":\"docente@conectatec.mx\",\"password\":\"$SEMILLA_PASSWORD\"}" "$URL/api/auth/login")
else
  R=$(curl -s -m 120 -o /dev/null -w '%{http_code} %{time_total}s' "$URL/api/admin/resumen")
fi
echo "$(date '+%F %T') $R" | tee -a "$LOG"
