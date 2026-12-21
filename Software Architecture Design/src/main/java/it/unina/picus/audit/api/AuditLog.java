package it.unina.picus.audit.api;

/**
 * Contratto pubblico append-only del modulo {@code audit} (ADR-029), usato dallo strato application
 * di ogni modulo: per esempio nello stesso punto in cui scrive il WARN "Accesso negato" (ADR-012)
 * o al termine di un'esportazione delle schede (#103).
 */
@FunctionalInterface
public interface AuditLog {

    /**
     * Registra l'evento in una transazione separata ({@code REQUIRES_NEW}): resta salvato anche quando
     * la transazione del chiamante viene annullata, per esempio da una {@code NotFoundException}.
     * Un errore del registro non cambia la risposta del chiamante (il 404 resta uniforme).
     */
    void record(AuditEvent event);
}
