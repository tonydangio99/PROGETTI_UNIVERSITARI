# Quality scenarios

**1. Configurabilità - Configurabilità del catalogo misure**

Origine nei desiderata: il Banco deve aggiornare il catalogo delle misure e le altre voci soggette a variazione in autonomia, senza l’intervento di uno sviluppatore.

| Source | Stimulus | Environment | Artifact | Response | Response measure |
|---|---|---|---|---|---|
|Amministratore del Banco|Richiesta di aggiungere una nuova misura al catalogo, modificarne una esistente o disattivarla; analogamente per le voci configurabili della scheda trimestrale (tipologia operatore, tipologia contrattuale, area/livello).|Runtime, sistema in normale esecuzione. | La modifica è effettuata da interfaccia gestionale, validata, salvata e resa disponibile a tutti gli utenti senza interruzione del servizio. La rimozione è una disattivazione logica: le richieste già esistenti mantengono il riferimento alla misura.|La modifica è effettuata da interfaccia gestionale, validata, salvata e resa disponibile a tutti gli utenti senza interruzione del servizio. La rimozione è una disattivazione logica: le richieste già esistenti mantengono il riferimento alla misura.|Tempo di modifica < 5 min · 0 righe di codice modificate · 0 riavvii o rilasci · visibile dalla richiesta successiva · 0 effetti collaterali su richieste e rendicontazioni esistenti. |

**Tattiche architetturali**

• Defer binding a runtime - Shared repository: catalogo e voci configurabili memorizzati come dati su database, non nel codice.

• Defer binding a runtime - Interpret parameters: l’interfaccia costruisce elenchi e form leggendo la configurazione attiva

---

**2. Sicurezza - Isolamento dei dati tra OPT**

Origine nei desiderata: ogni OPT o Operatore deve vedere soltanto i propri dati

| Source | Stimulus | Environment | Artifact | Response | Response measure |
|---|---|---|---|---|---|
|OPT o Operatore (Utente A), curioso o malintenzionato.| Tenta di leggere o modificare informazioni di un altro utente (Utente B) manipolando l’identificativo nell’URL o nella chiamata API.|Runtime, sistema in normale esecuzione.|Dati di Utente B e servizio di gestione richieste.|Il sistema verifica su ogni operazione che la risorsa appartenga all’Utente B, nega l’accesso con lo stesso errore usato per le risorse inesistenti (404), registra il tentativo e, se ripetuto, avvisa l’amministratore del Banco.|100% dei tentativi non autorizzati respinti (test automatici su tutti gli endpoint) · 0 dati di OPT B nella risposta · log con utente, risorsa, esito e timestamp · notifica all’amministratore dopo 5 tentativi in 10 min|

**Tattiche architetturali**

• Authenticate actors / Authorize actors: controllo di ruolo su ogni richiesta.

• Limit access / Separate entities: ogni query è filtrata per OPT.

• Inform actors / Revoke access: notifica al Banco e possibile sospensione dell’account.

• Maintain audit trail: registrazione dei tentativi negati.

---

**3. Disponibilità - Guasto del server applicativo**

Origine nei desiderata: un fermo occasionale di alcune ore, eccezionalmente di un paio di giorni, non è considerato critico

| Source | Stimulus | Environment | Artifact | Response | Response measure |
|---|---|---|---|---|---|
|Guasto interno (hardware o software) del server applicativo o del database.|Il sistema smette di rispondere (crash).|Operatività normale, fuori dalla finestra di scadenza trimestrale.|Server applicativo e database di richieste e schede.|Il guasto è rilevato automaticamente e il gestore tecnico viene avvisato; gli utenti vedono una pagina di manutenzione; il servizio è ripristinato dall’ultimo backup senza richieste in stato incoerente.|Rilevazione ≤ 5 min · RTO ≤ 8 h lavorative (≤ 48 h in caso eccezionale) · RPO ≤ 1 h · disponibilità mensile ≥ 98% · 0 richieste in stato incoerente.|

**Tattiche architetturali**

• Ping/Echo e Monitor: rilevazione del guasto e notifica.

• Transactions: i cambi di stato delle richieste sono atomici.

• Rollback / ripristino da backup e Cold spare: soluzione economica coerente con la tolleranza del 
committente.

• Graceful degradation: se il servizio email non è disponibile, le notifiche sono accodate (store-and-forward) e il flusso richieste prosegue.

---

**4. Performance - Picco alla scadenza trimestrale**

Origine nei desiderata: sono previsti picchi in prossimità delle scadenze trimestrali, che non devono compromettere la gestione ordinaria delle richieste.

| Source | Stimulus | Environment | Artifact | Response | Response measure |
|---|---|---|---|---|---|
|Operatori interni ed esterni.|Fino a 100 utenti contemporanei compilano e inviano la scheda trimestrale, mentre le OPT continuano a inviare richieste. |Carico di picco, ultime 48 h prima della scadenza. |Sistema PICUS (servizio schede e servizio richieste).|Tutte le schede sono accettate e salvate; le operazioni sulle richieste non subiscono rallentamenti percepibili; gli export sono elaborati in background.|Invio scheda: 95° percentile ≤ 2 s · operazioni sulle richieste: 95° percentile ≤ 1 s (degrado ≤ 20% rispetto al carico normale) · errori < 1% · 0 schede perse.|

**Tattiche architetturali**

• Introduce concurrency e Bound queue sizes: invii accodati anziché rifiutati.

• Prioritize events: le operazioni interattive hanno priorità su export e report.

• Bulkhead: risorse separate tra rendicontazione e gestione richieste.

• Increase resources: scaling orizzontale se necessario

---

**5. Usabilità — Compilazione della scheda trimestrale**

Origine nei desiderata: ogni operatore deve poter compilare e inviare al Banco la scheda trimestrale; il committente chiede di valutare come prevenire errori e incoerenze nella compilazione.

| Source | Stimulus | Environment | Artifact | Response | Response measure |
|---|---|---|---|---|---|
|Operatore (interno o esterno) con familiarità digitale media o bassa, alla fine del trimestre.|Vuole compilare e inviare la scheda del trimestre alla fine dello stesso.|Runtime, ultime due settimane prima della scadenza, nessuna formazione preventiva. |Interfaccia del flusso «Scheda trimestrale» (smartphone e PC). |Il sistema divide la scheda in sezioni guidate, precompila i dati anagrafici e contrattuali del trimestre precedente e salva automaticamente una bozza. Segnala subito sul campo le incoerenze, per esempio una ripartizione per genere che non corrisponde al totale dei destinatari. Prima dell’invio mostra un riepilogo da confermare e dopo l’invio rilascia una ricevuta con data e ora. |Test con 5–8 operatori reali: ≥ 90% invia la scheda senza aiuto · tempo medio ≤ 15 min con dati precompilati · 100% delle bozze riprese senza perdita di dati · 0 schede inviate con totali incoerenti · punteggio SUS ≥ 70.|

**Tattiche architetturali**

• Support user initiative — Pause/Resume: salvataggio automatico in bozza e ripresa da qualsiasi dispositivo.

• Support user initiative — Cancel/Undo: modifica delle sezioni prima dell’invio.

• Support system initiative — Maintain user model: precompilazione dei dati stabili dell’operatore dal trimestre precedente.

• Support system initiative — Maintain task model: sezioni guidate, controlli di coerenza sui totali, riepilogo prima dell’invio.

• Separate the user interface: interfaccia responsive indipendente dalla logica applicativa.

Le categorie di interesse dei destinatari possono sovrapporsi (Appendice B): il controllo di coerenza si applica solo alle ripartizioni esclusive, cioè genere ed età.

---

**6. Privacy — Protezione dei dati personali nella scheda trimestrale**

Origine nei desiderata: la scheda contiene dati personali e amministrativi dell’operatore e dati aggregati sui destinatari, quindi richiede adeguate misure di protezione; i destinatari devono comparire solo come conteggi aggregati.

| Source | Stimulus | Environment | Artifact | Response | Response measure |
|---|---|---|---|---|---|
|Persona con accesso tecnico ma non autorizzata al trattamento, per esempio un addetto alla manutenzione o un terzo che ottiene una copia del backup.|Legge direttamente il database o un file di backup per estrarre dati personali.|Operatività normale|Database e relativi backup.|I dati personali dell’utente risultano cifrati e illeggibili senza una chiave conservata separatamente dal database. Nell’applicazione questi dati sono visibili in chiaro solo all’operatore che li ha inseriti e all’Amministratore del Banco.|100% dei campi personali cifrati nel database e nei backup · 0 dati personali leggibili da un dump senza chiave · 0 accessi ai dati personali da parte di OPT e di altri operatori (test automatici) · 0 campi individuali sui destinatari nello schema dati.|


**Tattiche architetturali**

• Encrypt data: cifratura dei campi personali sul database e nei backup, con chiavi conservate separatamente.

• Limit access: dati in chiaro solo per il titolare e per l’Amministratore del Banco.

• Minimizzazione dei dati / privacy by design (GDPR art. 25): solo conteggi aggregati sui destinatari.

I tempi di conservazione e cancellazione delle schede restano da definire con il responsabile privacy (§7 dei desiderata).
