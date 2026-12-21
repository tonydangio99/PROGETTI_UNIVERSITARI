#!/bin/sh
# Hourly backup of the PICUS database (ADR-033), run by the "backup" service of compose.yaml.
# Every run writes an encrypted pg_dump (custom format) in /backups/hourly; the first dump of a
# day that contains tables is also kept in /backups/daily. Retention: 48 hourly and 30 daily dumps.
# /backups must be on another node or storage than the database server (a mounted share).
#
# Connection: PGHOST, PGPORT, PGDATABASE, PGUSER, PGPASSWORD (standard libpq variables).
# Encryption: PICUS_BACKUP_PASSPHRASE. It is NOT PICUS_DATA_KEY (ADR-027): that key is
# kept apart from the backups.
# No "set -e": inside "if ! backup_once" it would be ignored anyway, so every step checks itself.
set -u

: "${PICUS_BACKUP_PASSPHRASE:?set PICUS_BACKUP_PASSPHRASE}"
INTERVAL="${PICUS_BACKUP_INTERVAL_SECONDS:-3600}"
KEEP_HOURLY="${PICUS_BACKUP_KEEP_HOURLY:-48}"
KEEP_DAILY="${PICUS_BACKUP_KEEP_DAILY:-30}"
DIR=/backups

mkdir -p "$DIR/hourly" "$DIR/daily"

# Keeps the newest $2 files of directory $1 (names sort by time) and deletes the others.
prune() {
    ls -1 "$1" | grep '\.dump\.gpg$' | sort | head -n "-$2" | while read -r old; do
        rm -f "$1/$old"
    done
}

backup_once() {
    stamp=$(date -u +%Y%m%dT%H%M%SZ)
    day=$(date -u +%Y%m%d)
    plain=/tmp/picus.dump
    out="$DIR/hourly/picus-$stamp.dump.gpg"

    # pg_dump reads a consistent snapshot: every request is saved before or after a
    # transaction, never halfway (ADR-017, ADR-020).
    pg_dump --format=custom --file="$plain" || return 1
    # On the first start the backup can run before the application creates the tables:
    # such an empty dump is kept as hourly but must not become the daily copy of the day.
    has_tables=false
    if pg_restore --list "$plain" | grep -q "TABLE DATA"; then
        has_tables=true
    fi
    gpg --batch --yes --quiet --pinentry-mode loopback --passphrase-fd 3 \
        --symmetric --cipher-algo AES256 --output "$out.tmp" "$plain" 3<<PASS || return 1
$PICUS_BACKUP_PASSPHRASE
PASS
    rm -f "$plain"
    # Rename only at the end: a half-written file never looks like a valid backup.
    mv "$out.tmp" "$out" || return 1

    if $has_tables && ! ls "$DIR/daily" | grep -q "^picus-$day"; then
        cp "$out" "$DIR/daily/"
    fi
    prune "$DIR/hourly" "$KEEP_HOURLY"
    prune "$DIR/daily" "$KEEP_DAILY"
    echo "$(date -u +%FT%TZ) backup written: $out"
}

while true; do
    if ! backup_once; then
        echo "$(date -u +%FT%TZ) backup FAILED" >&2
    fi
    sleep "$INTERVAL"
done
