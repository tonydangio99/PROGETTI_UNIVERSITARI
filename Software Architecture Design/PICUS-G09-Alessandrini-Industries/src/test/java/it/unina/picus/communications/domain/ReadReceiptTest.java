package it.unina.picus.communications.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReadReceiptTest {

    @Test
    void newReceiptIsUnreadWithoutTimestamp() {
        UUID communicationId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        ReadReceipt r = ReadReceipt.unread(communicationId, recipientId);

        assertThat(r.getStatus()).isEqualTo(ReceiptStatus.NON_LETTO);
        assertThat(r.getReadAt()).isNull();
        assertThat(r.getCommunicationId()).isEqualTo(communicationId);
        assertThat(r.getRecipientId()).isEqualTo(recipientId);
    }
}
