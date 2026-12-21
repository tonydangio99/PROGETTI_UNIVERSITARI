# Test di carico QS#31 — Picco alla scadenza trimestrale (ADR-030)

Questo directory contiene lo script **k6** per verificare lo scenario di qualità **#31** e l'architettura **#103** (`ADR-030`).

## Requisiti misurati

- **Invio scheda:** 95° percentile ≤ 2 s (`report_submit_duration`)
- **Operazioni sulle richieste:** 95° percentile ≤ 1 s e degrado ≤ 20% con export in esecuzione (`request_ops_duration`)
- **Errori:** < 1% (`http_req_failed`)
- **Schede perse:** 0 (`lost_reports`)

## Esecuzione (baseline vs carico con export attivo)

Avviare PICUS (preferibilmente con profilo `prod,demo` su PostgreSQL e `PICUS_DATA_KEY` impostata):

1. **Baseline senza export in corso:**
   ```bash
   k6 run -e BASE_URL=http://localhost:8080 -e RUN_EXPORT=false load-tests/qs31-peak-load.js
   ```

2. **Picco con export asincroni attivi in parallelo:**
   ```bash
   k6 run -e BASE_URL=http://localhost:8080 -e RUN_EXPORT=true load-tests/qs31-peak-load.js
   ```

Confrontare `request_ops_duration` (`p(95)`) tra i due run per verificare che il degrado resti ≤ 20%.
