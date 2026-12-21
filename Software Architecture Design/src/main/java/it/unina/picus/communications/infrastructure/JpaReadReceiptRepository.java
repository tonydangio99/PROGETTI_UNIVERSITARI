package it.unina.picus.communications.infrastructure;

import it.unina.picus.communications.domain.ReadReceipt;
import it.unina.picus.communications.domain.ReadReceiptRepository;
import it.unina.picus.communications.domain.ReceiptStatus;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JpaReadReceiptRepository implements ReadReceiptRepository {

    private final SpringDataReadReceiptRepository springData;

    JpaReadReceiptRepository(SpringDataReadReceiptRepository springData) {
        this.springData = springData;
    }

    @Override
    public void save(ReadReceipt receipt) {
        springData.save(toEntity(receipt));
    }

    @Override
    public void saveAll(List<ReadReceipt> receipts) {
        springData.saveAll(receipts.stream().map(JpaReadReceiptRepository::toEntity).toList());
    }

    @Override
    public List<ReadReceipt> findByCommunicationId(UUID communicationId) {
        return springData.findByCommunicationId(communicationId).stream()
                .map(JpaReadReceiptRepository::toDomain)
                .toList();
    }

    @Override
    public Optional<ReadReceipt> findByCommunicationIdAndRecipientId(UUID communicationId, UUID recipientId) {
        return springData.findByCommunicationIdAndRecipientId(communicationId, recipientId)
                .map(JpaReadReceiptRepository::toDomain);
    }

    @Override
    public List<ReadReceipt> findByRecipientId(UUID recipientId) {
        return springData.findByRecipientId(recipientId).stream()
                .map(JpaReadReceiptRepository::toDomain)
                .toList();
    }

    @Override
    public long countByRecipientIdAndStatus(UUID recipientId, ReceiptStatus status) {
        return springData.countByRecipientIdAndStatus(recipientId, status);
    }

    private static ReadReceiptEntity toEntity(ReadReceipt r) {
        return new ReadReceiptEntity(r.getId(), r.getCommunicationId(), r.getRecipientId(),
                r.getStatus(), r.getReadAt());
    }

    private static ReadReceipt toDomain(ReadReceiptEntity e) {
        return new ReadReceipt(e.getId(), e.getCommunicationId(), e.getRecipientId(),
                e.getStatus(), e.getReadAt());
    }
}
