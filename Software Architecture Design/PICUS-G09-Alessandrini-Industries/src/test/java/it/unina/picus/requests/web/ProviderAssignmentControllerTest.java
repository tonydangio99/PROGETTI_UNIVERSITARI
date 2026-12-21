package it.unina.picus.requests.web;

import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.infrastructure.SecurityConfig;
import it.unina.picus.identity.web.RoleBasedSuccessHandler;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.requests.application.NotFoundException;
import it.unina.picus.requests.application.ProviderAssignmentView;
import it.unina.picus.requests.application.RequestService;
import it.unina.picus.requests.application.SlotOptionView;
import it.unina.picus.requests.domain.AppointmentModality;
import it.unina.picus.requests.domain.AssignmentStatus;
import it.unina.picus.requests.domain.BeneficiaryType;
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
import static org.mockito.ArgumentMatchers.anyString;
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

@WebMvcTest(ProviderAssignmentController.class)
@Import({SecurityConfig.class, RoleBasedSuccessHandler.class})
class ProviderAssignmentControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean RequestService requestService;
    @MockitoBean CommunicationService communicationService;
    @MockitoBean CurrentUserProvider currentUser;
    @MockitoBean RecipientQueryService recipients;

    @BeforeEach
    void setupDefaults() {
        when(currentUser.currentRole()).thenReturn(Role.OPT);
    }

    @Test
    @WithMockUser(roles = "OPT")
    void providerViewsProposedAssignmentsWithRequesterCityAndSlots() throws Exception {
        UUID assignmentId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        when(requestService.getAssignmentsForCurrentProvider()).thenReturn(List.of(
                new ProviderAssignmentView(
                        assignmentId,
                        "Sostegno psicologico",
                        "Aversa (CE)",
                        BeneficiaryType.NUCLEO,
                        3,
                        AssignmentStatus.PROPOSTO,
                        LocalDateTime.of(2026, 11, 25, 10, 0),
                        null,
                        null,
                        List.of(new SlotOptionView(slotId, LocalDate.of(2026, 12, 5), LocalTime.of(9, 0), LocalTime.of(10, 0))),
                        "Preferenza fascia mattutina")));

        mvc.perform(get("/incarichi"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sostegno psicologico")))
                .andExpect(content().string(containsString("Aversa (CE)")))
                .andExpect(content().string(containsString("Dettagli richiesta")))
                .andExpect(content().string(containsString("Preferenza fascia mattutina")))
                .andExpect(content().string(containsString("05/12/2026 09:00–10:00")))
                .andExpect(content().string(containsString("Accetta incarico")))
                .andExpect(content().string(containsString("Rifiuta incarico")))
                .andExpect(content().string(containsString("Rifiuta l'incarico")))
                .andExpect(content().string(containsString("Conferma rifiuto")));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void providerSeesEmptySlotMessageAndDisabledAcceptWhenNoSlotAvailable() throws Exception {
        UUID assignmentId = UUID.randomUUID();
        when(requestService.getAssignmentsForCurrentProvider()).thenReturn(List.of(
                new ProviderAssignmentView(
                        assignmentId,
                        "Sostegno psicologico",
                        "Aversa (CE)",
                        BeneficiaryType.PERSONA,
                        null,
                        AssignmentStatus.PROPOSTO,
                        LocalDateTime.of(2026, 11, 25, 10, 0),
                        null,
                        null,
                        List.of())));

        mvc.perform(get("/incarichi"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Nessuno slot libero per questa misura: aggiungi una disponibilità dal calendario")))
                .andExpect(content().string(containsString("disabled")));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void providerAcceptsInPersonAssignmentWithSelectedSlot() throws Exception {
        UUID assignmentId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();

        mvc.perform(post("/incarichi/{id}/accetta", assignmentId).with(csrf())
                        .param("slotId", slotId.toString())
                        .param("modality", "PRESENZA")
                        .param("location", "Via Roma 12")
                        .param("contactPerson", "Dott.ssa Bianchi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/incarichi"))
                .andExpect(flash().attribute("successMessage", ProviderAssignmentController.ACCEPTED_MESSAGE));

        verify(requestService).acceptAssignment(
                assignmentId.toString(),
                slotId.toString(),
                AppointmentModality.PRESENZA,
                "Via Roma 12",
                "Dott.ssa Bianchi",
                null
        );
    }

    @Test
    @WithMockUser(roles = "OPT")
    void validationErrorsOnAcceptKeepFormOpen() throws Exception {
        UUID assignmentId = UUID.randomUUID();

        mvc.perform(post("/incarichi/{id}/accetta", assignmentId).with(csrf())
                        .param("modality", "PRESENZA"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("openAcceptId", assignmentId.toString()))
                .andExpect(model().attributeHasFieldErrors("acceptForm", "slotId", "location", "contactPerson"));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void providerDeclinesAssignment() throws Exception {
        UUID assignmentId = UUID.randomUUID();

        mvc.perform(post("/incarichi/{id}/rifiuta", assignmentId).with(csrf())
                        .param("reason", "Sede già al completo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/incarichi"))
                .andExpect(flash().attribute("successMessage", ProviderAssignmentController.DECLINED_MESSAGE));

        verify(requestService).declineAssignment(assignmentId.toString(), "Sede già al completo");
    }

    @Test
    @WithMockUser(roles = "OPT")
    void blankDeclineReasonKeepsPanelOpenAndDoesNotDecline() throws Exception {
        UUID assignmentId = UUID.randomUUID();
        when(requestService.getAssignmentsForCurrentProvider()).thenReturn(List.of(
                new ProviderAssignmentView(
                        assignmentId,
                        "Sostegno psicologico",
                        "Aversa (CE)",
                        BeneficiaryType.PERSONA,
                        null,
                        AssignmentStatus.PROPOSTO,
                        LocalDateTime.of(2026, 11, 25, 10, 0),
                        null,
                        null,
                        List.of())));

        mvc.perform(post("/incarichi/{id}/rifiuta", assignmentId).with(csrf())
                        .param("reason", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name(ProviderAssignmentController.LIST_VIEW))
                .andExpect(model().attribute("openDeclineId", assignmentId.toString()))
                .andExpect(model().attributeHasFieldErrors("declineForm", "reason"))
                .andExpect(content().string(containsString("La motivazione del rifiuto è obbligatoria")));

        verify(requestService, never()).declineAssignment(anyString(), anyString());
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optimisticLockConflictShowsConcurrencyMessage() throws Exception {
        UUID assignmentId = UUID.randomUUID();
        doThrow(new ObjectOptimisticLockingFailureException("ServiceRequest", assignmentId))
                .when(requestService).declineAssignment(assignmentId.toString(), "Sede già al completo");

        mvc.perform(post("/incarichi/{id}/rifiuta", assignmentId).with(csrf())
                        .param("reason", "Sede già al completo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/incarichi"))
                .andExpect(flash().attribute("errorMessage", ProviderAssignmentController.CONCURRENCY_ERROR_MESSAGE));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void crossUserOrMalformedAssignmentGives404() throws Exception {
        doThrow(new NotFoundException("Incarico non trovato"))
                .when(requestService).assertAssignmentAccessible("not-a-uuid");

        mvc.perform(post("/incarichi/not-a-uuid/accetta").with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoIsForbiddenFromProviderAssignmentRoutes() throws Exception {
        mvc.perform(get("/incarichi")).andExpect(status().isNotFound());
        mvc.perform(post("/incarichi/{id}/rifiuta", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isNotFound());
    }
}
