package it.unina.picus.requests.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Aggregate root della richiesta di servizio (ADR-016, ADR-017, ADR-018).
 * Contiene gli incarichi verso gli erogatori e garantisce atomicamente tutte le invarianti.
 */
public class ServiceRequest {

    private final UUID id;
    private final UUID requesterId;
    private final UUID measureId;
    private final BeneficiaryType beneficiaryType;
    private final Integer householdSize;
    private final String details;
    private RequestStatus status;
    private String rejectionReason;
    private final Instant createdAt;
    private Instant lastStatusChangeAt;
    private Instant requesterSeenAt;
    private Instant updatedAt;
    private final List<Assignment> assignments;
    private final Long version;

    public ServiceRequest(UUID id,
                          UUID requesterId,
                          UUID measureId,
                          BeneficiaryType beneficiaryType,
                          Integer householdSize,
                          RequestStatus status,
                          String rejectionReason,
                          Instant createdAt,
                          Instant lastStatusChangeAt,
                          Instant requesterSeenAt,
                          Instant updatedAt,
                          List<Assignment> assignments,
                          Long version) {
        this(id, requesterId, measureId, beneficiaryType, householdSize, null, status, rejectionReason,
                createdAt, lastStatusChangeAt, requesterSeenAt, updatedAt, assignments, version);
    }

    public ServiceRequest(UUID id,
                          UUID requesterId,
                          UUID measureId,
                          BeneficiaryType beneficiaryType,
                          Integer householdSize,
                          String details,
                          RequestStatus status,
                          String rejectionReason,
                          Instant createdAt,
                          Instant lastStatusChangeAt,
                          Instant requesterSeenAt,
                          Instant updatedAt,
                          List<Assignment> assignments,
                          Long version) {
        this.id = Objects.requireNonNull(id, "L'id della richiesta è obbligatorio");
        this.requesterId = Objects.requireNonNull(requesterId, "La OPT richiedente è obbligatoria");
        this.measureId = Objects.requireNonNull(measureId, "La misura è obbligatoria");
        this.beneficiaryType = Objects.requireNonNull(beneficiaryType, "Il tipo di beneficiario è obbligatorio");
        this.householdSize = normalizeHouseholdSize(beneficiaryType, householdSize);
        this.details = normalizeDetails(details);
        this.status = Objects.requireNonNull(status, "Lo stato della richiesta è obbligatorio");
        this.rejectionReason = rejectionReason;
        this.createdAt = Objects.requireNonNull(createdAt, "La data di invio è obbligatoria");
        this.lastStatusChangeAt = Objects.requireNonNull(lastStatusChangeAt, "La data ultimo cambio stato è obbligatoria");
        this.requesterSeenAt = Objects.requireNonNull(requesterSeenAt, "La data ultima lettura OPT è obbligatoria");
        this.updatedAt = Objects.requireNonNull(updatedAt, "La data di aggiornamento è obbligatoria");
        this.assignments = new ArrayList<>(assignments != null ? assignments : List.of());
        this.version = version;
    }

    /** US#11: la OPT richiedente invia una nuova richiesta in stato IN_ATTESA. */
    public static ServiceRequest submit(UUID requesterId,
                                        UUID measureId,
                                        BeneficiaryType beneficiaryType,
                                        Integer householdSize,
                                        Instant now) {
        return submit(requesterId, measureId, beneficiaryType, householdSize, null, now);
    }

    /** US#11: la OPT richiedente invia una nuova richiesta in stato IN_ATTESA con eventuali dettagli facoltativi. */
    public static ServiceRequest submit(UUID requesterId,
                                        UUID measureId,
                                        BeneficiaryType beneficiaryType,
                                        Integer householdSize,
                                        String details,
                                        Instant now) {
        Objects.requireNonNull(now);
        return new ServiceRequest(
                UUID.randomUUID(),
                requesterId,
                measureId,
                beneficiaryType,
                householdSize,
                details,
                RequestStatus.IN_ATTESA,
                null,
                now,
                now,
                now,
                now,
                List.of(),
                null
        );
    }

    /** US#38 (Banco): propone la richiesta a un erogatore creando un incarico PROPOSTO. */
    public Assignment assignTo(UUID providerId, Instant now) {
        Objects.requireNonNull(providerId, "L'erogatore è obbligatorio");
        Objects.requireNonNull(now);
        if (status != RequestStatus.IN_ATTESA) {
            throw new IllegalStateException("Solo le richieste in attesa possono essere proposte a un erogatore");
        }
        if (hasActiveAssignment()) {
            throw new IllegalStateException("La richiesta ha già un incarico attivo");
        }
        Assignment assignment = Assignment.proposed(providerId, now);
        assignments.add(assignment);
        this.updatedAt = now;
        return assignment;
    }

    /** US#38: vero se il Banco può proporre ora la richiesta a un erogatore (stesse regole di {@link #assignTo}). */
    public boolean isAssignable() {
        return status == RequestStatus.IN_ATTESA && !hasActiveAssignment();
    }

    /** US#21 (Erogatore): accetta l'incarico e fissa l'appuntamento; la richiesta passa a PROGRAMMATA. */
    public void acceptAssignment(UUID assignmentId, AppointmentDetails details, Instant now) {
        Objects.requireNonNull(assignmentId);
        Objects.requireNonNull(details, "I dati dell'appuntamento sono obbligatori");
        Objects.requireNonNull(now);
        if (status != RequestStatus.IN_ATTESA) {
            throw new IllegalStateException("La richiesta non è più in attesa");
        }
        Assignment assignment = requireAssignment(assignmentId);
        assignment.accept(details, now);
        this.status = RequestStatus.PROGRAMMATA;
        this.lastStatusChangeAt = now;
        this.updatedAt = now;
    }

    /**
     * US#68 (Erogatore): rifiuta l'incarico proposto con motivazione obbligatoria,
     * conservata nello storico che il Banco consulta.
     * La richiesta resta IN_ATTESA e lastStatusChangeAt non cambia (ADR-017, ADR-018).
     */
    public void declineAssignment(UUID assignmentId, String reason, Instant now) {
        Objects.requireNonNull(assignmentId);
        Objects.requireNonNull(now);
        if (status != RequestStatus.IN_ATTESA) {
            throw new IllegalStateException("La richiesta non è più in attesa");
        }
        Assignment assignment = requireAssignment(assignmentId);
        assignment.decline(reason, now);
        this.updatedAt = now;
    }

    /**
     * US#90, US#93, ADR-032 (Erogatore): rinuncia a un incarico già accettato prima dell'inizio dell'appuntamento.
     * L'incarico passa a RINUNCIATO con la motivazione e la richiesta torna IN_ATTESA,
     * così il Banco può riassegnarla a un altro erogatore. Lo slot va liberato dal chiamante (ADR-020).
     */
    public void renounceAssignment(UUID assignmentId, String reason, Instant now, ZoneId zone) {
        Objects.requireNonNull(assignmentId);
        Objects.requireNonNull(now);
        if (status != RequestStatus.PROGRAMMATA) {
            throw new IllegalStateException("Si può rinunciare solo a una richiesta programmata");
        }
        Assignment assignment = requireAssignment(assignmentId);
        assignment.renounce(reason, now, zone);
        this.status = RequestStatus.IN_ATTESA;
        this.lastStatusChangeAt = now;
        this.updatedAt = now;
    }

    /**
     * ADR-035: chiude per scadenza un incarico PROPOSTO che non ha ricevuto risposta entro il timeout.
     * La richiesta resta IN_ATTESA e, priva di incarichi attivi, torna riassegnabile dal Banco.
     */
    public void expireAssignment(UUID assignmentId, String reason, Instant now) {
        Objects.requireNonNull(assignmentId);
        Objects.requireNonNull(now);
        if (status != RequestStatus.IN_ATTESA) {
            throw new IllegalStateException("Solo le richieste in attesa possono avere incarichi in scadenza");
        }
        Assignment assignment = requireAssignment(assignmentId);
        assignment.expire(reason, now);
        this.updatedAt = now;
    }

    /**
     * US#93 (ADR-032, ADR-035): richiesta tornata in attesa dopo rifiuto, rinuncia o scadenza di un incarico,
     * che il Banco deve inoltrare a un nuovo erogatore. Una richiesta annullata non è mai riassegnabile.
     */
    public boolean isAwaitingReassignment() {
        return isAssignable() && assignments.stream()
                .anyMatch(a -> a.getStatus() == AssignmentStatus.RIFIUTATO
                        || a.getStatus() == AssignmentStatus.RINUNCIATO
                        || a.getStatus() == AssignmentStatus.SCADUTO);
    }

    /** US#93, ADR-032: vero se la richiesta è tornata in attesa dopo la rinuncia dell'erogatore. */
    public boolean isAwaitingReassignmentAfterRenounce() {
        return status == RequestStatus.IN_ATTESA
                && !hasActiveAssignment()
                && assignments.stream().anyMatch(a -> a.getStatus() == AssignmentStatus.RINUNCIATO);
    }

    /** US#39 (Banco): rifiuta la richiesta con motivazione obbligatoria e ritira l'eventuale incarico PROPOSTO. */
    public void reject(String reason, Instant now) {
        Objects.requireNonNull(now);
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("La motivazione del rifiuto è obbligatoria");
        }
        if (status != RequestStatus.IN_ATTESA) {
            throw new IllegalStateException("Solo le richieste in attesa possono essere rifiutate");
        }
        assignments.stream()
                .filter(a -> a.getStatus() == AssignmentStatus.PROPOSTO)
                .forEach(a -> a.withdraw(now));
        this.status = RequestStatus.RIFIUTATA;
        this.rejectionReason = reason.trim();
        this.lastStatusChangeAt = now;
        this.updatedAt = now;
    }

    /** US#29 (Banco o OPT richiedente): annulla la richiesta prima dell'erogazione e ritira l'incarico attivo. */
    public void cancel(Instant now) {
        Objects.requireNonNull(now);
        if (status != RequestStatus.IN_ATTESA && status != RequestStatus.PROGRAMMATA) {
            throw new IllegalStateException("La richiesta non può essere annullata nello stato corrente");
        }
        assignments.stream()
                .filter(Assignment::isActive)
                .forEach(a -> a.withdraw(now));
        this.status = RequestStatus.ANNULLATA;
        this.lastStatusChangeAt = now;
        this.updatedAt = now;
    }

    /**
     * US#92, ADR-032: dopo la fine dell'appuntamento l'erogatore registra l'esito dell'incarico accettato
     * ({@code EROGATA} o {@code NON_EROGATA}); in entrambi i casi la richiesta diventa {@code COMPLETATA}.
     */
    public void recordOutcome(UUID assignmentId,
                              AssignmentStatus outcome,
                              String reason,
                              UUID suggestedMeasureId,
                              Instant now,
                              ZoneId zone) {
        Objects.requireNonNull(now);
        if (status != RequestStatus.PROGRAMMATA) {
            throw new IllegalStateException("L'esito si registra solo per una richiesta programmata");
        }
        requireAssignment(assignmentId).recordOutcome(outcome, reason, suggestedMeasureId, now, zone);
        this.status = RequestStatus.COMPLETATA;
        this.lastStatusChangeAt = now;
        this.updatedAt = now;
    }

    /** US#92: l'incarico chiuso con un esito (erogata o non erogata), se c'è. */
    public Optional<Assignment> completedAssignment() {
        return assignments.stream().filter(Assignment::isCompleted).findFirst();
    }

    /** Segna la richiesta programmata come completata (ADR-017). */
    public void complete(Instant now) {
        Objects.requireNonNull(now);
        if (status != RequestStatus.PROGRAMMATA) {
            throw new IllegalStateException("Solo le richieste programmate possono essere completate");
        }
        this.status = RequestStatus.COMPLETATA;
        this.lastStatusChangeAt = now;
        this.updatedAt = now;
    }

    /**
     * ADR-018: aggiorna requesterSeenAt in lettura in modo idempotente (schema markRead di ADR-009).
     *
     * @return true se la richiesta aveva aggiornamenti non ancora visti ed è stata segnata come vista
     */
    public boolean markSeenByRequester(Instant now) {
        Objects.requireNonNull(now);
        if (!hasUnseenUpdate()) {
            return false;
        }
        this.requesterSeenAt = now;
        return true;
    }

    public boolean hasUnseenUpdate() {
        return lastStatusChangeAt.isAfter(requesterSeenAt);
    }

    public Optional<AppointmentDetails> acceptedAppointment() {
        return assignments.stream()
                .filter(a -> a.getStatus() == AssignmentStatus.ACCETTATO)
                .map(Assignment::getAppointment)
                .filter(Objects::nonNull)
                .findFirst();
    }

    public Optional<Assignment> findAssignment(UUID assignmentId) {
        return assignments.stream()
                .filter(a -> a.getId().equals(assignmentId))
                .findFirst();
    }

    private Assignment requireAssignment(UUID assignmentId) {
        return findAssignment(assignmentId)
                .orElseThrow(() -> new IllegalStateException("Incarico non trovato nella richiesta"));
    }

    private boolean hasActiveAssignment() {
        return assignments.stream().anyMatch(Assignment::isActive);
    }

    private static Integer normalizeHouseholdSize(BeneficiaryType type, Integer size) {
        if (type == BeneficiaryType.PERSONA) {
            return null;
        }
        if (size != null && size < 1) {
            throw new IllegalArgumentException("Il numero di componenti del nucleo deve essere almeno 1");
        }
        return size;
    }

    private static String normalizeDetails(String details) {
        if (details == null || details.isBlank()) {
            return null;
        }
        String trimmed = details.trim();
        if (trimmed.length() > 1000) {
            throw new IllegalArgumentException("I dettagli non possono superare i 1000 caratteri");
        }
        return trimmed;
    }

    public UUID getId() { return id; }
    public UUID getRequesterId() { return requesterId; }
    public UUID getMeasureId() { return measureId; }
    public BeneficiaryType getBeneficiaryType() { return beneficiaryType; }
    public Integer getHouseholdSize() { return householdSize; }
    public String getDetails() { return details; }
    public RequestStatus getStatus() { return status; }
    public String getRejectionReason() { return rejectionReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastStatusChangeAt() { return lastStatusChangeAt; }
    public Instant getRequesterSeenAt() { return requesterSeenAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<Assignment> getAssignments() { return Collections.unmodifiableList(assignments); }
    public Long getVersion() { return version; }
}
