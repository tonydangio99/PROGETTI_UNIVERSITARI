package it.unina.picus.requests.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Job periodico che chiude per scadenza gli incarichi proposti senza risposta dell'erogatore (ADR-035).
 */
@Component
public class AssignmentExpirationJob {

    private static final Logger log = LoggerFactory.getLogger(AssignmentExpirationJob.class);

    private final RequestService requestService;

    public AssignmentExpirationJob(RequestService requestService) {
        this.requestService = requestService;
    }

    @Scheduled(fixedDelayString = "${picus.requests.assignment-expiration-interval-ms:60000}")
    public void expireOverdueAssignments() {
        try {
            int expired = requestService.expireOverdueAssignments();
            if (expired > 0) {
                log.info("Scadenza automatica incarichi completata: {} incarichi chiusi", expired);
            }
        } catch (ObjectOptimisticLockingFailureException ex) {
            log.debug("Concorrenza durante la scadenza automatica degli incarichi: verrà ritentata al prossimo ciclo", ex);
        }
    }
}
