package it.unina.picus.requests.web;

import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.infrastructure.SecurityConfig;
import it.unina.picus.identity.web.RoleBasedSuccessHandler;
import it.unina.picus.organizations.api.GeoPointDto;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.requests.application.AssignmentHistoryItem;
import it.unina.picus.requests.application.BancoRequestDetailView;
import it.unina.picus.requests.application.BancoRequestSummaryView;
import it.unina.picus.requests.application.NotFoundException;
import it.unina.picus.requests.application.ProviderOptionView;
import it.unina.picus.requests.application.RequestService;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.RequestStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(BancoRequestController.class)
@Import({SecurityConfig.class, RoleBasedSuccessHandler.class})
class BancoRequestControllerTest {

    private static final UUID OPT_ID = UUID.randomUUID();
    private static final LocalDateTime SENT = LocalDateTime.of(2026, 11, 25, 10, 0);

    @Autowired MockMvc mvc;
    @MockitoBean RequestService requestService;
    @MockitoBean CommunicationService communicationService;
    @MockitoBean CurrentUserProvider currentUser;
    @MockitoBean RecipientQueryService recipients;

    @BeforeEach
    void setupDefaults() {
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
    }

    private static BancoRequestSummaryView summary(UUID id, RequestStatus status, boolean activeAssignment) {
        return new BancoRequestSummaryView(id, "Sostegno psicologico", OPT_ID, "OPT Caritas Aversa", "Aversa (CE)",
                BeneficiaryType.NUCLEO, 3, status, SENT, SENT, activeAssignment);
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoSeesListOfReceivedRequests() throws Exception {
        UUID id = UUID.randomUUID();
        when(requestService.getRequestsForBanco(null)).thenReturn(List.of(summary(id, RequestStatus.IN_ATTESA, false)));

        mvc.perform(get("/banco/richieste"))
                .andExpect(status().isOk())
                .andExpect(view().name(BancoRequestController.LIST_VIEW))
                .andExpect(content().string(containsString("stylesheet.css")))
                .andExpect(content().string(containsString("Richieste ricevute")))
                .andExpect(content().string(containsString("Invia Comunicazione")))
                .andExpect(content().string(containsString("req-status-pill")))
                .andExpect(content().string(containsString("OPT Caritas Aversa")))
                .andExpect(content().string(containsString("Sostegno psicologico")))
                .andExpect(content().string(containsString("Da assegnare")))
                .andExpect(content().string(containsString("/banco/richieste/" + id)));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoListShowsCompletedInGreenAndScheduledInBlue() throws Exception {
        UUID scheduledId = UUID.randomUUID();
        UUID completedId = UUID.randomUUID();
        when(requestService.getRequestsForBanco(null)).thenReturn(List.of(
                summary(scheduledId, RequestStatus.PROGRAMMATA, true),
                summary(completedId, RequestStatus.COMPLETATA, false)));

        mvc.perform(get("/banco/richieste"))
                .andExpect(status().isOk())
                // Programmata = fase in corso (blu, come Assegnata); Completata = esito finale (verde)
                .andExpect(content().string(containsString("req-status-pill req-pill-assigned\">Programmata")))
                .andExpect(content().string(containsString("req-status-pill req-pill-accepted\">Completata")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoListShowsNotCompletedInRedOnlyWhenOutcomeIsNonErogata() throws Exception {
        UUID erogataId = UUID.randomUUID();
        UUID nonErogataId = UUID.randomUUID();
        when(requestService.getRequestsForBanco(null)).thenReturn(List.of(
                new BancoRequestSummaryView(erogataId, "Sostegno psicologico", OPT_ID, "OPT Caritas Aversa",
                        "Aversa (CE)", BeneficiaryType.PERSONA, null, RequestStatus.COMPLETATA, SENT, SENT,
                        false, false, AssignmentStatus.EROGATA, "081 5550101"),
                new BancoRequestSummaryView(nonErogataId, "Tutela legale", OPT_ID, "OPT Caritas Aversa",
                        "Aversa (CE)", BeneficiaryType.PERSONA, null, RequestStatus.COMPLETATA, SENT, SENT,
                        false, false, AssignmentStatus.NON_EROGATA, "081 5550101")));

        mvc.perform(get("/banco/richieste"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("req-status-pill req-pill-accepted\">Completata")))
                .andExpect(content().string(containsString("req-status-pill req-pill-rejected\">Non completata")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoFiltersListByRequester() throws Exception {
        when(requestService.getRequestsForBanco(OPT_ID)).thenReturn(List.of());

        mvc.perform(get("/banco/richieste").param("requesterId", OPT_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mostra tutte")));

        verify(requestService).getRequestsForBanco(OPT_ID);
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoSeesDetailWithAssignmentHistory() throws Exception {
        UUID id = UUID.randomUUID();
        BancoRequestDetailView detail = new BancoRequestDetailView(
                new BancoRequestSummaryView(id, "Sostegno psicologico", OPT_ID, "OPT Caritas Aversa",
                        "Aversa (CE)", BeneficiaryType.NUCLEO, 3, RequestStatus.IN_ATTESA, SENT, SENT,
                        false, true, null, "081 5550101"), null, null,
                List.of(new AssignmentHistoryItem(UUID.randomUUID(), UUID.randomUUID(), "Dr. Marco Rossi",
                        RecipientType.OPERATORE, AssignmentStatus.RIFIUTATO, SENT, SENT.plusHours(1), null,
                        "Sede già al completo", SENT.plusHours(1), OperatorCategory.ESTERNO_BANCO, null, "081 5550505")),
                "Urgenza supporto psicologico in orario pomeridiano");
        when(requestService.getRequestDetailForBanco(id.toString())).thenReturn(detail);

        mvc.perform(get("/banco/richieste/" + id))
                .andExpect(status().isOk())
                .andExpect(view().name(BancoRequestController.DETAIL_VIEW))
                .andExpect(content().string(containsString("Dettagli")))
                .andExpect(content().string(containsString("Urgenza supporto psicologico in orario pomeridiano")))
                .andExpect(content().string(containsString("Storico degli incarichi")))
                .andExpect(content().string(containsString("Dr. Marco Rossi")))
                .andExpect(content().string(containsString("Recapito del referente")))
                .andExpect(content().string(containsString("081 5550505")))
                .andExpect(content().string(containsString("Telefono OPT richiedente")))
                .andExpect(content().string(containsString("081 5550101")))
                .andExpect(content().string(containsString("Operatore esterno al Banco")))
                .andExpect(content().string(containsString("Rifiutato")))
                .andExpect(content().string(containsString("Motivazione:")))
                .andExpect(content().string(containsString("Sede già al completo")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void unknownRequestGives404() throws Exception {
        when(requestService.getRequestDetailForBanco("missing")).thenThrow(new NotFoundException("Richiesta non trovata"));

        mvc.perform(get("/banco/richieste/missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optIsForbidden() throws Exception {
        mvc.perform(get("/banco/richieste")).andExpect(status().isNotFound());
        mvc.perform(get("/banco/richieste/" + UUID.randomUUID())).andExpect(status().isNotFound());
        verify(requestService, never()).getRequestsForBanco(any());
    }

    @Test
    @WithMockUser(roles = "OPERATORE")
    void operatoreIsForbidden() throws Exception {
        mvc.perform(get("/banco/richieste")).andExpect(status().isNotFound());
    }

    // --- US#38 ---

    @Test
    @WithMockUser(roles = "BANCO")
    void detailOfAssignableRequestOffersEligibleProviders() throws Exception {
        UUID id = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        when(requestService.getRequestDetailForBanco(id.toString())).thenReturn(
                new BancoRequestDetailView(summary(id, RequestStatus.IN_ATTESA, false), null, null, List.of()));
        UUID sameCityProviderId = UUID.randomUUID();
        when(requestService.getAssignableProvidersForBanco(id.toString())).thenReturn(List.of(
                new ProviderOptionView(sameCityProviderId, "OPT Aversa", RecipientType.OPT, "Aversa (CE)", 0.0, null),
                new ProviderOptionView(providerId, "Dr. Marco Rossi", RecipientType.OPERATORE, "Napoli (NA)", 18.5, null, null, OperatorCategory.INTERNO_BANCO)));

        mvc.perform(get("/banco/richieste/" + id))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/banco/richieste/" + id + "/assegna")))
                .andExpect(content().string(containsString("value=\"" + sameCityProviderId + "\"")))
                .andExpect(content().string(containsString("OPT Aversa · OPT · Aversa (CE) (0 km)")))
                .andExpect(content().string(containsString("value=\"" + providerId + "\"")))
                .andExpect(content().string(containsString("Dr. Marco Rossi · Operatore interno al Banco · Napoli (NA) (18,5 km)")))
                // Calendario disponibilità inline dell'erogatore selezionato (stesso endpoint della Ricerca OPT & Operatori)
                .andExpect(content().string(containsString("id=\"assignCalendarPanel\"")))
                .andExpect(content().string(containsString("id=\"assignCalendarDays\"")))
                .andExpect(content().string(containsString("Disponibilità libera")))
                .andExpect(content().string(containsString("/banco/erogatori/${recipientId}/calendario")))
                .andExpect(content().string(not(containsString("data-origin-lat=\""))))
                .andExpect(content().string(not(containsString("data-lat=\""))));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void detailOfAssignableRequestExposesCoordinatesForRoadDistance() throws Exception {
        UUID id = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        when(requestService.getRequestDetailForBanco(id.toString())).thenReturn(
                new BancoRequestDetailView(summary(id, RequestStatus.IN_ATTESA, false), null, null, List.of()));
        when(requestService.getAssignableProvidersForBanco(id.toString())).thenReturn(List.of(
                new ProviderOptionView(providerId, "Dr. Marco Rossi", RecipientType.OPERATORE, "Napoli (NA)",
                        14.5, new GeoPointDto(40.8518, 14.2681))));
        when(requestService.getRequesterLocationForBanco(id.toString()))
                .thenReturn(Optional.of(new GeoPointDto(40.973, 14.2063)));

        mvc.perform(get("/banco/richieste/" + id))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-origin-lat=\"40.973\"")))
                .andExpect(content().string(containsString("data-origin-lng=\"14.2063\"")))
                .andExpect(content().string(containsString("data-label=\"Dr. Marco Rossi · Operatore · Napoli (NA)\"")))
                .andExpect(content().string(containsString("data-lat=\"40.8518\"")))
                .andExpect(content().string(containsString("data-lng=\"14.2681\"")))
                .andExpect(content().string(containsString("router.project-osrm.org")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void detailOfAssignedRequestShowsAssegnataWithoutAssignForm() throws Exception {
        UUID id = UUID.randomUUID();
        when(requestService.getRequestDetailForBanco(id.toString())).thenReturn(
                new BancoRequestDetailView(summary(id, RequestStatus.IN_ATTESA, true), null, null, List.of()));

        mvc.perform(get("/banco/richieste/" + id))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Assegnata")))
                .andExpect(content().string(not(containsString("assign-form"))))
                .andExpect(content().string(not(containsString("id=\"assignCalendarPanel\""))));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void assignRedirectsToDetailWithSuccessMessage() throws Exception {
        UUID id = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();

        mvc.perform(post("/banco/richieste/" + id + "/assegna").with(csrf()).param("providerId", providerId.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("successMessage", BancoRequestController.ASSIGN_SUCCESS_MESSAGE));

        verify(requestService).assignToProvider(id.toString(), providerId);
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void assignWithMalformedProviderPassesNullAndShowsServiceError() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new IllegalArgumentException("L'erogatore selezionato non è attivo o non offre questa misura"))
                .when(requestService).assignToProvider(id.toString(), null);

        mvc.perform(post("/banco/richieste/" + id + "/assegna").with(csrf()).param("providerId", "not-a-uuid"))
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("errorMessage",
                        "L'erogatore selezionato non è attivo o non offre questa misura"));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void assignShowsConcurrencyMessageOnOptimisticLockFailure() throws Exception {
        UUID id = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        doThrow(new ObjectOptimisticLockingFailureException("ServiceRequestEntity", id))
                .when(requestService).assignToProvider(id.toString(), providerId);

        mvc.perform(post("/banco/richieste/" + id + "/assegna").with(csrf()).param("providerId", providerId.toString()))
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("errorMessage", BancoRequestController.CONCURRENCY_ERROR_MESSAGE));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void assignOnUnknownRequestGives404() throws Exception {
        doThrow(new NotFoundException("Richiesta non trovata"))
                .when(requestService).assignToProvider(any(), any());

        mvc.perform(post("/banco/richieste/missing/assegna").with(csrf()).param("providerId", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optCannotAssign() throws Exception {
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/assegna").with(csrf())
                        .param("providerId", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
        verify(requestService, never()).assignToProvider(any(), any());
    }

    // --- US#39 / US#29 ---

    @Test
    @WithMockUser(roles = "BANCO")
    void detailShowsCancelFormOnlyForCancellableStates() throws Exception {
        UUID cancellableId = UUID.randomUUID();
        when(requestService.getRequestDetailForBanco(cancellableId.toString())).thenReturn(
                new BancoRequestDetailView(summary(cancellableId, RequestStatus.PROGRAMMATA, true), null, null, List.of()));

        mvc.perform(get("/banco/richieste/" + cancellableId))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/banco/richieste/" + cancellableId + "/annulla")))
                .andExpect(content().string(containsString("data-confirm-cancel-label=\"Torna indietro\"")))
                .andExpect(content().string(containsString("data-confirm-confirm-label=\"Sì, annulla la richiesta\"")))
                .andExpect(content().string(not(containsString("La richiesta verrà contrassegnata come annullata"))));

        UUID terminalId = UUID.randomUUID();
        when(requestService.getRequestDetailForBanco(terminalId.toString())).thenReturn(
                new BancoRequestDetailView(summary(terminalId, RequestStatus.ANNULLATA, false), null, null, List.of()));

        mvc.perform(get("/banco/richieste/" + terminalId))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/banco/richieste/" + terminalId + "/annulla"))));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoCancelsRequestAndRedirectsToDetailWithFlashMessage() throws Exception {
        UUID id = UUID.randomUUID();
        doNothing().when(requestService).cancelAsBanco(id.toString());

        mvc.perform(post("/banco/richieste/" + id + "/annulla").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("successMessage", BancoRequestController.CANCEL_SUCCESS_MESSAGE));

        verify(requestService).cancelAsBanco(id.toString());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoCancelShowsErrorFlashOnInvalidStateOrOptimisticLocking() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new IllegalStateException("La richiesta non può essere annullata nello stato corrente"))
                .when(requestService).cancelAsBanco(id.toString());

        mvc.perform(post("/banco/richieste/" + id + "/annulla").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("errorMessage", "La richiesta non può essere annullata nello stato corrente"));

        doThrow(new ObjectOptimisticLockingFailureException("ServiceRequest", id))
                .when(requestService).cancelAsBanco(id.toString());

        mvc.perform(post("/banco/richieste/" + id + "/annulla").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("errorMessage", BancoRequestController.CONCURRENCY_ERROR_MESSAGE));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoCancelUnknownRequestGives404() throws Exception {
        doThrow(new NotFoundException("Richiesta non trovata"))
                .when(requestService).cancelAsBanco("missing");

        mvc.perform(post("/banco/richieste/missing/annulla").with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optIsForbiddenFromCancellingAsBanco() throws Exception {
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/annulla").with(csrf()))
                .andExpect(status().isNotFound());
        verify(requestService, never()).cancelAsBanco(any());
    }

    @Test
    @WithMockUser(roles = "OPERATORE")
    void operatoreIsForbiddenFromCancellingAsBanco() throws Exception {
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/annulla").with(csrf()))
                .andExpect(status().isNotFound());
        verify(requestService, never()).cancelAsBanco(any());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void detailShowsRejectFormOnlyForInAttesaStatus() throws Exception {
        UUID pendingId = UUID.randomUUID();
        when(requestService.getRequestDetailForBanco(pendingId.toString())).thenReturn(
                new BancoRequestDetailView(summary(pendingId, RequestStatus.IN_ATTESA, false), null, null, List.of()));

        mvc.perform(get("/banco/richieste/" + pendingId))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/banco/richieste/" + pendingId + "/rifiuta")));

        UUID scheduledId = UUID.randomUUID();
        when(requestService.getRequestDetailForBanco(scheduledId.toString())).thenReturn(
                new BancoRequestDetailView(summary(scheduledId, RequestStatus.PROGRAMMATA, true), null, null, List.of()));

        mvc.perform(get("/banco/richieste/" + scheduledId))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/banco/richieste/" + scheduledId + "/rifiuta"))));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoRejectsRequestWithReasonAndRedirectsToDetail() throws Exception {
        UUID id = UUID.randomUUID();
        doNothing().when(requestService).rejectRequest(id.toString(), "Requisiti non soddisfatti");

        mvc.perform(post("/banco/richieste/" + id + "/rifiuta").with(csrf())
                        .param("reason", "Requisiti non soddisfatti"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("successMessage", BancoRequestController.REJECT_SUCCESS_MESSAGE));

        verify(requestService).rejectRequest(id.toString(), "Requisiti non soddisfatti");
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoRejectWithBlankReasonReturnsDetailViewWithValidationError() throws Exception {
        UUID id = UUID.randomUUID();
        when(requestService.getRequestDetailForBanco(id.toString())).thenReturn(
                new BancoRequestDetailView(summary(id, RequestStatus.IN_ATTESA, false), null, null, List.of()));

        mvc.perform(post("/banco/richieste/" + id + "/rifiuta").with(csrf())
                        .param("reason", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name(BancoRequestController.DETAIL_VIEW))
                .andExpect(content().string(containsString("La motivazione del rifiuto è obbligatoria")));

        verify(requestService, never()).rejectRequest(any(), any());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoRejectShowsErrorFlashOnInvalidStateOrOptimisticLocking() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new IllegalStateException("Solo le richieste in attesa possono essere rifiutate"))
                .when(requestService).rejectRequest(id.toString(), "Motivo");

        mvc.perform(post("/banco/richieste/" + id + "/rifiuta").with(csrf())
                        .param("reason", "Motivo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("errorMessage", "Solo le richieste in attesa possono essere rifiutate"));

        doThrow(new ObjectOptimisticLockingFailureException("ServiceRequest", id))
                .when(requestService).rejectRequest(id.toString(), "Motivo");

        mvc.perform(post("/banco/richieste/" + id + "/rifiuta").with(csrf())
                        .param("reason", "Motivo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/richieste/" + id))
                .andExpect(flash().attribute("errorMessage", BancoRequestController.CONCURRENCY_ERROR_MESSAGE));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoRejectUnknownRequestGives404() throws Exception {
        doThrow(new NotFoundException("Richiesta non trovata"))
                .when(requestService).rejectRequest("missing", "Motivo");

        mvc.perform(post("/banco/richieste/missing/rifiuta").with(csrf())
                        .param("reason", "Motivo"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optIsForbiddenFromRejectingRequest() throws Exception {
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/rifiuta").with(csrf())
                        .param("reason", "Motivo"))
                .andExpect(status().isNotFound());
        verify(requestService, never()).rejectRequest(any(), any());
    }

    @Test
    @WithMockUser(roles = "OPERATORE")
    void operatoreIsForbiddenFromRejectingRequest() throws Exception {
        mvc.perform(post("/banco/richieste/" + UUID.randomUUID() + "/rifiuta").with(csrf())
                        .param("reason", "Motivo"))
                .andExpect(status().isNotFound());
        verify(requestService, never()).rejectRequest(any(), any());
    }
}
