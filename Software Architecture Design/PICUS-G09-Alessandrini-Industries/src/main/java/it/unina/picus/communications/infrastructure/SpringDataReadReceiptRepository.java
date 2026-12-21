package it.unina.picus.communications.infrastructure;

import it.unina.picus.communications.domain.ReceiptStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataReadReceiptRepository extends JpaRepository<ReadReceiptEntity, UUID> {
    List<ReadReceiptEntity> findByCommunicationId(UUID communicationId);
    Optional<ReadReceiptEntity> findByCommunicationIdAndRecipientId(UUID communicationId, UUID recipientId);
    List<ReadReceiptEntity> findByRecipientId(UUID recipientId);
    long countByRecipientIdAndStatus(UUID recipientId, ReceiptStatus status);
}
