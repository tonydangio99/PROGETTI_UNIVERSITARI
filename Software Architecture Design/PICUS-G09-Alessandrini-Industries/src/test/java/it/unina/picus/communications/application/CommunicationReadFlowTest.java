package it.unina.picus.communications.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.communications.domain.Communication;
import it.unina.picus.communications.domain.CommunicationRepository;
import it.unina.picus.communications.domain.ReadReceipt;
import it.unina.picus.communications.domain.ReadReceiptRepository;
import it.unina.picus.communications.domain.ReceiptStatus;
import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunicationReadFlowTest {

    private UUID bancoId;
    private UUID optAversaId;
    private UUID optNapoliId;
    private UUID activeUserId;

    private CommunicationService service;

    @BeforeEach
    void setUp() {
        bancoId = UUID.randomUUID();
        optAversaId = UUID.randomUUID();
        optNapoliId = UUID.randomUUID();
        activeUserId = bancoId;

        InMemoryCommunicationRepository commRepo = new InMemoryCommunicationRepository();
        InMemoryReadReceiptRepository receiptRepo = new InMemoryReadReceiptRepository();

        CurrentUserProvider currentUserProvider = new CurrentUserProvider() {
            @Override
            public UUID currentUserId() {
                return activeUserId;
            }

            @Override
            public Role currentRole() {
                return activeUserId.equals(bancoId) ? Role.BANCO : Role.OPT;
            }
        };

        RecipientQueryService recipientQueryService = new RecipientQueryService() {
            @Override
            public List<RecipientDto> findAllActive() {
                return List.of(
                        new RecipientDto(optAversaId, "OPT Aversa", RecipientType.OPT),
                        new RecipientDto(optNapoliId, "OPT Napoli", RecipientType.OPT));
            }

            @Override
            public List<RecipientDto> findActiveByMeasure(UUID measureId) {
                return findAllActive();
            }

            @Override
            public Optional<RecipientDto> findByUserId(UUID userId) {
                return findAllActive().stream().filter(r -> r.id().equals(userId)).findFirst();
            }

            @Override
            public Map<UUID, String> findDisplayNamesByIds(Set<UUID> ids) {
                Map<UUID, String> names = new HashMap<>();
                findAllActive().stream()
                        .filter(r -> ids.contains(r.id()))
                        .forEach(r -> names.put(r.id(), r.displayName()));
                return names;
            }
        };

        CatalogQueryService catalogQueryService = new CatalogQueryService() {
            @Override
            public List<MeasureDto> findActiveMeasures() {
                return List.of();
            }

            @Override
            public Optional<MeasureDto> findById(UUID id) {
                return Optional.empty();
            }

            @Override
            public List<MeasureDto> findByIds(Set<UUID> ids) {
                return List.of();
            }

            @Override
            public boolean isActive(UUID measureId) {
                return false;
            }
        };

        service = new CommunicationService(
                List.of(
                        new AllUsersSelector(recipientQueryService),
                        new ByMeasureSelector(recipientQueryService, catalogQueryService),
                        new SingleUserSelector(recipientQueryService)),
                commRepo,
                receiptRepo,
                catalogQueryService,
                recipientQueryService,
                currentUserProvider);
    }

    @Test
    void us25AndUs34_viewInboxAndAutomaticIdempotentReadReceipt() throws InterruptedException {
        UUID commId = service.send(
                "Chiusura straordinaria",
                "Il magazzino restera chiuso venerdi.",
                SelectionMode.ALL_USERS,
                null);

        // Passa a OPT Aversa
        activeUserId = optAversaId;
        assertEquals(1L, service.countUnreadForCurrentUser());
        List<InboxItemView> inbox = service.getInboxForCurrentUser();
        assertEquals(1, inbox.size());
        assertEquals(ReceiptStatus.NON_LETTO, inbox.get(0).status());

        // Prima apertura -> marca LETTO e registra timestamp
        InboxItemView openedFirst = service.open(commId);
        assertEquals(ReceiptStatus.LETTO, openedFirst.status());
        java.time.LocalDateTime firstReadAt = openedFirst.readAt();
        assertNotNull(firstReadAt);
        assertEquals(0L, service.countUnreadForCurrentUser());

        // Seconda apertura -> idempotente (ADR-009): timestamp invariato
        Thread.sleep(15);
        InboxItemView openedSecond = service.open(commId);
        assertEquals(firstReadAt, openedSecond.readAt());

        // Banco verifica ricevute (US #34)
        activeUserId = bancoId;
        SentCommunicationDetailView detail = service.getSentCommunicationDetails(commId);
        assertEquals(1L, detail.readCount());
        assertEquals(List.of("OPT Aversa", "OPT Napoli"),
                detail.receipts().stream().map(ReceiptView::recipientDisplayName).toList());
    }

    @Test
    void singleUserCommunicationShowsTheRecipientNameAsTarget() {
        UUID commId = service.send("Avviso", "Solo per Aversa.", SelectionMode.SINGLE_USER, optAversaId);

        assertEquals("OPT Aversa", service.getSentCommunicationDetails(commId).targetDescription());
        activeUserId = optAversaId;
        assertEquals("OPT Aversa", service.getInboxForCurrentUser().get(0).targetDescription());
    }

    @Test
    void adr012_optCannotReadAnotherOptPrivateCommunicationReturns404() {
        UUID privateCommId = service.send(
                "Avviso riservato Aversa",
                "Solo per OPT Aversa.",
                SelectionMode.SINGLE_USER,
                optAversaId);

        // OPT Napoli tenta l'accesso diretto all'ID -> NotFoundException (404)
        activeUserId = optNapoliId;
        assertTrue(service.getInboxForCurrentUser().isEmpty());
        assertThrows(NotFoundException.class, () -> service.open(privateCommId));
    }

    @Test
    void adr012_nonExistentCommunicationReturns404() {
        activeUserId = optAversaId;
        UUID nonExistentId = UUID.randomUUID();
        assertThrows(NotFoundException.class, () -> service.open(nonExistentId));
    }

    @Test
    void adr012_idThatIsNotAUuidIsTreatedAsNonExistent() {
        activeUserId = optAversaId;
        assertThrows(NotFoundException.class, () -> service.open("not-a-uuid"));
    }

    private static class InMemoryCommunicationRepository implements CommunicationRepository {
        private final Map<UUID, Communication> store = new HashMap<>();

        @Override
        public void save(Communication communication) {
            store.put(communication.getId(), communication);
        }

        @Override
        public Optional<Communication> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean existsById(UUID id) {
            return store.containsKey(id);
        }

        @Override
        public List<Communication> findAllOrderBySentAtDesc() {
            return store.values().stream().sorted(java.util.Comparator.comparing(Communication::getSentAt).reversed()).toList();
        }
    }

    private static class InMemoryReadReceiptRepository implements ReadReceiptRepository {
        private final Map<UUID, ReadReceipt> store = new HashMap<>();

        @Override
        public void save(ReadReceipt receipt) {
            store.put(receipt.getId(), receipt);
        }

        @Override
        public void saveAll(List<ReadReceipt> receipts) {
            receipts.forEach(this::save);
        }

        @Override
        public Optional<ReadReceipt> findByCommunicationIdAndRecipientId(UUID communicationId, UUID recipientId) {
            return store.values().stream()
                    .filter(r -> r.getCommunicationId().equals(communicationId)
                            && r.getRecipientId().equals(recipientId))
                    .findFirst();
        }

        @Override
        public List<ReadReceipt> findByCommunicationId(UUID communicationId) {
            return store.values().stream()
                    .filter(r -> r.getCommunicationId().equals(communicationId))
                    .toList();
        }

        @Override
        public List<ReadReceipt> findByRecipientId(UUID recipientId) {
            return store.values().stream()
                    .filter(r -> r.getRecipientId().equals(recipientId))
                    .toList();
        }

        @Override
        public long countByRecipientIdAndStatus(UUID recipientId, ReceiptStatus status) {
            return store.values().stream()
                    .filter(r -> r.getRecipientId().equals(recipientId) && r.getStatus() == status)
                    .count();
        }
    }
}
