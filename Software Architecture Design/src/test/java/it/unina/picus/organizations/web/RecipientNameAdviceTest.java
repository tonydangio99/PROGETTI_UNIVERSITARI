package it.unina.picus.organizations.web;

import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.IdentityQueryService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.api.UserView;
import it.unina.picus.identity.web.DashboardController;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.requests.application.RequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The dashboard greets an OPT or Operatore with the name kept in organizations (ADR-005). */
@WebMvcTest(DashboardController.class)
class RecipientNameAdviceTest {

    private static final UUID ID = UUID.randomUUID();

    @Autowired MockMvc mvc;
    @MockitoBean IdentityQueryService identity;
    @MockitoBean CurrentUserProvider currentUser;
    @MockitoBean RecipientQueryService recipients;
    // Needed by UnreadCountAdvice (communications), which @WebMvcTest loads with every controller.
    @MockitoBean CommunicationService communications;
    @MockitoBean RequestService requests;

    @Test
    @WithMockUser(username = "aversa@opt.it", roles = "OPT")
    void optIsGreetedWithItsRecipientName() throws Exception {
        when(identity.findByEmail("aversa@opt.it")).thenReturn(Optional.of(
                new UserView(ID, "aversa@opt.it", "OPT", Role.OPT.getLabel())));
        when(currentUser.currentUserId()).thenReturn(ID);
        when(currentUser.currentRole()).thenReturn(Role.OPT);
        when(recipients.findByUserId(ID)).thenReturn(Optional.of(
                new RecipientDto(ID, "OPT Caritas Aversa", RecipientType.OPT)));
        when(communications.countUnreadForCurrentUser()).thenReturn(2L);
        when(requests.countUnseenRequestsForCurrentOpt()).thenReturn(3L);
        when(requests.countPendingAssignmentsForCurrentProvider()).thenReturn(1L);

        mvc.perform(get("/opt"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT Caritas Aversa")))
                .andExpect(content().string(containsString("class=\"dash-notif-count\">6<")))
                .andExpect(content().string(not(containsString("class=\"dash-nav-badge\""))))
                .andExpect(content().string(containsString("2 nuove")))
                .andExpect(content().string(containsString("3 aggiornate")))
                .andExpect(content().string(containsString("1 in attesa")));
    }

    @Test
    @WithMockUser(username = "admin@banco.it", roles = "BANCO")
    void bancoHasNoRecipientAndIsGreetedWithoutAName() throws Exception {
        when(identity.findByEmail("admin@banco.it")).thenReturn(Optional.of(
                new UserView(ID, "admin@banco.it", "BANCO", Role.BANCO.getLabel())));
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.countPendingRequestsForBanco()).thenReturn(4L);

        mvc.perform(get("/banco"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("admin@banco.it")))
                .andExpect(content().string(not(containsString("Benvenuto,"))))
                .andExpect(content().string(containsString("class=\"dash-notif-count\">4<")))
                .andExpect(content().string(not(containsString("class=\"dash-nav-badge\""))))
                .andExpect(content().string(containsString("4 in attesa")));
    }

    @Test
    @WithMockUser(username = "mirko@operatore.it", roles = "OPERATORE")
    void operatoreShowsExactOperatorCategoryInActiveRole() throws Exception {
        when(identity.findByEmail("mirko@operatore.it")).thenReturn(Optional.of(
                new UserView(ID, "mirko@operatore.it", "OPERATORE", Role.OPERATORE.getLabel())));
        when(currentUser.currentUserId()).thenReturn(ID);
        when(currentUser.currentRole()).thenReturn(Role.OPERATORE);
        when(recipients.findByUserId(ID)).thenReturn(Optional.of(
                new RecipientDto(ID, "Mirko Alessandrini", RecipientType.OPERATORE, OperatorCategory.INTERNO_BANCO)));

        mvc.perform(get("/operatore"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mirko Alessandrini")))
                .andExpect(content().string(containsString("Operatore interno al Banco")))
                .andExpect(content().string(not(containsString("Operatore (Interno / Esterno)"))));
    }

    @Test
    @WithMockUser(username = "rossi@operatore.it", roles = "OPERATORE")
    void legacyDemoOperatoreKeepsSpecificRoleLabelFromNameQualifier() throws Exception {
        when(identity.findByEmail("rossi@operatore.it")).thenReturn(Optional.of(
                new UserView(ID, "rossi@operatore.it", "OPERATORE", Role.OPERATORE.getLabel())));
        when(currentUser.currentUserId()).thenReturn(ID);
        when(currentUser.currentRole()).thenReturn(Role.OPERATORE);
        when(recipients.findByUserId(ID)).thenReturn(Optional.of(
                new RecipientDto(ID, "Dr. Marco Rossi (Operatore Interno)", RecipientType.OPERATORE)));

        mvc.perform(get("/operatore"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Dr. Marco Rossi")))
                .andExpect(content().string(containsString("Operatore Interno")))
                .andExpect(content().string(not(containsString("Operatore (Interno / Esterno)"))));
    }
}
