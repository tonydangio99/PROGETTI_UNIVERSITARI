package it.unina.picus.communications.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunicationRepository {
    void save(Communication communication);
    Optional<Communication> findById(UUID id);
    /** Only tells whether the id exists, without loading the communication (ADR-012). */
    boolean existsById(UUID id);
    List<Communication> findAllOrderBySentAtDesc();
}
