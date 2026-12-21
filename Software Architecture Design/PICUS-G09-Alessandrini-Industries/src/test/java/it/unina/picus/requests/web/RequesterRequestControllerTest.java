package it.unina.picus.requests.web;

import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.infrastructure.SecurityConfig;
import it.unina.picus.identity.web.RoleBasedSuccessHandler;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.requests.application.AppointmentView;
import it.unina.picus.requests.application.NotFoundException;
import it.unina.picus.requests.application.RequestService;
import it.unina.picus.requests.application.RequesterRequestView;
import it.unina.picus.requests.domain.AppointmentModality;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(RequesterRequestController.class)
@Import({SecurityConfig.class, RoleBasedSuccessHandler.class})
class RequesterRequestControllerTest {

    private static final UUID PSICOLOGICO = UUID.randomUUID();

    @Autowired MockMvc mvc;
    @MockitoBean RequestService requestService;
    @MockitoBean CommunicationService communicationService;
    @MockitoBean CurrentUserProvider currentUser;
    @MockitoBean RecipientQueryService recipients;

    @BeforeEach
    void setupDefaults() {
        when(currentUser.currentRole()).thenReturn(Role.OPT);
        when(requestService.selectableMeasures()).thenReturn(List.of(
                new MeasureDto(PSICOLOGICO, "Sostegno psicologico", "Salute e Benessere", "", true)));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optCanViewNewRequestFormWithActiveMeasuresOnly() throws Exception {
        mvc.perform(get("/richieste/nuova"))
                .andExpect(status().isOk())
                .andExpect(view().name(RequesterRequestController.FORM_VIEW))
                .andExpect(content().string(containsString("stylesheet.css")))
                .andExpect(content().string(containsString("Nuova Richiesta al Banco")))
                .andExpect(content().string(containsString("Seleziona il Beneficiario")))
                .andExpect(content().string(containsString("Dichiarazione Misure")))
                .andExpect(content().string(containsString("Sostegno psicologico")))
                .andExpect(content().string(containsString("Persona singola")))
                .andExpect(content().string(containsString("Nucleo familiare")))
                .andExpect(content().string(containsString("Dettagli (facoltativa)")))
                .andExpect(content().string(containsString("Invia Richiesta")));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optSubmitsValidRequestAndRedirectsToList() throws Exception {
        when(requestService.submitRequest(any(), any(), any(), any())).thenReturn(UUID.randomUUID());

        mvc.perform(post("/richieste/nuova").with(csrf())
                        .param("measureId", PSICOLOGICO.toString())
                        .param("beneficiaryType", "NUCLEO")
                        .param("householdSize", "4")
                        .param("details", "Preferibilmente fascia mattutina"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/richieste"))
                .andExpect(flash().attribute("successMessage", RequesterRequestController.SUCCESS_MESSAGE));

        verify(requestService).submitRequest(
                PSICOLOGICO, BeneficiaryType.NUCLEO, 4, "Preferibilmente fascia mattutina");
    }

    @Test
    @WithMockUser(roles = "OPT")
    void blocksSubmitWhenMeasureOrBeneficiaryTypeIsMissing() throws Exception {
        mvc.perform(post("/richieste/nuova").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name(RequesterRequestController.FORM_VIEW))
                .andExpect(model().attributeHasFieldErrors("form", "measureId", "beneficiaryType"));

        verify(requestService, never()).submitRequest(any(), any(), any(), any());
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optSeesUpdatedRequestsTableAndBadgeDecrementedToZero() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 11, 25, 11, 0);
        when(requestService.getRequestsForCurrentOpt()).thenReturn(List.of(
                new RequesterRequestView(
                        UUID.randomUUID(),
                        "Sostegno psicologico",
                        BeneficiaryType.PERSONA,
                        null,
                        RequestStatus.PROGRAMMATA,
                        now.minusHours(2),
                        now,
                        true,
                        null,
                        new AppointmentView(
                                LocalDate.of(2026, 12, 1),
                                LocalTime.of(10, 0),
                                LocalTime.of(11, 0),
                                AppointmentModality.PRESENZA,
                                "Via Roma 1",
                                "Dott.ssa Verdi",
                                null),
                        null,
                        false,
                        null,
                        null,
                        null,
                        null,
                        "081 5550505"),
                new RequesterRequestView(
                        UUID.randomUUID(),
                        "Tutela legale",
                        BeneficiaryType.NUCLEO,
                        3,
                        RequestStatus.RIFIUTATA,
                        now.minusDays(1),
                        now.minusHours(1),
                        false,
                        "Nessun erogatore disponibile in zona",
                        null)));
        when(requestService.countUnseenRequestsForCurrentOpt()).thenReturn(1L, 0L);

        mvc.perform(get("/richieste"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("updatedRequestsCount", 0L))
                .andExpect(content().string(containsString("stylesheet.css")))
                .andExpect(content().string(containsString("Le mie Richieste al Banco")))
                .andExpect(content().string(containsString("req-status-pill")))
                .andExpect(content().string(containsString("req-status-pill req-pill-assigned\">Programmata")))
                .andExpect(content().string(containsString("Via Roma 1")))
                .andExpect(content().string(containsString("Telefono erogatore:")))
                .andExpect(content().string(containsString("081 5550505")))
                .andExpect(content().string(containsString("Rifiutata")))
                .andExpect(content().string(containsString("Nessun erogatore disponibile in zona")));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optListShowsNotCompletedInRedOnlyWhenOutcomeIsNonErogata() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 11, 25, 11, 0);
        when(requestService.getRequestsForCurrentOpt()).thenReturn(List.of(
                new RequesterRequestView(
                        UUID.randomUUID(), "Sostegno psicologico", BeneficiaryType.PERSONA, null,
                        RequestStatus.COMPLETATA, now.minusHours(2), now, false, null, null,
                        null, false, AssignmentStatus.EROGATA, null, null, null, null),
                new RequesterRequestView(
                        UUID.randomUUID(), "Tutela legale", BeneficiaryType.NUCLEO, 3,
                        RequestStatus.COMPLETATA, now.minusDays(1), now.minusHours(1), false, null, null,
                        null, false, AssignmentStatus.NON_EROGATA, "Il beneficiario non si è presentato",
                        null, null, null)));

        mvc.perform(get("/richieste"))
                .andExpect(status().isOk())
                // Come lato Banco: erogata = Completata verde, non erogata = Non completata rossa
                .andExpect(content().string(containsString("req-status-pill req-pill-accepted\">Completata")))
                .andExpect(content().string(containsString("req-status-pill req-pill-rejected\">Non completata")));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optSeesCancelButtonOnlyForPendingAndProgrammedRequests() throws Exception {
        UUID pendingId = UUID.randomUUID();
        UUID rejectedId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.of(2026, 11, 25, 11, 0);
        when(requestService.getRequestsForCurrentOpt()).thenReturn(List.of(
                new RequesterRequestView(
                        pendingId,
                        "Sostegno psicologico",
                        BeneficiaryType.PERSONA,
                        null,
                        RequestStatus.IN_ATTESA,
                        now.minusHours(1),
                        now,
                        false,
                        null,
                        null),
                new RequesterRequestView(
                        rejectedId,
                        "Tutela legale",
                        BeneficiaryType.PERSONA,
                        null,
                        RequestStatus.RIFIUTATA,
                        now.minusDays(1),
                        now.minusHours(2),
                        false,
                        "Non disponibile",
                        null)));

        mvc.perform(get("/richieste"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/richieste/" + pendingId + "/annulla")))
                .andExpect(content().string(not(containsString("/richieste/" + rejectedId + "/annulla"))));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optCancelsRequestAndRedirectsWithSuccessMessage() throws Exception {
        UUID requestId = UUID.randomUUID();

        mvc.perform(post("/richieste/{id}/annulla", requestId).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/richieste"))
                .andExpect(flash().attribute("successMessage", RequesterRequestController.CANCEL_SUCCESS_MESSAGE));

        verify(requestService).cancelAsRequester(requestId.toString());
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optCancelShowsErrorMessageOnInvalidState() throws Exception {
        UUID requestId = UUID.randomUUID();
        doThrow(new IllegalStateException("La richiesta non può essere annullata nello stato corrente"))
                .when(requestService).cancelAsRequester(requestId.toString());

        mvc.perform(post("/richieste/{id}/annulla", requestId).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/richieste"))
                .andExpect(flash().attribute("errorMessage", "La richiesta non può essere annullata nello stato corrente"));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optCancelShowsConcurrencyErrorOnOptimisticLockConflict() throws Exception {
        UUID requestId = UUID.randomUUID();
        doThrow(new ObjectOptimisticLockingFailureException("ServiceRequest", requestId))
                .when(requestService).cancelAsRequester(requestId.toString());

        mvc.perform(post("/richieste/{id}/annulla", requestId).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/richieste"))
                .andExpect(flash().attribute("errorMessage", RequesterRequestController.CONCURRENCY_ERROR_MESSAGE));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optCancelReturns404WhenNotFound() throws Exception {
        doThrow(new NotFoundException("Richiesta non trovata"))
                .when(requestService).cancelAsRequester("not-a-uuid");

        mvc.perform(post("/richieste/not-a-uuid/annulla").with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "OPERATORE")
    void operatoreIsForbiddenFromRequesterRoutes() throws Exception {
        mvc.perform(get("/richieste")).andExpect(status().isNotFound());
        mvc.perform(get("/richieste/nuova")).andExpect(status().isNotFound());
        mvc.perform(post("/richieste/{id}/annulla", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoIsForbiddenFromRequesterRoutes() throws Exception {
        mvc.perform(get("/richieste")).andExpect(status().isNotFound());
        mvc.perform(post("/richieste/nuova").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/richieste/{id}/annulla", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isNotFound());
    }
}
