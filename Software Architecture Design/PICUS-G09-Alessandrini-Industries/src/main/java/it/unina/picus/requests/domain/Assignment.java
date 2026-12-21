package it.unina.picus.requests.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

/**
 * Incarico proposto dal Banco ad un erogatore (OPT o Operatore) per una ServiceRequest (ADR-017).
 * Tutte le transizioni passano dalla radice dell'aggregato ServiceRequest.
 */
public class Assignment {

    /** Lunghezza massima della motivazione dell'erogatore, come la colonna del database. */
    public static final int MAX_REASON_LENGTH = 255;

    private final UUID id;
    private final UUID providerId;
    private AssignmentStatus status;
    private AppointmentDetails appointment;
    private final Instant proposedAt;
    private Instant respondedAt;
    /**
     * Motivazione dell'erogatore: rifiuto della proposta (US#68), rinuncia (US#90) o mancata erogazione (US#92);
     * per una proposta scaduta, il motivo della scadenza (ADR-035).
     */
    private String providerReason;
    /** Momento in cui l'incarico è stato chiuso: rifiuto (US#68), rinuncia (US#90), esito (US#92) o scadenza (ADR-035). */
    private Instant closedAt;
    /** US#92, ADR-032: misura attiva del catalogo suggerita dall'erogatore come passo successivo (facoltativa). */
    private UUID suggestedMeasureId;

    public Assignment(UUID id,
                      UUID providerId,
                      AssignmentStatus status,
                      AppointmentDetails appointment,
                      Instant proposedAt,
                      Instant respondedAt) {
        this(id, providerId, status, appointment, proposedAt, respondedAt, null, null);
    }

    public Assignment(UUID id,
                      UUID providerId,
                      AssignmentStatus status,
                      AppointmentDetails appointment,
                      Instant proposedAt,
                      Instant respondedAt,
                      String providerReason,
                      Instant closedAt) {
        this(id, providerId, status, appointment, proposedAt, respondedAt, providerReason, closedAt, null);
    }

    public Assignment(UUID id,
                      UUID providerId,
                      AssignmentStatus status,
                      AppointmentDetails appointment,
                      Instant proposedAt,
                      Instant respondedAt,
                      String providerReason,
                      Instant closedAt,
                      UUID suggestedMeasureId) {
        this.id = Objects.requireNonNull(id, "L'id dell'incarico è obbligatorio");
        this.providerId = Objects.requireNonNull(providerId, "L'erogatore dell'incarico è obbligatorio");
        this.status = Objects.requireNonNull(status, "Lo stato dell'incarico è obbligatorio");
        this.appointment = appointment;
        this.proposedAt = Objects.requireNonNull(proposedAt, "La data di proposta è obbligatoria");
        this.respondedAt = respondedAt;
        this.providerReason = providerReason;
        this.closedAt = closedAt;
        this.suggestedMeasureId = suggestedMeasureId;
    }

    static Assignment proposed(UUID providerId, Instant now) {
        return new Assignment(UUID.randomUUID(), providerId, AssignmentStatus.PROPOSTO, null, now, null);
    }

    void accept(AppointmentDetails details, Instant now) {
        Objects.requireNonNull(details, "I dati dell'appuntamento sono obbligatori");
        Objects.requireNonNull(now);
        if (status != AssignmentStatus.PROPOSTO) {
            throw new IllegalStateException("Solo un incarico proposto può essere accettato");
        }
        this.status = AssignmentStatus.ACCETTATO;
        this.appointment = details;
        this.respondedAt = now;
    }

    /**
     * US#68: l'erogatore rifiuta l'incarico proposto.
     * La motivazione è obbligatoria e viene conservata per lo storico del Banco (come per la rinuncia, US#90).
     */
    void decline(String reason, Instant now) {
        Objects.requireNonNull(now);
        String trimmed = requireReason(reason, "La motivazione del rifiuto è obbligatoria");
        if (status != AssignmentStatus.PROPOSTO) {
            throw new IllegalStateException("Solo un incarico proposto può essere rifiutato");
        }
        this.status = AssignmentStatus.RIFIUTATO;
        this.providerReason = trimmed;
        this.respondedAt = now;
        this.closedAt = now;
    }

    void withdraw(Instant now) {
        Objects.requireNonNull(now);
        if (status != AssignmentStatus.PROPOSTO && status != AssignmentStatus.ACCETTATO) {
            throw new IllegalStateException("Solo un incarico attivo può essere ritirato");
        }
        this.status = AssignmentStatus.RITIRATO;
        this.respondedAt = now;
    }

    /**
     * US#90, ADR-032: l'erogatore rinuncia a un incarico accettato prima dell'inizio dell'appuntamento.
     * La motivazione è obbligatoria e viene conservata per lo storico del Banco.
     */
    void renounce(String reason, Instant now, ZoneId zone) {
        Objects.requireNonNull(now);
        Objects.requireNonNull(zone);
        String trimmed = requireReason(reason, "La motivazione della rinuncia è obbligatoria");
        if (status != AssignmentStatus.ACCETTATO) {
            throw new IllegalStateException("Si può rinunciare solo a un incarico accettato");
        }
        if (!appointmentNotStartedAt(now, zone)) {
            throw new IllegalStateException("L'appuntamento è già iniziato: non è più possibile rinunciare all'incarico");
        }
        this.status = AssignmentStatus.RINUNCIATO;
        this.providerReason = trimmed;
        this.closedAt = now;
    }

    /**
     * US#92, ADR-032: dopo la fine dell'appuntamento l'erogatore chiude l'incarico come {@code EROGATA}
     * o {@code NON_EROGATA}. Se non erogata la motivazione è obbligatoria; la misura suggerita è facoltativa.
     */
    void recordOutcome(AssignmentStatus outcome, String reason, UUID suggestedMeasureId, Instant now, ZoneId zone) {
        Objects.requireNonNull(now);
        Objects.requireNonNull(zone);
        if (outcome != AssignmentStatus.EROGATA && outcome != AssignmentStatus.NON_EROGATA) {
            throw new IllegalArgumentException("Indica se la misura è stata erogata oppure no");
        }
        String motivation = null;
        if (outcome == AssignmentStatus.NON_EROGATA) {
            motivation = requireReason(reason, "La motivazione è obbligatoria se la misura non è stata erogata");
        }
        if (status != AssignmentStatus.ACCETTATO) {
            throw new IllegalStateException("Si può registrare l'esito solo di un incarico accettato");
        }
        if (!appointmentEndedAt(now, zone)) {
            throw new IllegalStateException("L'esito si registra dopo la fine dell'appuntamento");
        }
        this.status = outcome;
        this.providerReason = motivation;
        this.suggestedMeasureId = suggestedMeasureId;
        this.closedAt = now;
    }

    /** US#92: vero se l'erogatore può registrare l'esito (incarico accettato e appuntamento terminato). */
    public boolean isOutcomeRecordableAt(Instant now, ZoneId zone) {
        return status == AssignmentStatus.ACCETTATO && appointmentEndedAt(now, zone);
    }

    /** US#92: vero se l'incarico è accettato ma l'appuntamento non è ancora finito (esito non ancora registrabile). */
    public boolean isAwaitingOutcomeAt(Instant now, ZoneId zone) {
        return status == AssignmentStatus.ACCETTATO && !appointmentEndedAt(now, zone);
    }

    /** US#92: vero se l'incarico è stato chiuso con un esito (erogata o non erogata). */
    public boolean isCompleted() {
        return status == AssignmentStatus.EROGATA || status == AssignmentStatus.NON_EROGATA;
    }

    /** L'appuntamento è finito quando l'orario di fine è passato (o è proprio adesso). */
    private boolean appointmentEndedAt(Instant now, ZoneId zone) {
        if (appointment == null) {
            return false;
        }
        Instant end = LocalDateTime.of(appointment.date(), appointment.endTime()).atZone(zone).toInstant();
        return !now.isBefore(end);
    }

    /** US#90: vero se l'erogatore può ancora rinunciare (incarico accettato e appuntamento non iniziato). */
    public boolean isRenounceableAt(Instant now, ZoneId zone) {
        return status == AssignmentStatus.ACCETTATO && appointmentNotStartedAt(now, zone);
    }

    private boolean appointmentNotStartedAt(Instant now, ZoneId zone) {
        if (appointment == null) {
            return false;
        }
        Instant start = LocalDateTime.of(appointment.date(), appointment.startTime()).atZone(zone).toInstant();
        return now.isBefore(start);
    }

    private static String requireReason(String reason, String blankMessage) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(blankMessage);
        }
        String trimmed = reason.trim();
        if (trimmed.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("La motivazione non può superare i " + MAX_REASON_LENGTH + " caratteri");
        }
        return trimmed;
    }

    /**
     * ADR-035: vero se l'incarico è ancora PROPOSTO ma ha superato la soglia di timeout.
     */
    public boolean isExpiredAt(Instant now, Duration timeout) {
        Objects.requireNonNull(now);
        Objects.requireNonNull(timeout);
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("Il timeout dell'incarico deve essere positivo");
        }
        return status == AssignmentStatus.PROPOSTO && !now.isBefore(proposedAt.plus(timeout));
    }

    /**
     * ADR-035: chiude l'incarico proposto per mancata risposta entro il timeout configurato.
     */
    void expire(String reason, Instant now) {
        Objects.requireNonNull(now);
        String trimmed = requireReason(reason, "La motivazione della scadenza è obbligatoria");
        if (status != AssignmentStatus.PROPOSTO) {
            throw new IllegalStateException("Solo un incarico proposto può scadere");
        }
        this.status = AssignmentStatus.SCADUTO;
        this.providerReason = trimmed;
        this.closedAt = now;
    }

    public boolean isActive() {
        return status == AssignmentStatus.PROPOSTO || status == AssignmentStatus.ACCETTATO;
    }

    public UUID getId() { return id; }
    public UUID getProviderId() { return providerId; }
    public AssignmentStatus getStatus() { return status; }
    public AppointmentDetails getAppointment() { return appointment; }
    public Instant getProposedAt() { return proposedAt; }
    public Instant getRespondedAt() { return respondedAt; }
    public String getProviderReason() { return providerReason; }
    public Instant getClosedAt() { return closedAt; }
    public UUID getSuggestedMeasureId() { return suggestedMeasureId; }
}
