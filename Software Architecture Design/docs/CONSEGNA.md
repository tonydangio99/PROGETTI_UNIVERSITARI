# PICUS _ Documento di consegna

Gruppo **G09 - Alessandrini Industries™** Software Architecture Design,
A.A. 2026/2027 Università degli Studi di Napoli Federico II

Questo documento riassume il lavoro svolto e fa da punto d'ingresso alla
documentazione del repository: per ogni argomento c'è una sintesi e il link
alla fonte di dettaglio (ADR, quality scenario, diagrammi, test, issue).

## Indice

1. [Gruppo e organizzazione del lavoro](#1-gruppo-e-organizzazione-del-lavoro)
2. [Il problema e la soluzione](#2-il-problema-e-la-soluzione)
3. [Requisiti funzionali](#3-requisiti-funzionali)
4. [Quality scenario](#4-quality-scenario)
5. [Tracciabilità tra QS, tattiche, ADR ed evidenze](#5-tracciabilità-tra-qs-tattiche-adr-ed-evidenze)
6. [Architettura](#6-architettura)
7. [Architecture Decision Records](#7-architecture-decision-records)
8. [Iterazioni](#8-iterazioni)
9. [Verifica e test](#9-verifica-e-test)
10. [Come avviare il sistema](#10-come-avviare-il-sistema)
11. [Limiti noti e debito tecnico](#11-limiti-noti-e-debito-tecnico)

---

## 1. Gruppo e organizzazione del lavoro

| Nome e cognome | GitHub | Ruolo |
|---|---|---|
| Antonio D'Angiolella | `@tonydangio99` | Product Owner |
| Francesco Palazzo | `@GoldenPalazzo` | Scrum Master |
| Antonio Iardino | `@antoiardino` | Developer |
| Carmine Capone | `@H4crack` | Developer |
| Luca Natale | `@lucanatale1` | Developer |
| Antonio Caiano | `@Ant0CJ` | Developer |
| Fabio Greco | `@lightskinF` | Developer |

**Processo.** Scrum con iterazioni di due settimane, gestite sul GitHub
Project *GR-09-Project* (campi Status, Iteration, Estimate). Il backlog è
fatto di issue tipizzate tramite i form del template: `EPIC`, `USER STORY`,
`QUALITY`, `ARCHITECTURE`, `BUG`.

**Flusso di sviluppo** ([CONTRIBUTING.md](../CONTRIBUTING.md)): un branch per
issue a partire da `development`, Pull Request con template (scopo, verifica,
impatto architetturale, evidenze) e revisione di un altro membro. A fine
iterazione `development` viene unito in `main`. La CI (`Build and test`)
esegue `mvn verify` su ogni PR.

Numeri del progetto (dal repository GitHub al 16/12/2026):

| Elemento | Totale | Chiusi / uniti |
|---|---|---|
| Epic | 10 | 10 |
| User story | 45 | 45 |
| Quality scenario | 6 | 6 |
| Issue architetturali | 37 | 37 |
| Bug | 8 | 8 |
| Pull Request | 49 | 45 unite, 4 chiuse senza merge |
| ADR | 37 | _ |

## 2. Il problema e la soluzione

Il **Banco Alimentare Campania** coordina una rete di **Organizzazioni Partner
Territoriali (OPT)** e di **Operatori** (assistenti sociali, psicologi,
mediatori) che offrono misure di supporto alle persone in difficoltà. Oggi il
coordinamento è manuale: le richieste arrivano per email e telefono, il Banco
cerca a mano chi può erogare una misura, le schede di rendicontazione
trimestrali sono fogli compilati e raccolti a mano.

**PICUS** è un'applicazione web (desktop e smartphone) che digitalizza questi
flussi:

- **catalogo delle misure** configurabile dal Banco a runtime;
- **richieste di supporto**: un'OPT chiede una misura per un assistito, il
  Banco cerca un erogatore (per misura offerta, disponibilità oraria e
  distanza) e gli propone l'incarico; l'erogatore accetta o rifiuta, e alla
  fine registra l'esito;
- **comunicazioni** dal Banco verso OPT e Operatori, con allegati e
  ricevuta di lettura per ogni destinatario;
- **scheda trimestrale** compilata dagli Operatori in un flusso guidato, con
  bozza, controlli di coerenza, approvazione o rifiuto da parte del Banco ed
  export dei dati aggregati;
- **gestione degli account** da parte del Banco, anche tramite import CSV.

Attori:

| Attore | Ruolo nel sistema |
|------|------------------|
| Amministratore del Banco | `BANCO`: catalogo, account, assegnazione delle richieste, comunicazioni, valutazione delle schede |
| OPT | `OPT`: richiede misure per i propri assistiti, può anche erogarle |
| Operatore | `OPERATORE`: eroga misure, compila la scheda trimestrale; non ha assistiti |
| Gestore tecnico | riceve gli allarmi del monitor ed esegue il ripristino |

```mermaid
flowchart LR
    banco["Amministratore<br/>del Banco"]
    opt["OPT"]
    op["Operatore"]
    tech["Gestore tecnico"]

    picus(["PICUS"])

    smtp["Server SMTP"]
    kuma["Monitor esterno<br/>(Uptime Kuma)"]
    store[("Storage dei backup")]

    banco -->|browser| picus
    opt -->|browser| picus
    op -->|browser| picus
    picus -->|email: credenziali,<br/>recupero password, avvisi| smtp
    kuma -->|health check| picus
    kuma -->|allarme| tech
    picus -->|dump cifrati| store
```

## 3. Requisiti funzionali

Le user story sono le issue con etichetta `type: user-story`, raggruppate in
epic tramite le sub-issue di GitHub; al 16/12/2026 sono tutte chiuse. Ogni
story ha criteri di accettazione nel corpo dell'issue.

| Epic | User story |
|--------|----------------------|
| #1 Autenticazione e profilazione attori | #2 creazione account, #3 modifica account, #4 rimozione account, #5 login, #87 cambio password, #88 foto profilo, #121 recupero password |
| #6 Catalogo misure e offerta | #7 aggiunta misura, #8 rimozione misura, #9 dichiarazione offerta, #41 visualizzazione catalogo, #43 modifica misura |
| #12 Ricerca erogatore | #13 elenco erogatori, #15 filtro per misura, #16 filtro per disponibilità, #18 filtro per distanza |
| #14 Gestione disponibilità e comunicazioni *(miglioria proposta dal gruppo)* | nessuna story collegata (il calendario #17 è sotto #20) |
| #19 Comunicazioni con conferma di lettura | #22 invio, #25 visualizzazione, #34 ricevuta di lettura, #89 allegati |
| #23 Validazione e assegnazione richiesta | #35 richieste ricevute dal Banco, #38 assegnazione, #39 rifiuto |
| #20 Presa in carico e appuntamento | #17 calendario disponibilità, #21 accettazione, #24 pianificazione appuntamento, #27 stato della richiesta, #29 annullamento, #68 rifiuto dell'erogatore |
| #10 Richieste e appuntamenti | #11 creazione richiesta, #90 rinuncia dell'erogatore, #92 esito dell'erogazione, #93 riassegnazione, #147 scadenza automatica dell'incarico |
| #36 Rendicontazione trimestrale | #37 compilazione e invio, #40 export dati aggregati *(facoltativa)*, #116 approvazione, #117 storico |
| #145 Reportistica delle OPT e visualizzazione del Banco | #143 report sintetico OPT, #146 visualizzazione dei report OPT da parte del Banco |
| senza epic | #67 import CSV di account, #91 schede per erogatore, #98 rifiuto e ricompilazione della scheda, #118 filtro storico delle schede, #153 tema chiaro/scuro dell'interfaccia |

**Scelta sui dati degli assistiti.** PICUS non memorizza dati personali delle
persone assistite: la richiesta contiene solo tipo di beneficiario, numero di
componenti e note facoltative, e la scheda trimestrale contiene solo conteggi
aggregati ([ADR-016](adr/ADR-016.md), QS#33).

### Processo as-is e to-be

**As-is.** Oggi il coordinamento è manuale (§2): le richieste arrivano al
Banco per email e telefono, il Banco cerca a mano chi può erogare la misura,
le schede trimestrali sono fogli compilati e raccolti a mano. I processi
as-is e to-be sono stati analizzati nell'iterazione 1
([slide](reviews/iteration-1/review-slides.pptx)).

**To-be.** Il processo con PICUS come lo descrivono i desiderata del
committente (richieste informali §§2-7 e risposte della seconda tornata),
prima delle scelte di progetto:

```mermaid
flowchart LR
    subgraph ToBe["Richiesta di una misura"]
        direction LR
        Req["OPT richiede una misura<br/>(persona o nucleo, senza dati identificativi)"]
        Find["Banco individua l'erogatore<br/>stessa misura, stesso comune o confinanti<br/>prima operatori, poi OPT, meno appuntamenti"]
        Prop["Proposta a un candidato per volta<br/>(in sequenza, mai in parallelo)"]
        Appt["Appuntamento<br/>in presenza: data, luogo, ora, referente<br/>a distanza: data, ora, link"]
        Out_req["Esito visibile all'OPT richiedente"]
        Req --> Find --> Prop --> Appt --> Out_req
        Prop -.->|"nessuna risposta o rifiuto"| Find
        Prop -.->|"nessun candidato in zona"| Remote["Centro PICUS in remoto"]
        Remote --> Appt
    end
    subgraph Monitor["Monitoraggio trimestrale"]
        direction LR
        Sched["Operatore compila la scheda trimestrale<br/>(dati anagrafici + conteggi dei destinatari)"]
        Review["Banco visiona, approva o rifiuta<br/>con motivazione"]
        Export["Dati pronti per il portale ministeriale<br/>(inserimento manuale assistito)"]
        OptQ["OPT rendiconta i quantitativi per misura<br/>(volontari inclusi, per categorie)"]
        Sched --> Review --> Export
        OptQ --> Review
    end
    subgraph Comm["Comunicazioni"]
        direction LR
        All["Tutte le OPT / gruppo di OPT"]
        Ops["Tutti gli operatori / gruppo di operatori"]
        Msg["Comunicazione del Banco<br/>(anche con allegati e promemoria delle scadenze)"]
        Read["Conferma di lettura"]
        All --> Msg
        Ops --> Msg
        Msg --> Read
    end
```

Il to-be della richiesta come è stato realizzato in PICUS è in
[`to-be/measure_request.puml`](to-be/measure_request.puml). Dove PICUS si
discosta dai desiderata, la scelta è motivata in un ADR (tabella seguente).

### Dai desiderata alla realizzazione

| Desiderata del committente | Realizzazione in PICUS | ADR |
|---|---|---|
| §5.1 Account di OPT e Operatori creati e revocati dal Banco; accessi per ruolo; OPT anche da smartphone | Il Banco crea gli account con credenziali temporanee; recupero password via email; rimozione degli account e revoca delle sessioni; interfaccia responsive, installabile come PWA | 008, 012, 022, 023, 024, 037 |
| §5.2 Catalogo iniziale aggiornabile senza sviluppatori; le OPT dichiarano misure e disponibilità | Catalogo gestito a runtime con disattivazione logica (le 12 misure dell'Appendice A sono nei dati demo, in produzione le inserisce il Banco); misure offerte con storico trimestrale; fasce di disponibilità | 006, 013, 014, 015, 034 |
| §5.2 L'OPT registra dati quantitativi senza dati personali degli assistiti | Report sintetico OPT: totali per misura e fasce d'età facoltative, solo numeri interi; l'attività di volontari e personale delle OPT si rendiconta qui, non con la scheda dell'operatore (seconda tornata, domanda 7) | 034 |
| §5.3 Richieste per misura, territorio e disponibilità; appuntamento in presenza o a distanza; stati espliciti | Proposta a un erogatore alla volta, tra candidati filtrati per misura e disponibilità e ordinati per distanza; appuntamento con luogo o link; esito, rinuncia e scadenza automatica dell'incarico | 016, 017, 019, 020, 032, 035 |
| §5.4 Comunicazioni del Banco a gruppi, con allegati e conferma di lettura | Destinatari scelti con una strategy (tutti, per misura, utenti selezionati, singolo); ricevute di lettura; allegati nel modulo `files`; notifiche ricavate dallo stato | 009, 010, 011, 018, 031 |
| §5.5 Scheda trimestrale dell'operatore, dati protetti, supporto al portale ministeriale | Flusso guidato a sezioni, cifratura applicativa, approvazione o rifiuto motivato, export CSV/XLSX in background | 025, 026, 027, 028, 030 |
| §7 Sicurezza e isolamento per ruolo e per proprietà | Autorizzazione per ruolo sulle rotte, controllo di proprietà con 404 uniforme, audit `ACCESS_DENIED` con avviso | 008, 012, 029 |
| §7 Privacy: nessun identificativo dell'assistito; dati dell'operatore protetti | Richieste minimizzate (tipo di beneficiario e componenti), solo conteggi aggregati, cifratura AES-GCM dei campi personali e salariali con chiave fuori dal database | 016, 027, 034 |
| §7 Configurabilità (catalogo e voci variabili come dati) | Catalogo come dati a runtime; finestre temporali configurabili (`deadline-days`, `opt-deadline-days`) | 013, 025, 034 |
| §7 Performance ai picchi di scadenza; disponibilità non critica ma monitorata | Export in background su executor dedicato, con rifiuto immediato a coda piena; proxy con pagina di manutenzione, monitor esterno, backup cifrati ogni ora | 030, 033 |
| §7 Usabilità da smartphone per utenti con competenze digitali diverse | Interfaccia responsive generata lato server, PWA, flussi guidati con validazione immediata | 002, 026, 037 |

## 4. Quality scenario

I sei scenari completi (tabella source / stimulus / environment / artifact /
response / response measure, con le tattiche) sono in
[quality-scenarios/README.md](quality-scenarios/README.md). Il numero `QS#n`
usato negli ADR è il numero dell'issue. Tutti e sei sono realizzati; quello
che manca nella loro verifica è in §11.

| QS | Attributo | Scenario in breve | Misura di risposta principale |
|---|------|-----------|-----------|
| #26 | Configurabilità | il Banco modifica il catalogo misure senza sviluppatori | < 5 min, 0 righe di codice, 0 riavvii |
| #28 | Sicurezza | un utente manipola un id nell'URL per leggere dati altrui | 100% dei tentativi respinti con 404, log, avviso dopo 5 tentativi in 10 min |
| #30 | Disponibilità | crash del server applicativo o del database | rilevazione entro 5 min, RTO al massimo 8 h, RPO al massimo 1 h |
| #31 | Performance | 100 utenti inviano la scheda alla scadenza | p95 invio al massimo 2 s, p95 richieste al massimo 1 s, errori < 1% |
| #32 | Usabilità | un operatore poco esperto compila la scheda | almeno 90% senza aiuto, al massimo 15 min, SUS almeno 70 |
| #33 | Privacy | qualcuno legge il database o un backup | 100% dei campi personali cifrati, 0 leggibili senza chiave |

## 5. Tracciabilità tra QS, tattiche, ADR ed evidenze

| QS | Tattiche | ADR | Dove è realizzato | Evidenza |
|-------|-------|----|-----------|-----------|
| **#26 Configurabilità** | Defer binding a runtime (shared repository, interpret parameters) | [013](adr/ADR-013.md), [014](adr/ADR-014.md), [006](adr/ADR-006.md) | modulo `catalog`: misure come dati con UUID e disattivazione logica; gli altri moduli leggono solo da `catalog.api` | `CatalogRuntimeConfigurabilityTest`, `CatalogIntegrationTest` (PR #63) |
| **#28 Sicurezza** | Authenticate / authorize actors, limit access, maintain audit trail, inform actors | [008](adr/ADR-008.md), [012](adr/ADR-012.md), [021](adr/ADR-021.md), [028](adr/ADR-028.md), [029](adr/ADR-029.md) | regole di ruolo nella `SecurityFilterChain`; controllo di proprietà nella query dello strato `application`, con 404 uniforme; modulo `audit` append-only | `OptDataIsolationQualityScenarioTest` (PR #65), `RequestsEndToEndSecurityIntegrationTest`, `QuarterlyReportVisibilityIntegrationTest`; avviso dopo 5 tentativi: `AuditLogIntegrationTest` (PR #139) |
| **#30 Disponibilità** | Ping/echo + monitor, transactions, rollback da backup, cold spare | [033](adr/ADR-033.md), [004](adr/ADR-004.md), [017](adr/ADR-017.md), [023](adr/ADR-023.md) | Nginx con pagina di manutenzione, `/actuator/health`, Uptime Kuma su un altro nodo, `pg_dump` cifrato ogni ora, `restart: unless-stopped`; email inviate dopo il commit | `HealthEndpointIntegrationTest`; prova di ripristino del 13/12/2026 nel [runbook](runbook-ripristino.md) (RTO misurato 21 s, 0 dati persi); rilevazione 2-3 min ([monitor](../deploy/monitor/README.md)) |
| **#31 Performance** | Introduce concurrency, bound queue sizes, prioritize events, bulkhead | [030](adr/ADR-030.md) | export della rendicontazione in background su un executor dedicato con coda limitata, separato dal pool delle richieste HTTP | `ExportJobTest`, `ReportExportIntegrationTest`; test di carico k6 [`load-tests/qs31-peak-load.js`](../load-tests/README.md)  |
| **#32 Usabilità** | Pause/resume, cancel/undo, maintain user model, maintain task model, separate the UI | [026](adr/ADR-026.md), [025](adr/ADR-025.md) | flusso a sezioni, bozza lato server riprendibile da qualsiasi dispositivo, precompilazione dal trimestre precedente, regole di coerenza nel dominio, riepilogo e ricevuta | `QuarterlyReportTest`, `QuarterlyReportIntegrationTest` |
| **#33 Privacy** | Encrypt data, limit access, minimizzazione dei dati | [027](adr/ADR-027.md), [016](adr/ADR-016.md), [028](adr/ADR-028.md), [033](adr/ADR-033.md) | campi personali del profilo (`RecipientEntity`) e della scheda (`QuarterlyReportEntity`) cifrati con `shared.crypto.EncryptedStringConverter` (AES-256-GCM, chiave `PICUS_DATA_KEY` fuori dal DB); backup cifrati con passphrase separata; solo conteggi aggregati sui destinatari | `DataEncryptorTest`, `QuarterlyReportVisibilityIntegrationTest` |

## 6. Architettura

Le viste complete (contesto, moduli, component-and-connector, deployment,
modello di dominio, schema del database, cicli di vita e flussi principali)
sono in [architecture/README.md](architecture/README.md); qui ne riportiamo
una sintesi.

### 6.1 Stile: monolite modulare

PICUS è un **monolite modulare** Spring Boot ([ADR-001](adr/ADR-001.md)):
un solo deployable, diviso in moduli per sottodominio con confini espliciti.
Il team è piccolo e alle prime armi con lo stack, il carico è basso (qualche
centinaio di utenti) e il committente tollera ore di fermo: i microservizi
avrebbero aggiunto costi operativi senza benefici per i QS richiesti.
Come esercizio di realizzazione di un microservizio abbiamo estratto
l'invio delle email in un servizio separato (`mail-service`,
[ADR-036](adr/ADR-036.md)), che il monolite usa con il profilo `mail-http`.

Stack ([ADR-002](adr/ADR-002.md), [ADR-004](adr/ADR-004.md)): Java 21,
Spring Boot, Spring Security, Spring Data JPA, Thymeleaf (rendering lato
server), PostgreSQL 18 in produzione e H2 in sviluppo.

### 6.2 Vista dei moduli

Ogni modulo ha la stessa struttura interna ([ADR-003](adr/ADR-003.md)):

| Package | Contenuto |
|----|--------------|
| `api` | interfacce e DTO pubblici: l'unica parte visibile agli altri moduli |
| `web` | controller e template Thymeleaf |
| `application` | casi d'uso, transazioni, controlli di proprietà |
| `domain` | entità e regole di dominio |
| `infrastructure` | persistenza JPA e adattatori |

| Modulo | Responsabilità | ADR principali |
|------|--------------|-----|
| `identity` | account, login, password, sessioni | 005, 022, 023, 024 |
| `organizations` | profili di OPT e Operatori, misure offerte, disponibilità, ricerca erogatori | 005, 006, 007, 015, 019 |
| `catalog` | catalogo delle misure | 013, 014 |
| `communications` | comunicazioni e ricevute di lettura | 009, 010, 011 |
| `requests` | richieste, incarichi, appuntamenti, esiti | 016, 017, 018, 020, 021, 032 |
| `reporting` | scheda trimestrale, valutazione, export | 025, 026, 028, 030 |
| `files` | allegati e foto profilo, salvati nel database | 031 |
| `audit` | registro append-only degli accessi negati | 029 |
| `mail` | invio email dopo il commit, nel monolite o tramite `mail-service` | 023, 036 |
| `shared` | utilità trasversali (cifratura) | 027 |

Dipendenze reali tra moduli, ricavate dagli `import` del codice:

```mermaid
flowchart TB
    communications --> organizations
    communications --> catalog
    communications --> identity
    communications --> files
    communications --> audit
    requests --> organizations
    requests --> catalog
    requests --> identity
    requests --> audit
    reporting --> organizations
    reporting --> catalog
    reporting --> identity
    reporting --> files
    reporting --> audit
    reporting --> shared
    organizations --> catalog
    organizations --> identity
    organizations --> shared
    identity --> files
    identity --> mail
    audit --> mail
    organizations -.->|"NotificationsAdvice<br/>(menu notifiche)"| requests
    organizations -.-> communications
    organizations -.-> reporting
```

Ogni freccia va dal modulo che usa al modulo usato: `A --> B` significa che
il codice di A importa classi dal package `api` di B (o da `shared`).

- **Freccia piena:** dipendenza normale, dovuta ai casi d'uso del modulo di
  partenza (per esempio `requests` chiede a `organizations` gli erogatori e
  le loro disponibilità).
- **Freccia tratteggiata:** dipendenza che esiste solo per il menu notifiche
  della navbar (`organizations.web.NotificationsAdvice`), che legge i
  conteggi da `requests`, `communications` e `reporting`. La distinguiamo
  perché va nel verso opposto alle frecce piene tra gli stessi moduli e crea
  un ciclo di dipendenze (§11).

`ModuleBoundaryTest` (ArchUnit) verifica in automatico che ogni freccia passi
dal package `api` (o da `shared`). La vista per package di ogni modulo è in
[`architecture/iteration-3/`](architecture/iteration-3/).

### 6.3 Vista runtime: ciclo di vita di una richiesta

Una **richiesta** (lato OPT richiedente) e i suoi **incarichi** (uno per
ogni erogatore contattato) cambiano stato nella stessa transazione
([ADR-017](adr/ADR-017.md), [ADR-032](adr/ADR-032.md)). Il processo completo
è in [`to-be/measure_request.puml`](to-be/measure_request.puml).

```mermaid
stateDiagram-v2
    classDef finale stroke-width:3px,font-weight:bold
    [*] --> IN_ATTESA: OPT crea la richiesta
    IN_ATTESA --> RIFIUTATA: Banco rifiuta (motivazione)
    IN_ATTESA --> PROGRAMMATA: erogatore accetta l'incarico (prenota lo slot, ADR-020)
    IN_ATTESA --> ANNULLATA: OPT o Banco annulla
    PROGRAMMATA --> IN_ATTESA: erogatore rinuncia (riassegnazione, US#93)
    PROGRAMMATA --> ANNULLATA: annullamento prima dell'appuntamento
    PROGRAMMATA --> COMPLETATA: erogatore registra l'esito (US#92)
    class RIFIUTATA, ANNULLATA, COMPLETATA finale
```

Gli stati con il bordo spesso (`RIFIUTATA`, `ANNULLATA`, `COMPLETATA`) sono
finali. Un incarico nasce `PROPOSTO` e da lì diventa `ACCETTATO`,
`RIFIUTATO`, `SCADUTO` (nessuna risposta, [ADR-035](adr/ADR-035.md)) o
`RITIRATO` (richiesta rifiutata o annullata). Un incarico accettato può
diventare `RINUNCIATO` (rinuncia dell'erogatore), `RITIRATO` (richiesta
annullata), `EROGATA` o `NON_EROGATA` (esito). Le notifiche (badge) si
ricavano dallo stato, senza una tabella di notifiche
([ADR-018](adr/ADR-018.md)).

### 6.4 Vista runtime: scheda trimestrale

```mermaid
stateDiagram-v2
    classDef finale stroke-width:3px,font-weight:bold
    [*] --> BOZZA: l'operatore apre la scheda
    BOZZA --> INVIATA: invio entro 15 giorni dalla fine del trimestre
    INVIATA --> APPROVATA: il Banco approva
    INVIATA --> RIFIUTATA: il Banco rifiuta con motivazione
    RIFIUTATA --> INVIATA: correzione e nuovo invio
    class APPROVATA finale
```

`APPROVATA` è lo stato finale ([ADR-025](adr/ADR-025.md),
[ADR-026](adr/ADR-026.md)). La bozza si salva sul server a ogni sezione, le
regole di coerenza stanno solo nel dominio e l'export delle schede approvate
gira in background ([ADR-030](adr/ADR-030.md)).

### 6.5 Vista di deployment

Da [`architecture/iteration-4/deployment-view.mmd`](architecture/iteration-4/deployment-view.mmd)
([ADR-033](adr/ADR-033.md)):

```mermaid
flowchart TB
    user["Browser<br/>Banco, OPT, Operatore"]
    admin["Gestore tecnico<br/>email di allarme"]

    subgraph SRV["Server PICUS: docker compose --profile deploy (ADR-033)"]
        proxy["proxy: Nginx<br/>unico ingresso<br/>pagina di manutenzione su 502/503/504<br/>/actuator/health solo dal monitor"]
        app["app: picus.jar<br/>Spring Boot (ADR-001, ADR-002)<br/>/actuator/health"]
        db[("postgres: PostgreSQL 18<br/>dati e file (ADR-004, ADR-031)")]
        backup["backup: pg_dump ogni ora<br/>cifrato con gpg"]
    end

    subgraph MON["Altro nodo"]
        kuma["Uptime Kuma<br/>controllo ogni 60 s<br/>allarme dopo 2 errori"]
    end

    subgraph STO["Storage separato"]
        dumps[("PICUS_BACKUP_DIR<br/>48 orari, 30 giornalieri")]
    end

    keys["PICUS_DATA_KEY, PICUS_BACKUP_PASSPHRASE<br/>custodite a parte (ADR-027)"]

    user -->|HTTP| proxy
    proxy -->|HTTP :8080| app
    app -->|JDBC| db
    backup -->|pg_dump| db
    backup -->|dump cifrati| dumps
    kuma -->|GET /actuator/health| proxy
    kuma -->|SMTP| admin
    keys -.->|ripristino, docs/runbook-ripristino.md| app
```

Il diagramma non mostra il microservizio mail ([ADR-036](adr/ADR-036.md)),
aggiunto dopo l'iterazione 4: la versione completa è in
[architecture/README.md §4](architecture/README.md#4-vista-di-deployment).

## 7. Architecture Decision Records

Gli ADR sono in [`adr/`](adr/) e seguono il template
[`ADR-000`](adr/ADR-000-template.md) (contesto, opzioni considerate,
decisione, conseguenze).

| ADR | Decisione | Issue | QS |
|---|----------------|---|----|
| [001](adr/ADR-001.md) | Monolite modulare | #45 | _ |
| [002](adr/ADR-002.md) | Stack: Spring Boot + Thymeleaf, un solo linguaggio e un solo build | #44 | _ |
| [003](adr/ADR-003.md) | Package `api`/`web`/`application`/`domain`/`infrastructure` in ogni modulo; modulo `shared` | #47 | _ |
| [004](adr/ADR-004.md) | PostgreSQL con JPA come stato persistente | #46 | #30 |
| [005](adr/ADR-005.md) | OPT e Operatori come `Recipient` in `organizations`, con lo stesso id dello `UserAccount` | #52 | _ |
| [006](adr/ADR-006.md) | Misure offerte salvate come soli UUID, risolte via `CatalogQueryService` | #50 | #26 |
| [007](adr/ADR-007.md) | Filtro degli erogatori lato server con parametri `GET` | #48 | _ |
| [008](adr/ADR-008.md) | Autorizzazione per ruolo e prefisso di rotta nella `SecurityFilterChain` | #49 | #28 |
| [009](adr/ADR-009.md) | Entità `Communication` e `ReadReceipt` | #51 | #28 |
| [010](adr/ADR-010.md) | Una ricevuta per destinatario creata all'invio | #53 | _ |
| [011](adr/ADR-011.md) | Strategy per la selezione dei destinatari | #54 | _ |
| [012](adr/ADR-012.md) | Controllo di proprietà nello strato `application` con 404 uniforme | #55 | #28 |
| [013](adr/ADR-013.md) | Catalogo gestito a runtime, UUID e disattivazione logica | #56 | #26 |
| [014](adr/ADR-014.md) | `catalog` esposto con un contratto Java di sola lettura | #57 | #26 |
| [015](adr/ADR-015.md) | Disponibilità orarie di OPT e Operatori | #69 | _ |
| [016](adr/ADR-016.md) | Modulo `requests` e minimizzazione dei dati dell'assistito | #109 | #33 |
| [017](adr/ADR-017.md) | Ciclo di vita di richiesta e incarichi | #111 | #30 |
| [018](adr/ADR-018.md) | Notifiche ricavate dallo stato, badge per ruolo | #112 | _ |
| [019](adr/ADR-019.md) | Ricerca per prossimità con dataset locale dei comuni | #113 | _ |
| [020](adr/ADR-020.md) | Prenotazione dello slot nella stessa transazione dell'accettazione | #114 | _ |
| [021](adr/ADR-021.md) | Rotte e autorizzazione per richieste e incarichi | #115 | #28 |
| [022](adr/ADR-022.md) | Provisioning degli account da parte del Banco | #96 | _ |
| [023](adr/ADR-023.md) | Password temporanea, recupero password, email dopo il commit | #95 | #30 |
| [024](adr/ADR-024.md) | Rimozione fisica degli account, revoca delle sessioni | #97 | #28 |
| [025](adr/ADR-025.md) | Modulo `reporting` e aggregato della scheda | #99 | #32 |
| [026](adr/ADR-026.md) | Flusso guidato con bozza lato server e validazione nel dominio | #100 | #32 |
| [027](adr/ADR-027.md) | Cifratura applicativa dei dati personali | #101 | #33 |
| [028](adr/ADR-028.md) | Rotte e autorizzazione per schede e rendicontazione | #105 | #28, #33 |
| [029](adr/ADR-029.md) | Registro di audit append-only e avviso dopo tentativi ripetuti | #102 | #28 |
| [030](adr/ADR-030.md) | Export in background su executor dedicato | #103 | #31 |
| [031](adr/ADR-031.md) | Modulo `files`, file salvati in PostgreSQL | #107 | #30 |
| [032](adr/ADR-032.md) | Rinuncia dell'erogatore ed esito dell'erogazione | #110 | _ |
| [033](adr/ADR-033.md) | Rilevamento guasti, pagina di manutenzione, backup | #108 | #30 |
| [034](adr/ADR-034.md) | Report trimestrale sintetico delle OPT nel modulo `reporting` | #149 | _ |
| [035](adr/ADR-035.md) | Scadenza automatica degli incarichi proposti senza risposta | #148 | _ |
| [036](adr/ADR-036.md) | Servizio mail come microservizio standalone | #151 | #30 |
| [037](adr/ADR-037.md) | Webapp installabile come PWA | #152 | #32, #28 |

Tutti gli ADR sono in stato `Accepted`.

## 8. Iterazioni

| Iterazione | Periodo | Obiettivo | Consegnato |
|---|-----|------|--------------|
| 1 | 23/10 - 05/11 | Analisi | contesto, processi as-is e to-be, MVP, 6 quality scenario, backlog iniziale, ADR di base (001-004) |
| 2 | 06/11 - 19/11 | MVP e walking skeleton | moduli `identity`, `catalog`, `organizations`, `communications`; login, catalogo, elenco erogatori, comunicazioni con ricevuta; QS#26 verificato e test di QS#28 (PR #42) |
| 3 | 20/11 - 03/12 | Richieste di supporto | modulo `requests`: creazione, assegnazione, rifiuto, accettazione, annullamento, appuntamenti; disponibilità e filtri per disponibilità e distanza; PostgreSQL (PR #86) |
| 4 | 04/12 - 17/12 | Rendicontazione e qualità | modulo `reporting` (scheda, valutazione, storico, export), gestione account e password, allegati, rinuncia e riassegnazione; QS#30, #31, #32; cifratura (QS#33) |

## 9. Verifica e test

- **625 test automatici** (JUnit 5, Spring Boot Test, MockMvc), 0 falliti
  e 0 disabilitati. Esecuzione locale di `mvn verify` su `development` del
  16/12/2026; i test dell'interfaccia (Playwright, sotto) non sono inclusi.
- **Test per livello:** unitari sul dominio (`*/domain/*Test`), di servizio
  (`*/application/*Test`), di controller (`*/web/*Test`), di repository
  (`*/infrastructure/*Test`) e di integrazione end-to-end con sicurezza e
  database (`*IntegrationTest`).
- **Test dei quality scenario:** `CatalogRuntimeConfigurabilityTest`
  (QS#26), `OptDataIsolationQualityScenarioTest` e
  `RequestsEndToEndSecurityIntegrationTest`, `AuditLogIntegrationTest`
  (QS#28), `HealthEndpointIntegrationTest` (QS#30),
  `ReportExportIntegrationTest` e il test di carico k6 (QS#31),
  `QuarterlyReportIntegrationTest` (QS#32), `DataEncryptorTest` (QS#33).
- **Regole architetturali:** `ModuleBoundaryTest` (ArchUnit) verifica i
  confini tra moduli di ADR-003 (§11).
- **Copertura (JaCoCo):** 90% delle istruzioni e 75% dei rami; il report è
  in `target/site/jacoco/index.html` dopo `mvn verify`.
- **Mutation testing (PIT):** sui package `organizations.domain` e
  `requests.domain`, eseguito su richiesta. Con i test white-box aggiunti
  nella PR #94 i mutanti uccisi sono 134 su 151 (89%) in
  `organizations.domain` e 147 su 147 (100%) in `requests.domain`.
- **Test dell'interfaccia (Playwright):** `DatepickerCrossoverE2ETest` e
  `AssignmentCrossoverE2ETest` usano un browser vero sull'applicazione
  avviata dal test (calendario delle disponibilità; esito e rinuncia di un
  incarico). Hanno il tag `e2e` e sono esclusi da `mvn verify` e dalla CI:
  il comando per lanciarli è nel README.
- **Test di carico (k6):** lo script di QS#31 è in
  [`load-tests/`](../load-tests/README.md) (§11).
- **Prove manuali documentate:** ripristino da backup (runbook).
- **CI:** workflow `Build and test` su ogni PR.

## 10. Come avviare il sistema

Istruzioni complete nel [README](../README.md).

| Scopo | Comando |
|------|--------------|
| Demo locale (H2 in memoria, dati demo) | `mvn spring-boot:run -Dspring-boot.run.profiles=dev`, poi `http://localhost:8080` |
| Email di sviluppo (Mailpit) | `docker compose up -d mailpit`, poi `http://localhost:8025` |
| Stack completo (app, PostgreSQL, Nginx, backup, mail-service) | `docker compose --profile deploy up -d --build` con `.env` |
| Monitor esterno | `docker compose -f deploy/monitor/compose.yaml up -d` |

Credenziali degli utenti demo (profili `dev` e `demo`): vedi
[README, Demo accounts](../README.md#demo-accounts).

## 11. Limiti noti e debito tecnico

**Verifica dei quality scenario**

- **QS#32:** la verifica è automatica (precompilazione, bozza, blocco delle
  incoerenze). Il test con 5-8 operatori reali e il questionario SUS non
  sono stati svolti.

**Sicurezza del deployment**

- Il proxy Nginx espone solo HTTP: **TLS non è configurato**. La demo gira
  su una singola macchina senza accesso da Internet; in un'installazione
  reale serve un certificato sul proxy.

**Architettura**

- Il menu notifiche (`organizations.web.NotificationsAdvice`) legge da
  `communications`, `requests` e `reporting` tramite le loro `api`, mentre
  questi moduli dipendono a loro volta da `organizations.api`. ADR-003 è
  rispettata, ma tra questi moduli c'è un ciclo di dipendenze. Il menu
  potrebbe stare in un modulo a parte o in `shared/web`.
- `ModuleBoundaryTest` (ArchUnit) verifica la regola principale di ADR-003
  e ADR-014: un modulo usa un altro modulo solo tramite il suo `api`, e
  `shared` non dipende da nessun modulo. Non verifica che `domain` sia
  libero da Spring/JPA: oggi `organizations.domain.CodiceFiscaleCalculator`
  è un `@Component`. Il bootstrap dei dati demo, nel package radice, è
  escluso dal test.


**Funzionalità**

- Tempi di conservazione e cancellazione delle schede da definire con il
  responsabile privacy del Banco.
