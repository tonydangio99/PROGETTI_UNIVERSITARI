package it.unina.picus.communications.web;

import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.communications.application.InboxItemView;
import it.unina.picus.communications.application.NotFoundException;
import it.unina.picus.communications.domain.ReceiptStatus;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.RecipientQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InboxController.class)
@WithMockUser(roles = "OPT")
class InboxControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean CommunicationService service;
    // Needed by UnreadCountAdvice, which @WebMvcTest loads with every controller.
    @MockitoBean CurrentUserProvider currentUser;
    // Needed by RecipientNameAdvice (organizations), loaded the same way.
    @MockitoBean RecipientQueryService recipients;

    @BeforeEach
    void currentUserIsAnOpt() {
        when(currentUser.currentRole()).thenReturn(Role.OPT);
    }

    // US#25: opening the only unread message must already show the badge decremented on the same page.
    @Test
    void badgeOnTheOpenedPageCountsTheMessageAsRead() throws Exception {
        UUID id = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now();
        when(service.open(id.toString())).thenReturn(new InboxItemView(
                id, "Aggiornamento Linee Guida", "Testo", "Tutti gli utenti", now, ReceiptStatus.LETTO, now));
        // The advice counts before open(), the controller after: 1 then 0.
        when(service.countUnreadForCurrentUser()).thenReturn(1L, 0L);

        mvc.perform(get("/comunicazioni/{id}", id))
                .andExpect(status().isOk())
                .andExpect(model().attribute("unreadCount", 0L));
    }

    // ADR-012: a malformed id reaches the service and gets the same 404 as a missing one, not a 400.
    @Test
    void idThatIsNotAUuidGives404() throws Exception {
        when(service.open("not-a-uuid")).thenThrow(new NotFoundException("Comunicazione non trovata"));

        mvc.perform(get("/comunicazioni/not-a-uuid"))
                .andExpect(status().isNotFound());

        verify(service).open("not-a-uuid");
    }

    @Test
    void communicationOfAnotherUserGives404() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.open(id.toString())).thenThrow(new NotFoundException("Comunicazione non trovata"));

        mvc.perform(get("/comunicazioni/{id}", id))
                .andExpect(status().isNotFound());
    }
}
