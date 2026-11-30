#!/usr/bin/env bash
# Sauvegarde quotidienne de la base Bankroll (SPEC §10) : pg_dump compressé, rotation 14 jours.
#
# Cron de l'hôte (utilisateur ubuntu, 04:15 chaque nuit) :
#   15 4 * * * /home/ubuntu/dev/bankroll/infra/backup.sh >> /home/ubuntu/backups/bankroll/backup.log 2>&1
#
# Restauration : voir la section « Sauvegarde / restauration » du README.
#
# Variables optionnelles : BACKUP_DIR (défaut ~/backups/bankroll), RETENTION_DAYS (défaut 14), DB_CONTAINER (défaut bankroll-db).
set -euo pipefail
umask 077

BACKUP_DIR="${BACKUP_DIR:-$HOME/backups/bankroll}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
DB_CONTAINER="${DB_CONTAINER:-bankroll-db}"

log() { printf '%s %s\n' "$(TZ=Europe/Paris date '+%Y-%m-%d %H:%M:%S')" "$*"; }

mkdir -p "$BACKUP_DIR"

# Un seul dump à la fois.
exec 9>"$BACKUP_DIR/.lock"
flock -n 9 || { log "ERREUR : une sauvegarde est déjà en cours."; exit 1; }

cible="$BACKUP_DIR/bankroll-$(TZ=Europe/Paris date '+%Y-%m-%d_%H%M%S').sql.gz"
tmp="$cible.partiel"
trap 'rm -f "$tmp"' EXIT

if ! docker exec "$DB_CONTAINER" pg_dump -U bankroll -d bankroll --no-owner --no-privileges | gzip -9 > "$tmp"; then
    log "ERREUR : pg_dump a échoué (conteneur $DB_CONTAINER démarré ?)."
    exit 1
fi
# Un dump vide ou tronqué ne doit jamais remplacer une bonne sauvegarde.
if ! gzip -t "$tmp" || [ "$(stat -c %s "$tmp")" -lt 1000 ]; then
    log "ERREUR : le dump est vide ou corrompu, abandonné."
    exit 1
fi
mv "$tmp" "$cible"
trap - EXIT
log "OK : $cible ($(du -h "$cible" | cut -f1))"

# Rotation : supprime les dumps de plus de RETENTION_DAYS jours (seulement après un dump réussi).
find "$BACKUP_DIR" -maxdepth 1 -name 'bankroll-*.sql.gz' -mmin +$((RETENTION_DAYS * 1440)) -print -delete \
    | sed 's/^/supprimé : /'
