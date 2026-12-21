# Runbook: ripristino di PICUS da backup

Procedura del gestore tecnico per QS#30 (#30) e ADR-033. Vale per il
deployment del profilo `deploy` di `compose.yaml`: Nginx (`proxy`),
applicazione (`app`), PostgreSQL (`postgres`) e backup orari (`backup`).

| Misura QS#30 | Obiettivo | Come la si ottiene |
|---|---|---|
| Rilevazione | ≤ 5 min | monitor esterno ogni 60 s, avviso dopo 2 errori (`deploy/monitor/README.md`) |
| RTO | ≤ 8 h lavorative | questa procedura |
| RPO | ≤ 1 h | `pg_dump` cifrato ogni ora (`deploy/backup/backup.sh`) |
| Richieste incoerenti | 0 | dump coerente + controlli del passo 5 |

## Prima del guasto: cosa deve esistere

- **File `.env`** accanto a `compose.yaml` (mai nel repository) con almeno
  `PICUS_DB_PASSWORD`, `PICUS_DATA_KEY`, `PICUS_BACKUP_PASSPHRASE`,
  `PICUS_BACKUP_DIR`, `PICUS_MONITOR_ALLOW`.
- **`PICUS_DATA_KEY` (ADR-027) e `PICUS_BACKUP_PASSPHRASE` custodite a parte**,
  ad esempio in un password manager del Banco, **non** insieme ai backup.
  Senza `PICUS_BACKUP_PASSPHRASE` i backup non si aprono; senza
  `PICUS_DATA_KEY` i dati personali ripristinati restano illeggibili.
- **`PICUS_BACKUP_DIR` su un altro nodo o storage** (cartella di rete montata),
  così i backup sopravvivono alla rottura del server.

## Che guasto è?

| Sintomo | Cosa fare |
|---|---|
| Il processo dell'app o del database è andato in crash | Niente: `restart: unless-stopped` lo riavvia in pochi secondi. Controllare con `docker compose --profile deploy ps` che tutti i servizi siano `healthy`. |
| L'app riparte ma resta `unhealthy` | Leggere `docker compose logs app --tail 200`. Se il problema è il database, passare alla procedura sotto. |
| Database perso o corrotto, server ancora usabile | Procedura completa, dal passo 1. |
| Server perso | Su una macchina nuova: installare Docker, clonare il repository, ricreare `.env` con le chiavi custodite, montare `PICUS_BACKUP_DIR`, `docker compose up -d postgres`, poi procedura dal passo 2. Infine aggiornare il DNS o l'indirizzo puntato dal monitor. |

## Procedura

Tutti i comandi si lanciano dalla cartella del repository, con il `.env`
caricato nella shell:

```bash
set -a; . ./.env; set +a
C="docker compose --profile deploy"
```

Annotare l'ora di inizio: serve per misurare l'RTO.

### 1. Pagina di manutenzione

```bash
$C stop app backup
```

Il proxy resta acceso e, con l'app spenta, mostra la pagina "PICUS è in
manutenzione" a tutti gli utenti. Il backup si ferma per non sovrascrivere i
dump buoni con uno del database guasto.

### 2. Scegliere e decifrare l'ultimo backup

```bash
ls -1 "$PICUS_BACKUP_DIR/hourly" | sort | tail -3
LAST=$(ls -1 "$PICUS_BACKUP_DIR/hourly" | sort | tail -1)
$C run --rm -T --no-deps --entrypoint sh -v "$PICUS_BACKUP_DIR:/backups" backup -c \
  'gpg --batch --quiet --pinentry-mode loopback --passphrase "$PICUS_BACKUP_PASSPHRASE" --decrypt "/backups/hourly/$1"' \
  sh "$LAST" > picus.dump
```

Il nome del file contiene l'ora UTC del backup: i dati successivi sono persi
(RPO). Se il database era già corrotto prima dell'ultimo backup, scegliere un
file precedente, anche da `$PICUS_BACKUP_DIR/daily`.

### 3. Database pulito

```bash
$C up -d postgres
$C exec -T postgres psql -U "${PICUS_DB_USERNAME:-picus}" -d postgres -v ON_ERROR_STOP=1 \
  -c "DROP DATABASE ${PICUS_DB_NAME:-picus} WITH (FORCE)" \
  -c "CREATE DATABASE ${PICUS_DB_NAME:-picus} OWNER ${PICUS_DB_USERNAME:-picus}"
```

Su un server nuovo il database è già vuoto: il `DROP` si può saltare.

### 4. Ripristino

```bash
$C exec -T postgres pg_restore -U "${PICUS_DB_USERNAME:-picus}" -d "${PICUS_DB_NAME:-picus}" \
  --no-owner --exit-on-error < picus.dump
```

`--exit-on-error` si ferma al primo errore: in quel caso ripetere dal passo 3,
eventualmente con un backup precedente.

### 5. Controlli di coerenza

Entrambe le query devono restituire `0`.

```bash
# Richieste PROGRAMMATA senza un incarico ACCETTATO (ADR-017)
$C exec -T postgres psql -U "${PICUS_DB_USERNAME:-picus}" -d "${PICUS_DB_NAME:-picus}" -tAc \
  "select count(*) from service_requests r where r.status = 'PROGRAMMATA'
   and not exists (select 1 from request_assignments a
                   where a.request_id = r.id and a.status = 'ACCETTATO')"

# Slot di disponibilità occupati da un incarico non accettato (ADR-015, ADR-020)
$C exec -T postgres psql -U "${PICUS_DB_USERNAME:-picus}" -d "${PICUS_DB_NAME:-picus}" -tAc \
  "select count(*) from recipient_availabilities s where s.booked_by_assignment_id is not null
   and not exists (select 1 from request_assignments a
                   where a.id = s.booked_by_assignment_id and a.status = 'ACCETTATO')"
```

Un valore diverso da `0` non è atteso, perché `pg_dump` salva una fotografia
coerente. Se succede, non riaprire il servizio: ripetere con un backup
precedente e aprire una issue.

Eccezione: su un database con i dati demo (profilo `demo`) la seconda query
restituisce `3`. Sono tre slot che `DemoDataBootstrap` segna come occupati da
un incarico segnaposto (`00000000-0000-0000-0000-00000000d3e0`) che non esiste,
solo per mostrare slot occupati nel calendario. Escludendo quell'id la query
deve tornare a `0`:

```bash
$C exec -T postgres psql -U "${PICUS_DB_USERNAME:-picus}" -d "${PICUS_DB_NAME:-picus}" -tAc \
  "select count(*) from recipient_availabilities s where s.booked_by_assignment_id is not null
   and s.booked_by_assignment_id <> '00000000-0000-0000-0000-00000000d3e0'
   and not exists (select 1 from request_assignments a
                   where a.id = s.booked_by_assignment_id and a.status = 'ACCETTATO')"
```

### 6. Riapertura

```bash
$C up -d app backup
$C ps                                   # app "healthy" entro circa un minuto
rm picus.dump                           # copia in chiaro dei dati: non lasciarla in giro
```

Verificare dal browser: login di un utente Banco, elenco richieste e
calendario di un Operatore. Il monitor esterno torna verde e manda l'email
di ripristino.

### 7. Dopo

- Annotare ora di fine (RTO), ora del backup usato (dati persi) e causa nella
  tabella sotto.
- Avvisare gli utenti che le operazioni successive all'ora del backup vanno
  rifatte.

## Prove di ripristino

Da ripetere dopo ogni cambio del deployment, su un ambiente separato (un
progetto compose diverso, `-p`).

| Data | Ambiente | Backup usato | RTO misurato | Dati persi | Controlli coerenza | Note |
|---|---|---|---|---|---|---|
| 2026-12-11 | progetto compose di prova, database piccolo (258 comuni, 12 misure) | ultimo orario | 21 s dal passo 1 al passo 6 | 0 (nessuna scrittura dopo il backup) | 0 / 0 | conteggi per tabella uguali prima e dopo |
| 2026-12-13 | stack `deploy` locale (non di produzione) con dati demo (`prod,demo`), dopo prove manuali delle US | ultimo orario (18:12 UTC) | 68 s dal passo 1 al passo 6 | 29 min di scritture (18:12–18:41): assegnazione e rifiuto, rinuncia, nuova richiesta, misure, slot | 0 / 3: i 3 sono gli slot segnaposto della demo, 0 escludendoli | le differenze nei conteggi per tabella sono solo le righe scritte dopo il backup; app `healthy` e login OK |

Su un database reale il tempo cresce con la dimensione del dump, soprattutto
per gli allegati (ADR-031), ma resta di minuti, lontano dalle 8 ore di QS#30.
