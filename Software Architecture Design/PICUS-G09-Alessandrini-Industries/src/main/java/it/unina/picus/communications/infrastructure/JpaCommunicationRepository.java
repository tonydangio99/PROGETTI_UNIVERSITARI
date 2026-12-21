package it.unina.picus.communications.infrastructure;

import it.unina.picus.communications.domain.Communication;
import it.unina.picus.communications.domain.CommunicationRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JpaCommunicationRepository implements CommunicationRepository {

    private final SpringDataCommunicationRepository springData;

    JpaCommunicationRepository(SpringDataCommunicationRepository springData) {
        this.springData = springData;
    }

    @Override
    public void save(Communication c) {
        springData.save(new CommunicationEntity(c.getId(), c.getSubject(), c.getBody(),
                c.getSelectionMode(), c.getSelectionTargetId(), c.getSentAt(), c.getAttachmentFileIds()));
    }

    @Override
    public Optional<Communication> findById(UUID id) {
        return springData.findById(id).map(JpaCommunicationRepository::toDomain);
    }

    @Override
    public boolean existsById(UUID id) {
        return springData.existsById(id);
    }

    @Override
    public List<Communication> findAllOrderBySentAtDesc() {
        return springData.findAllByOrderBySentAtDesc().stream()
                .map(JpaCommunicationRepository::toDomain)
                .toList();
    }

    private static Communication toDomain(CommunicationEntity e) {
        return new Communication(e.getId(), e.getSubject(), e.getBody(),
                e.getSelectionMode(), e.getSelectionTargetId(), e.getSentAt(), e.getAttachmentFileIds());
    }
}
