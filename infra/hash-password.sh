#!/usr/bin/env bash
# Génère le hash BCrypt à mettre dans APP_PASSWORD_HASH (infra/.env).
# Le mot de passe est saisi de façon masquée : il n'apparaît ni à l'écran ni dans l'historique du shell.
set -euo pipefail

if command -v htpasswd >/dev/null 2>&1; then
  ligne=$(htpasswd -nBC 12 bankroll | head -n1)
else
  ligne=$(docker run --rm -it httpd:2.4-alpine htpasswd -nBC 12 bankroll | head -n1 | tr -d '\r')
fi

hash=${ligne#bankroll:}
if [[ ! $hash =~ ^\$2[aby]\$ ]]; then
  echo "Échec de la génération du hash." >&2
  exit 1
fi

echo
echo "À copier dans infra/.env (guillemets simples obligatoires) :"
echo "APP_PASSWORD_HASH='${hash}'"
