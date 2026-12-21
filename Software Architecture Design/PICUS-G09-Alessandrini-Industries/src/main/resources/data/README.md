# Dataset Comuni della Campania (`municipalities-campania.csv`)

- **Fonte:** ISTAT — *Elenco dei codici e delle denominazioni delle unità territoriali* (Regione Campania) e centroidi comunali WGS84 (ADR-019).
- **Data aggiornamento dataset:** `2026-01-01`
- **Colonne:** `istat_code` (codice ISTAT a 6 cifre, chiave primaria), `name` (denominazione ufficiale con sigla provincia, es. `Napoli (NA)`), `latitude` (WGS84), `longitude` (WGS84).
- **Caricamento:** `CampaniaMunicipalityDatasetLoader` popola la tabella `municipalities` all'avvio dell'applicazione **solo se la tabella è vuota**, sia su H2 (`dev`/test) sia su PostgreSQL (`prod`).
