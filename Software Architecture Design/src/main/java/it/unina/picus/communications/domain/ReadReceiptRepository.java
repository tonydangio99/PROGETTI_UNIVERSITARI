package it.unina.picus.communications.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReadReceiptRepository {
    void save(ReadReceipt receipt);
    void saveAll(List<ReadReceipt> receipts);
    List<ReadReceipt> findByCommunicationId(UUID communicationId);
    /** The receipt of one recipient for one communication: the object-level check of ADR-012. */
    Optional<ReadReceipt> findByCommunicationIdAndRecipientId(UUID communicationId, UUID recipientId);
    List<ReadReceipt> findByRecipientId(UUID recipientId);
    long countByRecipientIdAndStatus(UUID recipientId, ReceiptStatus status);
}
