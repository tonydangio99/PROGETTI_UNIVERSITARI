package it.unina.picus.communications.infrastructure;

import it.unina.picus.communications.domain.Communication;
import it.unina.picus.communications.domain.ReadReceipt;
import it.unina.picus.communications.domain.ReceiptStatus;
import it.unina.picus.communications.domain.SelectionMode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@Import({JpaCommunicationRepository.class, JpaReadReceiptRepository.class})
class JpaCommunicationRepositoriesTest {

    @Autowired JpaCommunicationRepository communications;
    @Autowired JpaReadReceiptRepository receipts;
    @Autowired SpringDataCommunicationRepository communicationRows;
    @Autowired SpringDataReadReceiptRepository receiptRows;

    @Test
    void persistsCommunicationAndItsUnreadReceipts() {
        Communication c = Communication.create("Oggetto", "Testo", SelectionMode.ALL_USERS, null, Instant.now());
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        communications.save(c);
        receipts.saveAll(List.of(ReadReceipt.unread(c.getId(), a), ReadReceipt.unread(c.getId(), b)));

        assertThat(communicationRows.findById(c.getId())).isPresent();
        assertThat(receipts.findByCommunicationId(c.getId()))
                .extracting(ReadReceipt::getRecipientId, ReadReceipt::getStatus)
                .containsExactlyInAnyOrder(
                        tuple(a, ReceiptStatus.NON_LETTO),
                        tuple(b, ReceiptStatus.NON_LETTO));
    }

    @Test
    void rejectsTwoReceiptsForTheSameRecipient() {
        Communication c = Communication.create("Oggetto", "Testo", SelectionMode.ALL_USERS, null, Instant.now());
        UUID a = UUID.randomUUID();
        communications.save(c);

        assertThatThrownBy(() -> {
            receipts.saveAll(List.of(ReadReceipt.unread(c.getId(), a), ReadReceipt.unread(c.getId(), a)));
            receiptRows.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsReceiptOfNonExistentCommunication() {
        assertThatThrownBy(() -> {
            receipts.saveAll(List.of(ReadReceipt.unread(UUID.randomUUID(), UUID.randomUUID())));
            receiptRows.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }
}
