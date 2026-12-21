package it.unina.picus.organizations.web;

import it.unina.picus.communications.api.UnreadCommunicationDto;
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
import it.unina.picus.reporting.api.PendingReviewReportNotificationDto;
import it.unina.picus.reporting.api.RejectedReportNotificationDto;
import it.unina.picus.reporting.application.BancoReportingService;
import it.unina.picus.reporting.application.QuarterlyReportService;
import it.unina.picus.requests.api.PendingAssignmentNotificationDto;
import it.unina.picus.requests.api.PendingRequestNotificationDto;
import it.unina.picus.requests.api.RequestUpdateNotificationDto;
import it.unina.picus.requests.application.RequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The navbar bell lists the pending things of the current role (pending requests
 * and quarterly reports for the Banco; unread communications, updated requests
 * and pending assignments for OPT/Operatore) instead of navigating away.
 */
@WebMvcTest(DashboardController.class)
class NotificationsAdviceTest {

    private static final UUID ID = UUID.randomUUID();

    @Autowired MockMvc mvc;
    @MockitoBean IdentityQueryService identity;
    @MockitoBean CurrentUserProvider currentUser;
    @MockitoBean RecipientQueryService recipients;
    @MockitoBean CommunicationService communications;
    @MockitoBean RequestService requests;
    @MockitoBean BancoReportingService reporting;
    @MockitoBean QuarterlyReportService quarterlyReports;
    // I service concreti implementano anche i contratti api del menu notifiche (ADR-003):
    // stubbarli qui verifica il consumo via interfaccia, come nell'app reale a bean unico.

    @Test
    @WithMockUser(username = "admin@banco.it", roles = "BANCO")
    void bancoBellListsPendingRequestsAndQuarterlyReportsWithLinks() throws Exception {
        when(identity.findByEmail("admin@banco.it")).thenReturn(Optional.of(
                new UserView(ID, "admin@banco.it", "BANCO", Role.BANCO.getLabel())));
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(requests.countPendingRequestsForBanco()).thenReturn(1L);
        when(reporting.countReportsAwaitingBancoReview()).thenReturn(1L);

        UUID requestId = UUID.randomUUID();
        when(requests.pendingRequestsForBanco()).thenReturn(List.of(
                new PendingRequestNotificationDto(requestId, "OPT Caritas Aversa", "Sostegno psicologico",
                        LocalDateTime.of(2026, 12, 10, 9, 30))));
        UUID reportId = UUID.randomUUID();
        when(reporting.reportsAwaitingBancoReview()).thenReturn(List.of(
                new PendingReviewReportNotificationDto(reportId, "Dr. Marco Rossi", "2026 – T4",
                        LocalDateTime.of(2026, 12, 11, 8, 15))));

        mvc.perform(get("/banco"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Hai ricevuto una nuova richiesta da: OPT Caritas Aversa (Sostegno psicologico)")))
                .andExpect(content().string(containsString("href=\"/banco/richieste/" + requestId + "\"")))
                .andExpect(content().string(containsString(
                        "Hai ricevuto una nuova scheda trimestrale da: Dr. Marco Rossi (2026 – T4)")))
                .andExpect(content().string(containsString(
                        "href=\"/banco/rendicontazione/schede/" + reportId + "\"")))
                .andExpect(content().string(containsString("class=\"dash-notif-count\">2<")))
                // Card Sicurezza della dashboard Banco, con la sua immagine
                .andExpect(content().string(containsString("href=\"/banco/sicurezza\"")))
                .andExpect(content().string(containsString("/images/card-sicurezza.jpg")));
    }

    @Test
    @WithMockUser(username = "aversa@opt.it", roles = "OPT")
    void optBellListsUnreadCommunicationsUpdatesAndPendingAssignments() throws Exception {
        when(identity.findByEmail("aversa@opt.it")).thenReturn(Optional.of(
                new UserView(ID, "aversa@opt.it", "OPT", Role.OPT.getLabel())));
        when(currentUser.currentUserId()).thenReturn(ID);
        when(currentUser.currentRole()).thenReturn(Role.OPT);

        UUID communicationId = UUID.randomUUID();
        when(communications.unreadNotificationsForCurrentUser()).thenReturn(List.of(
                new UnreadCommunicationDto(communicationId, "Circolare importante",
                        LocalDateTime.of(2026, 12, 11, 10, 0))));
        when(requests.unseenUpdatesForCurrentOpt()).thenReturn(List.of(
                new RequestUpdateNotificationDto("Sostegno psicologico",
                        LocalDateTime.of(2026, 12, 11, 11, 0))));
        when(requests.pendingAssignmentsForCurrentProvider()).thenReturn(List.of(
                new PendingAssignmentNotificationDto("Tutela legale", "Napoli",
                        LocalDateTime.of(2026, 12, 11, 12, 0))));

        mvc.perform(get("/opt"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Nuova comunicazione dal Banco: Circolare importante")))
                .andExpect(content().string(containsString("href=\"/comunicazioni/" + communicationId + "\"")))
                .andExpect(content().string(containsString(
                        "La tua richiesta per Sostegno psicologico è stata aggiornata")))
                .andExpect(content().string(containsString(
                        "Hai ricevuto un nuovo incarico: Tutela legale da Napoli")));
    }

    @Test
    @WithMockUser(username = "mirko@operatore.it", roles = "OPERATORE")
    void operatoreBellListsRejectedQuarterlyReport() throws Exception {
        when(identity.findByEmail("mirko@operatore.it")).thenReturn(Optional.of(
                new UserView(ID, "mirko@operatore.it", "OPERATORE", Role.OPERATORE.getLabel())));
        when(currentUser.currentUserId()).thenReturn(ID);
        when(currentUser.currentRole()).thenReturn(Role.OPERATORE);
        // The Schede card only renders for Banco-funded operators (US#117 AC1).
        when(recipients.findByUserId(ID)).thenReturn(Optional.of(
                new RecipientDto(ID, "Mirko Alessandrini", RecipientType.OPERATORE, OperatorCategory.INTERNO_BANCO)));
        when(quarterlyReports.countRejectedReportsForCurrentOperator()).thenReturn(1L);

        UUID reportId = UUID.randomUUID();
        when(quarterlyReports.rejectedReportsForCurrentOperator()).thenReturn(List.of(
                new RejectedReportNotificationDto(reportId, "2026 – T4",
                        LocalDateTime.of(2026, 12, 11, 9, 0))));

        mvc.perform(get("/operatore"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1 aggiornamento")))
                .andExpect(content().string(containsString(
                        "Il Banco ha rifiutato la tua scheda trimestrale (2026 – T4)")))
                .andExpect(content().string(containsString(
                        "href=\"/schede/" + reportId + "/sezioni/1\"")));
    }

    @Test
    @WithMockUser(username = "admin@banco.it", roles = "BANCO")
    void profileMenuOffersLightDarkThemeToggle() throws Exception {
        when(identity.findByEmail("admin@banco.it")).thenReturn(Optional.of(
                new UserView(ID, "admin@banco.it", "BANCO", Role.BANCO.getLabel())));

        mvc.perform(get("/banco"))
                .andExpect(status().isOk())
                // Init script in testa (applica il tema prima del paint e lo ricorda)
                .andExpect(content().string(containsString("picus-theme")))
                // Toggle Chiaro/Scuro nel menu del profilo
                .andExpect(content().string(containsString("id=\"themeLight\"")))
                .andExpect(content().string(containsString("id=\"themeDark\"")))
                .andExpect(content().string(containsString("Chiaro")))
                .andExpect(content().string(containsString("Scuro")));
    }

    @Test
    @WithMockUser(username = "mirko@operatore.it", roles = "OPERATORE")
    void bellShowsEmptyStateWhenNothingIsPending() throws Exception {
        when(identity.findByEmail("mirko@operatore.it")).thenReturn(Optional.of(
                new UserView(ID, "mirko@operatore.it", "OPERATORE", Role.OPERATORE.getLabel())));
        when(currentUser.currentUserId()).thenReturn(ID);
        when(currentUser.currentRole()).thenReturn(Role.OPERATORE);

        mvc.perform(get("/operatore"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nessuna notifica")));
    }
}
