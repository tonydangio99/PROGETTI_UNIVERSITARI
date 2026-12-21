# Architettura di PICUS

Descrizione corrente dell'architettura, aggiornata al 16/12/2026 (branch
`development`). Il [documento di consegna](../CONSEGNA.md) ne riporta una
sintesi, insieme ai quality scenario con le tattiche (§4-§5), agli ADR (§7) e
ai limiti noti (§11). I diagrammi delle iterazioni precedenti sono in
[`iteration-3/`](iteration-3/) e [`iteration-4/`](iteration-4/). Le viste dei
moduli, component-and-connector e di deployment esistono anche in PlantUML
(sorgente `.puml` e PNG) in
[`reviews/iteration-4/diagrammi/`](../reviews/iteration-4/diagrammi/).

PICUS è un **monolite modulare** Spring Boot (Java 21, Spring MVC con
Thymeleaf lato server, Spring Data JPA su PostgreSQL in produzione e H2 in
sviluppo e nei test). Ogni modulo ha la struttura interna
`api / web / application / domain / infrastructure` (ADR-003), usa gli altri
moduli solo tramite il loro package `api` e salva i dati nelle proprie
tabelle dello stesso database. L'unico servizio separato è il microservizio
delle email (`mail-service`), che il monolite chiama con il profilo
`mail-http` (ADR-036). L'applicazione si può installare come PWA (ADR-037).

Le viste dei moduli, component-and-connector e di deployment hanno una
versione completa e una sintetica.

## 1. Contesto

```mermaid
flowchart LR
    Banco["Banco Alimentare<br/>(coordinamento regionale)"]
    OPT["OPT<br/>(~200 organizzazioni territoriali)"]
    Op["Operatori<br/>(interni ed esterni)"]
    Persone["Persone assistite<br/>(non sono utenti: solo conteggi aggregati)"]
    Browser["Browser / smartphone<br/>(web app, installabile come PWA)"]
    PICUS["PICUS<br/>monolite modulare Spring Boot"]
    DB[("PostgreSQL<br/>(H2 in sviluppo e test)")]
    SMTP["Server SMTP<br/>(Mailpit in sviluppo)"]
    Monitor["Monitor esterno<br/>(Uptime Kuma)"]

    Banco --> Browser
    OPT --> Browser
    Op --> Browser
    Browser -->|"HTTP (tramite il proxy Nginx in deploy)"| PICUS
    PICUS --> DB
    PICUS -->|"email: credenziali, recupero password, avvisi"| SMTP
    Monitor -.->|"polling /actuator/health"| PICUS
    Persone -.->|"nessun dato identificativo registrato"| PICUS
```

Le persone assistite non hanno un account e compaiono solo come conteggi
aggregati: nella richiesta ci sono solo il tipo di beneficiario e il numero
di componenti (ADR-016), nel report delle OPT solo totali per misura
(ADR-034). Volontari e personale delle OPT non sono utenti con ruolo
Operatore (risposte del committente, domanda 1).

## 2. Vista dei moduli

### 2.1 Versione completa

```mermaid
flowchart LR
    subgraph identity["identity"]
        I1["IdentityService, PasswordRecoveryService,<br/>ProfilePhotoService<br/>api: CurrentUserProvider, IdentityQueryService,<br/>AccountProvisioningService, PasswordChangeService"]
    end
    subgraph organizations["organizations"]
        O1["OrganizationService, AccountAdministrationService,<br/>CsvUserImportService, PersonalAreaService<br/>api: RecipientQueryService, AvailabilityReservationService"]
    end
    subgraph catalog["catalog"]
        C1["CatalogService<br/>api: CatalogQueryService"]
    end
    subgraph requests["requests"]
        R1["RequestService, AssignmentExpirationJob<br/>api: RequestNotificationQueryService"]
    end
    subgraph reporting["reporting"]
        RP1["QuarterlyReportService, BancoReportingService,<br/>OptQuarterlyReportService, BancoOptReportService,<br/>ReportExportService + ReportExportWorker (@Async)<br/>api: RejectedReportsNotificationQueryService,<br/>ReportsAwaitingReviewNotificationQueryService"]
    end
    subgraph communications["communications"]
        CM1["CommunicationService (strategy di selezione)<br/>api: CommunicationNotificationQueryService"]
    end
    subgraph files["files"]
        F1["JpaFileStorageService<br/>api: FileStorageService, FilePolicy"]
    end
    subgraph audit["audit"]
        A1["AuditService (REQUIRES_NEW)<br/>api: AuditLog"]
    end
    subgraph mail["mail (nel monolite)"]
        M1["SmtpMailService (predefinito)<br/>HttpMailService (profilo mail-http)<br/>api: MailService"]
    end
    subgraph shared["shared"]
        S1["cifratura: EncryptedStringConverter, DataEncryptor"]
    end
    MailSvc["mail-service standalone<br/>POST /internal/mail/send"]
    DB[("PostgreSQL / H2<br/>tabelle dei moduli")]

    I1 -->|"listener AFTER_COMMIT: credenziali, reset"| M1
    A1 -->|"email di avviso (QS#28)"| M1
    M1 -->|"solo profilo mail-http"| MailSvc
    O1 -->|"creazione account, cambio password"| I1
    RP1 -->|"RecipientQueryService (offerte correnti e storico)"| O1
    R1 -->|"erogatori, slot, prenotazioni"| O1
    CM1 -->|"selezione dei destinatari"| O1
    O1 -->|"nomi delle misure"| C1
    CM1 --> C1
    R1 --> C1
    RP1 -->|"misure del report OPT"| C1
    RP1 -->|"file di export"| F1
    CM1 -->|"allegati"| F1
    I1 -->|"foto profilo"| F1
    RP1 -->|"ACCESS_DENIED, REPORT_EXPORTED"| A1
    CM1 -->|"ACCESS_DENIED"| A1
    R1 -->|"ACCESS_DENIED"| A1
    O1 -->|"RecipientEntity cifrata (ADR-027)"| S1
    RP1 -->|"QuarterlyReportEntity cifrata (ADR-027)"| S1
    O1 -.->|"NotificationsAdvice: menu notifiche"| CM1
    O1 -.->|"NotificationsAdvice"| R1
    O1 -.->|"NotificationsAdvice"| RP1
    I1 --> DB
    O1 --> DB
    C1 --> DB
    R1 --> DB
    RP1 --> DB
    CM1 --> DB
    F1 --> DB
    A1 --> DB
```

Un riquadro per modulo, con le classi di servizio principali e i contratti
del package `api`. Le frecce verso `identity.api` per l'utente corrente
(`CurrentUserProvider`), che quasi tutti i moduli usano, sono omesse per
leggibilità.

### 2.2 Versione sintetica

```mermaid
flowchart LR
    Identity["identity<br/>account e ruoli"]
    Org["organizations<br/>OPT, operatori, disponibilità"]
    Catalog["catalog<br/>misure"]
    Requests["requests<br/>richieste e incarichi"]
    Reporting["reporting<br/>schede, report OPT, export"]
    Comm["communications<br/>messaggi e ricevute"]
    Files["files<br/>allegati, foto, export"]
    Audit["audit<br/>registro append-only"]
    Mail["mail<br/>email (in-process o via microservizio)"]
    Shared["shared<br/>cifratura"]
    MailSvc["mail-service<br/>standalone"]

    Org --> Identity
    Reporting --> Org
    Requests --> Org
    Comm --> Org
    Org --> Catalog
    Requests --> Catalog
    Comm --> Catalog
    Reporting --> Catalog
    Reporting --> Files
    Comm --> Files
    Identity --> Files
    Reporting --> Audit
    Comm --> Audit
    Requests --> Audit
    Identity --> Mail
    Audit --> Mail
    Mail -.->|"HTTP"| MailSvc
    Org --> Shared
    Reporting --> Shared
    Org -.->|"menu notifiche"| Requests
    Org -.-> Comm
    Org -.-> Reporting
```

Le frecce sono ricavate dagli `import` del codice. Come in 2.1 mancano quelle
verso `identity` di `requests`, `reporting` e `communications`. Le frecce
tratteggiate che partono da `organizations` sono le query del menu notifiche
e chiudono un ciclo di dipendenze tra moduli
([CONSEGNA §11](../CONSEGNA.md#11-limiti-noti-e-debito-tecnico)).

### 2.3 Struttura interna di un modulo

Ogni modulo di dominio ha gli stessi package (ADR-003):

| Package | Contenuto |
|---|---|
| `api` | interfacce e DTO usati dagli altri moduli |
| `web` | controller, form, advice |
| `application` | casi d'uso e transazioni; implementa i contratti di `api` |
| `domain` | entità, regole e interfacce dei repository, senza annotazioni JPA |
| `infrastructure` | entità e repository JPA, converter, client HTTP |

`files` e `mail` hanno solo `api` e `infrastructure`; `shared` contiene solo
la cifratura. `ModuleBoundaryTest` (ArchUnit) verifica due regole: un modulo
usa un altro modulo solo tramite il suo `api`, e `shared` non dipende da
nessun modulo. Le altre regole di ADR-003 non hanno un test automatico: per
esempio `organizations.domain.CodiceFiscaleCalculator` è un `@Component` di
Spring.

## 3. Vista component-and-connector

### 3.1 Versione completa

```mermaid
flowchart TD
    Banco["Amministratore Banco"] --> Browser
    OPT["OPT"] --> Browser
    Op["Operatore"] --> Browser
    Browser["Browser<br/>Thymeleaf + htmx, PWA"] -->|"richieste HTTP"| Web
    Web["Controller web<br/>SecurityConfig: ruoli, 404 sulle rotte non permesse"]
    App["Servizi applicativi<br/>casi d'uso, transazioni brevi"]
    Domain["Domain<br/>stati, regole, interfacce dei repository"]
    Repo["Adattatori dei repository<br/>infrastructure: Jpa*, SpringData*"]
    DB[("PostgreSQL / H2")]
    Web --> App
    App --> Domain
    App --> Repo
    Domain -.->|"definisce le interfacce"| Repo
    Repo --> DB

    subgraph Async["Sottosistemi asincroni e schedulati"]
        Worker["ReportExportWorker @Async<br/>executor dedicato: 1-2 thread, coda 10, AbortPolicy"]
        Jobs[("ExportJob salvati<br/>IN_CORSO / PRONTO / FALLITO")]
        Formatter["ReportExportFormatter<br/>CSV / XLSX in streaming (SXSSF)"]
        Files["files.api<br/>byte nel database"]
        Listeners["Listener AFTER_COMMIT + @Async<br/>credenziali, reset password<br/>(applicationTaskExecutor)"]
        HttpMail["HttpMailService<br/>profilo mail-http"]
        SmtpMail["SmtpMailService<br/>predefinito, in-process"]
        MailSvc["mail-service standalone<br/>POST /internal/mail/send"]
        Smtp["Server SMTP<br/>(Mailpit in sviluppo)"]
        AuditSvc["AuditService<br/>soglia: 5 ACCESS_DENIED in 10 min"]
        Cron["Job schedulati<br/>pulizia degli export dopo 24 h, scadenza incarichi"]
    end

    App -->|"POST export: job + evento dopo il commit"| Jobs
    Jobs -.->|"evento dopo il commit"| Worker
    Worker -->|"lettura a pagine delle schede APPROVATE"| Repo
    Worker --> Formatter
    Worker --> Files
    Worker -->|"segna PRONTO / FALLITO"| Jobs
    App -->|"eventi AFTER_COMMIT"| Listeners
    Listeners -->|"solo mail-http"| HttpMail
    Listeners -->|"altrimenti"| SmtpMail
    HttpMail --> MailSvc
    MailSvc --> Smtp
    SmtpMail --> Smtp
    App -->|"ACCESS_DENIED (REQUIRES_NEW)"| AuditSvc
    AuditSvc -->|"email di avviso"| HttpMail
    AuditSvc -->|"email di avviso"| SmtpMail
    Cron --> DB
    Cron --> Files

    subgraph Advice["Navbar: badge e menu notifiche (ogni pagina)"]
        Notif["NotificationsAdvice<br/>menu notifiche, max 10 voci"]
        Badges["Badge advice dei moduli<br/>non letti, richieste, schede"]
    end
    Notif -->|"NotificationQueryService (conteggi ricavati dallo stato)"| App
    Badges --> App
    Notif --> Web
    Badges --> Web
```

Un accesso negato a una risorsa di un altro utente produce un WARN nel log,
un evento `AuditLog` in una transazione `REQUIRES_NEW` e una risposta **404
uniforme** (ADR-012, ADR-029).

### 3.2 Versione sintetica: il percorso di una richiesta web

```mermaid
sequenceDiagram
    actor U as Utente (browser)
    participant W as Controller (web)
    participant A as Servizio applicativo
    participant D as Domain (regole e stati)
    participant R as Repository JPA
    participant DB as Database
    U->>W: HTTP GET/POST (ruolo verificato in SecurityConfig)
    W->>A: comando o query (form validato, nessun accesso diretto ai repository)
    A->>D: operazioni sul modello (transizioni di stato, invarianti)
    A->>R: interfacce del domain (find/save)
    R->>DB: SQL tramite Spring Data JPA
    DB-->>R: righe
    R-->>A: oggetti di dominio
    A-->>W: dati per la vista o redirect
    W-->>U: HTML Thymeleaf (+ htmx nei flussi guidati)
    Note over A,DB: risorsa di un altro utente: 404 uniforme + audit ACCESS_DENIED
```

### 3.3 Flussi asincroni

| Flusso | Innesco | Meccanismo | Risultato |
|---|---|---|---|
| Export della rendicontazione (ADR-030) | richiesta del Banco | job salvato + evento AFTER_COMMIT + worker `@Async("exportExecutor")` (1-2 thread, coda 10, AbortPolicy) | file CSV/XLSX salvato tramite `files.api` (bytea nel database), job `PRONTO`; il file si cancella dopo 24 h |
| Email di account e recupero password (ADR-023, ADR-036) | eventi di dominio dopo il commit | listener `@Async` che chiama `MailService` (SMTP in-process, o HTTP verso il microservizio con il profilo `mail-http`) | email inviata; un errore finisce solo nel log e non blocca la transazione |
| Avviso di sicurezza (ADR-029) | 5 `ACCESS_DENIED` dello stesso utente in 10 minuti | `AuditService` (`REQUIRES_NEW`) invia un'email tramite `MailService` | Banco avvisato |
| Scadenza degli incarichi (ADR-035) | job schedulato (ogni 60 s) | gli incarichi `PROPOSTO` senza risposta passano a `SCADUTO` | il Banco può proporre la richiesta a un altro erogatore |

## 4. Vista di deployment

### 4.1 Versione completa (profilo `deploy` di `compose.yaml`)

```mermaid
flowchart LR
    User["Utenti<br/>Banco, OPT, Operatori"]
    subgraph Host["Server PICUS: Docker Compose, profilo deploy"]
        Proxy["proxy: Nginx :80<br/>reverse proxy HTTP (senza TLS)<br/>pagina di manutenzione 503 + Retry-After se l'app è giù<br/>/actuator/health solo dall'IP del monitor"]
        App["app: monolite PICUS<br/>picus.jar, JRE 21, :8080<br/>profili prod,mail-http"]
        Mail["mail: mail-service<br/>picus-mail-service.jar, :8080 interna"]
        Pg[("postgres: PostgreSQL 18<br/>volume picus-data<br/>:5432 pubblicata sull'host")]
        Backup["backup<br/>pg_dump cifrato ogni ora<br/>in PICUS_BACKUP_DIR"]
        Proxy --> App
        App --> Pg
        App -->|"REST interno /internal/mail/send"| Mail
        Backup --> Pg
    end
    Monitor["Altra macchina: Uptime Kuma :3001<br/>controllo di /actuator/health ogni 60 s"]
    Tech["Gestore tecnico"]
    Smtp["Server SMTP"]
    User -->|"HTTP :80"| Proxy
    Monitor -->|"health tramite il proxy (solo IP ammesso)"| Proxy
    Monitor -->|"email di allarme dopo 2 controlli falliti"| Tech
    Mail --> Smtp
```

### 4.2 Versione sintetica: sviluppo e deploy

```mermaid
flowchart LR
    subgraph Dev["Sviluppo (locale)"]
        DevApp["mvn spring-boot:run :8080<br/>H2 in memoria, dati demo"]
        DevMail["SMTP in-process verso Mailpit :1025 / :8025"]
        DevApp --> DevMail
    end
    subgraph Prod["Deploy (compose, profilo deploy)"]
        ProdProxy["Nginx :80"] --> ProdApp["app :8080 (prod,mail-http)"]
        ProdApp --> ProdDb[("PostgreSQL 18")]
        ProdApp --> ProdMail["mail-service interno"]
        ProdDb --> ProdBackup["backup cifrati ogni ora"]
    end
    Monitor["Uptime Kuma esterno"] -.->|"health ogni 60 s"| ProdProxy
```

Dettagli in `compose.yaml` e `deploy/`: healthcheck su app e mail
(`/actuator/health`), `restart: unless-stopped` su tutti i servizi,
`PICUS_DATA_KEY` obbligatoria in produzione (ADR-027), cartella dei backup da
puntare a uno storage su un'altra macchina, perché un backup accanto al
database si perde insieme al database (ADR-033). La procedura di ripristino è
nel [runbook](../runbook-ripristino.md).

## 5. Modello di dominio

```mermaid
classDiagram
    class UserAccount {
        +UUID id
        +String email
        +Role role
        +boolean active
        +boolean mustChangePassword
    }
    class PasswordResetToken {
        +UUID userId
        +String tokenHash
        +Instant expiresAt
        +Instant usedAt
    }
    class Recipient {
        +UUID id
        +RecipientType type
        +OperatorCategory operatorCategory
        +String name
        +String municipalityCode
        +Set~UUID~ offeredMeasureIds
        +Set~AvailabilitySlot~ availabilities
        +declareOfferedMeasures(measures)
    }
    class AvailabilitySlot {
        +UUID measureId
        +LocalDate date
        +LocalTime startTime
        +UUID bookedByAssignmentId
    }
    class Municipality {
        +String istatCode
        +double latitude
        +double longitude
    }
    class SupportMeasure {
        +UUID id
        +String name
        +String category
        +boolean active
    }
    class ServiceRequest {
        +UUID requesterId
        +UUID measureId
        +BeneficiaryType beneficiaryType
        +Integer householdSize
        +RequestStatus status
        +assignTo(providerId)
        +acceptAssignment(id, details)
        +renounceAssignment(id, reason)
        +recordOutcome(id, outcome)
        +reject(reason)
        +cancel()
    }
    class Assignment {
        +UUID providerId
        +AssignmentStatus status
        +Instant proposedAt
        +accept(details)
        +decline(reason)
        +withdraw()
        +renounce(reason)
        +expire()
        +recordOutcome(outcome)
    }
    class AppointmentDetails {
        +LocalDate date
        +LocalTime startTime
        +AppointmentModality modality
        +String location
        +String videoCallLink
    }
    class QuarterlyReport {
        +UUID operatorId
        +ReportingPeriod period
        +ReportStatus status
        +PersonalData personalData
        +BeneficiaryCounts beneficiaries
        +submit()
        +approve()
        +reject(reason)
    }
    class BeneficiaryCounts {
        +Integer beneficiaries
        +Integer women
        +Integer men
        +Integer under18
        +Integer from18to29
        +Integer from30to64
        +Integer over64
        +ageTotal() Integer
    }
    class OptQuarterlyReport {
        +UUID optId
        +ReportingPeriod period
        +OptReportStatus status
        +List~OptMeasureCount~ lines
        +updateCountsAndAges()
        +addMissingMeasures()
        +submit()
    }
    class OptMeasureCount {
        +UUID measureId
        +String measureName
        +Integer beneficiaries
        +OptAgeCounts ages
    }
    class OptAgeCounts {
        +Integer under18
        +Integer from18to29
        +Integer from30to64
        +Integer over64
        +anyPresent() boolean
        +ageTotal() Integer
    }
    class ExportJob {
        +UUID requestedBy
        +ReportingPeriod period
        +UUID operatorId
        +ExportFormat format
        +ExportStatus status
        +UUID fileId
    }
    class Communication {
        +String subject
        +String body
        +SelectionMode selectionMode
        +UUID selectionTargetId
        +Instant sentAt
    }
    class ReadReceipt {
        +UUID communicationId
        +UUID recipientId
        +ReceiptStatus status
        +Instant readAt
    }
    class StoredFileEntity {
        +String filename
        +String contentType
        +long sizeBytes
        +String sha256
    }
    class AuditEvent {
        +Instant occurredAt
        +UUID actorId
        +AuditAction action
        +AuditOutcome outcome
    }

    PasswordResetToken ..> UserAccount : userId
    Recipient --> AvailabilitySlot : disponibilità
    Recipient ..> SupportMeasure : misure offerte (UUID)
    Recipient ..> Municipality : comune (codice ISTAT)
    ServiceRequest "1" --> "*" Assignment : incarichi
    Assignment --> AppointmentDetails : appuntamento
    Assignment ..> Recipient : erogatore (providerId)
    ServiceRequest ..> SupportMeasure : misura richiesta (measureId)
    QuarterlyReport o-- BeneficiaryCounts : sezione 4
    ExportJob ..> QuarterlyReport : legge le schede APPROVATE del periodo
    ExportJob ..> StoredFileEntity : file generato (fileId)
    OptQuarterlyReport "1" --> "*" OptMeasureCount : righe per misura
    OptMeasureCount o-- OptAgeCounts : fasce d'età facoltative
    Communication "1" --> "*" ReadReceipt : ricevute
    Communication ..> StoredFileEntity : allegati (fileId)
    UserAccount ..> StoredFileEntity : foto profilo (avatarFileId)
```

Freccia continua: parte dello stesso aggregato. Freccia tratteggiata:
riferimento per UUID a un altro aggregato o a un altro modulo. Gli aggregati
principali sono `ServiceRequest`, `QuarterlyReport`, `OptQuarterlyReport`,
`Communication`, `Recipient` e `UserAccount`. I riferimenti tra moduli sono
per UUID, senza chiavi esterne nel database (ADR-003), e si risolvono tramite
le `api`. I repository sono interfacce del `domain` implementate da adattatori
JPA in `infrastructure`. Il modulo `files` non ha un package `domain`:
`StoredFileEntity` è l'entità JPA di `infrastructure`. `AuditEvent` è un
record di `audit.api`.

## 6. Schema del database

```mermaid
erDiagram
    picus_users ||..o{ password_reset_token : "user_id"
    picus_users ||..o| recipients : "stesso id (ADR-005)"
    picus_users ||..o{ audit_events : "actor_id"
    picus_users }o..o| stored_files : "avatar_file_id"
    recipients ||--o{ recipient_availabilities : "recipient_id"
    recipients ||--o{ recipient_offered_measures : "recipient_id"
    recipients ||..o{ offered_measure_history : "recipient_id"
    support_measures ||..o{ recipient_offered_measures : "measure_id"
    support_measures ||..o{ service_requests : "measure_id"
    recipients ||..o{ service_requests : "requester_id (OPT)"
    service_requests ||--o{ request_assignments : "request_id"
    recipients ||..o{ request_assignments : "provider_id"
    recipients ||..o{ quarterly_reports : "operator_id"
    recipients ||..o{ opt_quarterly_reports : "opt_id"
    opt_quarterly_reports ||--o{ opt_quarterly_report_measures : "opt_report_id"
    communications ||--o{ read_receipts : "communication_id"
    recipients ||..o{ read_receipts : "recipient_id"
    communications ||--o{ communication_attachments : "communication_id"
    stored_files ||..o{ communication_attachments : "file_id"
    stored_files ||..|| stored_file_contents : "stesso id"
    stored_files |o..o| report_export_jobs : "file_id"

    picus_users {
        uuid id PK
        string email UK
        string password_hash
        string role
        boolean active
        uuid avatar_file_id
    }
    recipients {
        uuid id PK "stesso id dell'account"
        string name "cifrato"
        string type
        string operator_category
        string tax_code "cifrato"
        string iban "cifrato"
        string phone "cifrato"
        string municipality_code
        boolean active
    }
    support_measures {
        uuid id PK
        string name
        string category
        boolean active
    }
    service_requests {
        uuid id PK
        uuid requester_id
        uuid measure_id
        string status
        string beneficiary_type
        int household_size
    }
    request_assignments {
        uuid id PK
        uuid request_id FK
        uuid provider_id
        string status
        date appointment_date
        string appointment_modality
    }
    quarterly_reports {
        uuid id PK
        uuid operator_id "unico con il trimestre"
        int period_year
        int period_quarter
        string status
        string first_name "cifrato"
        string last_name "cifrato"
        string fiscal_code "cifrato"
        string hourly_cost "cifrato"
    }
    opt_quarterly_reports {
        uuid id PK
        uuid opt_id "unico con il trimestre"
        int period_year
        int period_quarter
        string status
        string receipt_number
    }
    opt_quarterly_report_measures {
        uuid opt_report_id FK
        uuid measure_id
        string measure_name
        int beneficiaries
        int age_under18
        int age_from18to29
        int age_from30to64
        int age_over64
    }
    report_export_jobs {
        uuid id PK
        uuid requested_by
        int period_year
        int period_quarter
        uuid operator_id "filtro facoltativo"
        string format
        string status
        uuid file_id
    }
    communications {
        uuid id PK
        string subject
        string selection_mode
        uuid selection_target_id
        timestamp sent_at
    }
    read_receipts {
        uuid id PK
        uuid communication_id FK
        uuid recipient_id "unico con la comunicazione"
        string status
        timestamp read_at
    }
    communication_attachments {
        uuid communication_id FK
        uuid file_id
    }
    stored_files {
        uuid id PK
        string filename
        string content_type
        bigint size_bytes
        string sha256
    }
    stored_file_contents {
        uuid file_id PK
        bytea data
    }
    offered_measure_history {
        uuid id PK
        uuid recipient_id
        uuid measure_id
        timestamp valid_from
        timestamp valid_to
    }
    audit_events {
        uuid id PK
        uuid actor_id
        string action
        string outcome
        timestamp occurred_at
    }
```

Linea continua: chiave esterna reale (associazione JPA dentro lo stesso
modulo). Linea tratteggiata: riferimento per UUID senza vincolo nel database,
tra moduli diversi (ADR-003) o tra tabelle dello stesso modulo senza
associazione JPA. Le tabelle mostrano solo le colonne principali; manca
`municipalities` (dataset ISTAT dei comuni, chiave = codice ISTAT). Le chiavi
sono UUID. I campi personali di `recipients` e `quarterly_reports` sono
cifrati dall'applicazione (ADR-027). I file stanno in `stored_files` e
`stored_file_contents` come `bytea`, non sul filesystem (ADR-031).

## 7. Cicli di vita

### 7.1 Richiesta di servizio

```mermaid
stateDiagram-v2
    classDef finale stroke-width:3px,font-weight:bold
    [*] --> IN_ATTESA: OPT crea la richiesta
    IN_ATTESA --> PROGRAMMATA: erogatore accetta l'incarico
    IN_ATTESA --> RIFIUTATA: Banco rifiuta
    IN_ATTESA --> ANNULLATA: OPT o Banco annulla
    PROGRAMMATA --> IN_ATTESA: erogatore rinuncia (ADR-032)
    PROGRAMMATA --> ANNULLATA: OPT o Banco annulla
    PROGRAMMATA --> COMPLETATA: esito registrato (erogata o non erogata)
    class RIFIUTATA, ANNULLATA, COMPLETATA finale
```

In questa sezione gli stati con il bordo spesso sono finali. Un incarico
rifiutato o scaduto lascia la richiesta `IN_ATTESA`: il Banco può proporla a
un altro erogatore.

### 7.2 Incarico

```mermaid
stateDiagram-v2
    classDef finale stroke-width:3px,font-weight:bold
    [*] --> PROPOSTO: Banco propone l'incarico
    PROPOSTO --> ACCETTATO: erogatore accetta (prenota lo slot, ADR-020)
    PROPOSTO --> RIFIUTATO: erogatore rifiuta
    PROPOSTO --> SCADUTO: nessuna risposta (ADR-035)
    PROPOSTO --> RITIRATO: richiesta rifiutata o annullata
    ACCETTATO --> RITIRATO: richiesta annullata
    ACCETTATO --> RINUNCIATO: erogatore rinuncia
    ACCETTATO --> EROGATA: esito positivo
    ACCETTATO --> NON_EROGATA: esito negativo
    class RIFIUTATO, SCADUTO, RITIRATO, RINUNCIATO, EROGATA, NON_EROGATA finale
```

### 7.3 Scheda trimestrale dell'operatore

```mermaid
stateDiagram-v2
    classDef finale stroke-width:3px,font-weight:bold
    [*] --> BOZZA: l'operatore apre la scheda
    BOZZA --> INVIATA: invio entro 15 giorni dalla fine del trimestre
    INVIATA --> APPROVATA: Banco approva
    INVIATA --> RIFIUTATA: Banco rifiuta con motivazione
    RIFIUTATA --> INVIATA: correzione e nuovo invio
    class APPROVATA finale
```

### 7.4 Report sintetico delle OPT

```mermaid
stateDiagram-v2
    [*] --> BOZZA
    BOZZA --> INVIATA: invio entro 7 giorni dalla fine del trimestre
    INVIATA --> INVIATA: nuovo invio nella finestra (aggiorna i valori)
```

### 7.5 Job di export

```mermaid
stateDiagram-v2
    classDef finale stroke-width:3px,font-weight:bold
    [*] --> IN_CORSO: il Banco chiede l'export
    IN_CORSO --> PRONTO: file generato
    IN_CORSO --> FALLITO: errore
    class PRONTO, FALLITO finale
```

## 8. Flussi principali

### 8.1 Richiesta di servizio e assegnazione sequenziale

```mermaid
sequenceDiagram
    actor Req as OPT richiedente
    actor Banco
    actor Erog as Erogatore (OPT o operatore)
    participant R as requests
    participant O as organizations
    Req->>R: crea la richiesta (misura, tipo di beneficiario, componenti)
    Banco->>R: cerca gli erogatori
    R->>O: erogatori della misura, disponibilità, distanze
    O-->>R: erogatori e distanze
    R-->>Banco: candidati ordinati per distanza
    Banco->>R: propone l'incarico a un candidato
    R->>Erog: notifica nell'app (badge)
    alt accetta
        Erog->>R: accetta (slot prenotato, ADR-020)
        R-->>Req: appuntamento visibile
    else rifiuta o non risponde
        Erog->>R: rifiuta (oppure l'incarico scade, ADR-035)
        R-->>Banco: richiesta di nuovo da assegnare
        Banco->>R: propone l'incarico a un altro candidato
    end
```

### 8.2 Scheda trimestrale dell'operatore ed export

```mermaid
sequenceDiagram
    actor Op as Operatore
    actor Banco
    participant Q as reporting
    participant W as ReportExportWorker (@Async)
    participant F as files
    Op->>Q: compila le sezioni (bozza sul server, regole nel dominio)
    Op->>Q: invia entro 15 giorni dalla fine del trimestre
    Banco->>Q: apre la scheda
    alt approva
        Banco->>Q: approva
        Banco->>Q: chiede l'export del trimestre
        Q->>W: job salvato + evento dopo il commit
        W->>Q: legge a pagine le schede APPROVATE
        W->>F: salva il file CSV/XLSX (bytea)
        W-->>Banco: job PRONTO, file scaricabile
    else rifiuta
        Banco->>Q: rifiuta (motivazione obbligatoria)
        Q-->>Op: scheda di nuovo modificabile, poi nuovo invio
    end
```

### 8.3 Report sintetico delle OPT (US #143, ADR-034)

```mermaid
sequenceDiagram
    actor Ent as OPT
    participant Q as reporting (OptQuarterlyReportService)
    participant O as organizations (storico delle offerte)
    actor Banco
    Ent->>Q: apre il report di un trimestre aperto
    Q->>O: misure offerte nel trimestre (correnti e storico)
    O-->>Q: righe per misura (nome salvato, anche le misure tolte da chiudere a 0)
    Ent->>Q: totali per misura (+ fasce d'età facoltative: 4 fasce, somma = totale)
    Ent->>Q: invia con la casella di conferma
    Q-->>Ent: ricevuta (numero assegnato al primo invio, data dell'ultimo invio)
    Banco->>Q: elenco e dettaglio dei report
    Q-->>Banco: valori correnti (un nuovo invio sovrascrive, nessuno storico degli invii)
    Note over Ent,Q: dopo 7 giorni dalla fine del trimestre: sola lettura
```
