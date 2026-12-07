#!/bin/sh
set -eu
CERT_DIR="/etc/nginx/certs"
CERT_IP="${CERT_IP:?CERT_IP (публичный IP VPS) не задан}"
KEY="$CERT_DIR/server.key"
CRT="$CERT_DIR/server.crt"

# Перегенерируем, только если сертификата нет или SAN не содержит текущий IP.
needs_regen=1
if [ -f "$KEY" ] && [ -f "$CRT" ] \
   && openssl x509 -in "$CRT" -noout -ext subjectAltName 2>/dev/null \
        | grep -Fq "IP Address:${CERT_IP}"; then
  needs_regen=0
fi

if [ "$needs_regen" -eq 1 ]; then
  mkdir -p "$CERT_DIR"
  ( umask 077
    openssl req -x509 -nodes -newkey rsa:2048 \
      -keyout "$KEY" -out "$CRT" \
      -days 825 \
      -subj "/CN=${CERT_IP}" \
      -addext "subjectAltName=IP:${CERT_IP}" )
  chmod 600 "$KEY" "$CRT"
fi

exec /docker-entrypoint.sh "$@"
