package it.unina.picus.communications.web;

import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.communications.application.InvalidRecipientSelectionException;
import it.unina.picus.communications.domain.SelectionMode;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.api.RecipientQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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

@WebMvcTest(CommunicationController.class)
@WithMockUser(roles = "BANCO")
class CommunicationControllerTest {

    private static final UUID PSICOLOGICO = UUID.randomUUID();

    @Autowired MockMvc mvc;
    @MockitoBean CommunicationService service;
    // Needed by UnreadCountAdvice, which @WebMvcTest loads with every controller.
    @MockitoBean CurrentUserProvider currentUser;
    // Needed by RecipientNameAdvice (organizations), loaded the same way.
    @MockitoBean RecipientQueryService recipients;

    @BeforeEach
    void formOptions() {
        when(service.selectableMeasures()).thenReturn(List.of(
                new MeasureDto(PSICOLOGICO, "Sostegno Psicologico", "Salute", "", true)));
        when(service.selectableRecipients()).thenReturn(List.of(
                new RecipientDto(UUID.randomUUID(), "OPT Caritas Aversa", RecipientType.OPT)));
    }

    @Test
    void showsTheFormWithTheThreeModesAndTheOptions() throws Exception {
        mvc.perform(get("/banco/comunicazioni/nuova"))
                .andExpect(status().isOk())
                .andExpect(view().name(CommunicationController.FORM_VIEW))
                .andExpect(content().string(containsString("stylesheet.css")))
                .andExpect(content().string(containsString("Nuova Comunicazione")))
                .andExpect(content().string(containsString("Compila i campi sottostanti per poter inoltrare una nuova comunicazione")))
                .andExpect(content().string(containsString("Tutti gli Utenti")))
                .andExpect(content().string(containsString("Per Misura erogata")))
                .andExpect(content().string(containsString("Utenti selezionati")))
                .andExpect(content().string(containsString("Sostegno Psicologico")))
                .andExpect(content().string(containsString("OPT Caritas Aversa")))
                .andExpect(content().string(containsString("Invia Comunicazione")));
    }

    // Scenario: Invio con successo di una comunicazione ad un gruppo target
    @Test
    void sendsByMeasureAndShowsTheConfirmation() throws Exception {
        when(service.send(any(), any(), any(), any())).thenReturn(UUID.randomUUID());

        mvc.perform(post("/banco/comunicazioni").with(csrf())
                        .param("mode", "BY_MEASURE")
                        .param("measureId", PSICOLOGICO.toString())
                        .param("subject", "Aggiornamento Linee Guida")
                        .param("body", "Testo dell'avviso"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/comunicazioni/nuova"))
                .andExpect(flash().attribute("successMessage", "Comunicazione inviata con successo"));

        verify(service).send(
                "Aggiornamento Linee Guida", "Testo dell'avviso", SelectionMode.BY_MEASURE, PSICOLOGICO);
    }

    @Test
    void confirmationIsShownAfterTheRedirect() throws Exception {
        mvc.perform(get("/banco/comunicazioni/nuova")
                        .flashAttr("successMessage", "Comunicazione inviata con successo"))
                .andExpect(content().string(containsString("Comunicazione inviata con successo")));
    }

    // Scenario: Blocco invio per mancanza di destinatari o contenuto
    @Test
    void blocksSendingWhenTextAndRecipientsAreMissing() throws Exception {
        mvc.perform(post("/banco/comunicazioni").with(csrf())
                        .param("subject", "Aggiornamento Linee Guida")
                        .param("body", ""))
                .andExpect(status().isOk())
                .andExpect(view().name(CommunicationController.FORM_VIEW))
                .andExpect(model().attributeHasFieldErrors("form", "body", "mode"))
                .andExpect(content().string(containsString("Il testo è obbligatorio")))
                .andExpect(content().string(containsString("Selezionare i destinatari")))
                .andExpect(content().string(containsString("is-invalid")))
                .andExpect(content().string(containsString("border-danger")));

        verify(service, never()).send(any(), any(), any(), any());
    }

    @Test
    void blocksSendingWhenSubjectIsMissing() throws Exception {
        mvc.perform(post("/banco/comunicazioni").with(csrf())
                        .param("mode", "ALL_USERS")
                        .param("subject", " ")
                        .param("body", "Testo"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "subject"));

        verify(service, never()).send(any(), any(), any(), any());
    }

    @Test
    void requiresAMeasureForByMeasure() throws Exception {
        mvc.perform(post("/banco/comunicazioni").with(csrf())
                        .param("mode", "BY_MEASURE")
                        .param("subject", "Oggetto")
                        .param("body", "Testo"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "measureId"));

        verify(service, never()).send(any(), any(), any(), any());
    }

    @Test
    void requiresARecipientForSingleUser() throws Exception {
        mvc.perform(post("/banco/comunicazioni").with(csrf())
                        .param("mode", "SINGLE_USER")
                        .param("subject", "Oggetto")
                        .param("body", "Testo"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "recipientId"));

        verify(service, never()).send(any(), any(), any(), any());
    }

    @Test
    void sendsToSelectedUsersWithMultipleRecipientIds() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(service.sendToSelectedUsers(any(), any(), any(), any())).thenReturn(UUID.randomUUID());

        mvc.perform(post("/banco/comunicazioni").with(csrf())
                        .param("mode", "SELECTED_USERS")
                        .param("recipientIds", first.toString())
                        .param("recipientIds", second.toString())
                        .param("subject", "Oggetto")
                        .param("body", "Testo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/comunicazioni/nuova"))
                .andExpect(flash().attribute("successMessage", "Comunicazione inviata con successo"));

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<java.util.List<UUID>> captor =
                org.mockito.ArgumentCaptor.forClass(java.util.List.class);
        verify(service).sendToSelectedUsers(eq("Oggetto"), eq("Testo"), captor.capture(), eq(List.of()));
        org.assertj.core.api.Assertions.assertThat(captor.getValue()).containsExactly(first, second);
    }

    @Test
    void requiresAtLeastOneRecipientForSelectedUsers() throws Exception {
        mvc.perform(post("/banco/comunicazioni").with(csrf())
                        .param("mode", "SELECTED_USERS")
                        .param("subject", "Oggetto")
                        .param("body", "Testo"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "recipientIds"));

        verify(service, never()).sendToSelectedUsers(any(), any(), any(), any());
        verify(service, never()).send(any(), any(), any(), any());
    }

    @Test
    void showsTheErrorWhenTheSelectionHasNoRecipients() throws Exception {
        when(service.send(any(), any(), any(), any())).thenThrow(
                new InvalidRecipientSelectionException("Nessun destinatario corrisponde alla selezione"));

        mvc.perform(post("/banco/comunicazioni").with(csrf())
                        .param("mode", "BY_MEASURE")
                        .param("measureId", PSICOLOGICO.toString())
                        .param("subject", "Oggetto")
                        .param("body", "Testo"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "mode"))
                .andExpect(content().string(containsString("Nessun destinatario corrisponde alla selezione")));
    }

    @Test
    void rejectsPostWithoutCsrfToken() throws Exception {
        mvc.perform(post("/banco/comunicazioni")
                        .param("mode", "ALL_USERS")
                        .param("subject", "Oggetto")
                        .param("body", "Testo"))
                .andExpect(status().isForbidden());

        verify(service, never()).send(any(), any(), any(), any());
    }
}
