package it.unina.picus.organizations.web;

import it.unina.picus.communications.api.CommunicationNotificationQueryService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.application.NavbarNotificationView;
import it.unina.picus.reporting.api.RejectedReportsNotificationQueryService;
import it.unina.picus.reporting.api.ReportsAwaitingReviewNotificationQueryService;
import it.unina.picus.requests.api.RequestNotificationQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Aggregates the navbar bell notifications for the current role (unread
 * communications, request updates, pending assignments, and - for the Banco -
 * pending requests and quarterly reports awaiting review) into
 * {@code navbarNotifications}. The bell badge totals come from the existing
 * count advices; this list only itemizes at most the 10 most recent ones.
 * Each source is optional and failure-tolerant, like the other badge advices.
 *
 * <p>Cross-module access goes only through the {@code api} contracts of the
 * communications, requests and reporting modules (ADR-003): this advice never
 * imports their application or domain types.
 */
@ControllerAdvice
public class NotificationsAdvice {

    private static final Logger log = LoggerFactory.getLogger(NotificationsAdvice.class);
    private static final int MAX_NOTIFICATIONS = 10;

    private final ObjectProvider<CommunicationNotificationQueryService> communicationNotificationsProvider;
    private final ObjectProvider<RequestNotificationQueryService> requestNotificationsProvider;
    private final ObjectProvider<ReportsAwaitingReviewNotificationQueryService> awaitingReportsProvider;
    private final ObjectProvider<RejectedReportsNotificationQueryService> rejectedReportsProvider;
    private final ObjectProvider<CurrentUserProvider> currentUserProvider;

    public NotificationsAdvice(ObjectProvider<CommunicationNotificationQueryService> communicationNotificationsProvider,
                               ObjectProvider<RequestNotificationQueryService> requestNotificationsProvider,
                               ObjectProvider<ReportsAwaitingReviewNotificationQueryService> awaitingReportsProvider,
                               ObjectProvider<RejectedReportsNotificationQueryService> rejectedReportsProvider,
                               ObjectProvider<CurrentUserProvider> currentUserProvider) {
        this.communicationNotificationsProvider = communicationNotificationsProvider;
        this.requestNotificationsProvider = requestNotificationsProvider;
        this.awaitingReportsProvider = awaitingReportsProvider;
        this.rejectedReportsProvider = rejectedReportsProvider;
        this.currentUserProvider = currentUserProvider;
    }

    @ModelAttribute("navbarNotifications")
    public List<NavbarNotificationView> populateNavbarNotifications(Authentication authentication) {
        CurrentUserProvider currentUser = currentUserProvider.getIfAvailable();
        if (currentUser == null || !isAuthenticated(authentication)) {
            return List.of();
        }
        try {
            Role role = currentUser.currentRole();
            List<NavbarNotificationView> notifications = new ArrayList<>();
            if (role == Role.BANCO) {
                notifications.addAll(bancoRequestNotifications());
                notifications.addAll(bancoReportNotifications());
            } else if (role == Role.OPT || role == Role.OPERATORE) {
                notifications.addAll(communicationNotifications());
                notifications.addAll(pendingAssignmentNotifications());
                if (role == Role.OPT) {
                    notifications.addAll(requestUpdateNotifications());
                }
                if (role == Role.OPERATORE) {
                    notifications.addAll(rejectedReportNotifications());
                }
            }
            notifications.sort(Comparator.comparing(NavbarNotificationView::occurredAt,
                    Comparator.nullsLast(Comparator.reverseOrder())));
            return notifications.stream().limit(MAX_NOTIFICATIONS).toList();
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private List<NavbarNotificationView> communicationNotifications() {
        CommunicationNotificationQueryService service = communicationNotificationsProvider.getIfAvailable();
        if (service == null) {
            return List.of();
        }
        try {
            var unread = service.unreadNotificationsForCurrentUser();
            if (unread == null) {
                return List.of();
            }
            return unread.stream()
                    .map(item -> new NavbarNotificationView(
                            "Nuova comunicazione dal Banco: " + item.subject(),
                            "/comunicazioni/" + item.communicationId(),
                            item.sentAt()))
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("Notifiche comunicazioni non disponibili: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<NavbarNotificationView> requestUpdateNotifications() {
        RequestNotificationQueryService service = requestNotificationsProvider.getIfAvailable();
        if (service == null) {
            return List.of();
        }
        try {
            var updates = service.unseenUpdatesForCurrentOpt();
            if (updates == null) {
                return List.of();
            }
            return updates.stream()
                    .map(view -> new NavbarNotificationView(
                            "La tua richiesta per " + view.measureName() + " è stata aggiornata",
                            "/richieste",
                            view.lastStatusChangeAt()))
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("Notifiche richieste aggiornate non disponibili: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<NavbarNotificationView> pendingAssignmentNotifications() {
        RequestNotificationQueryService service = requestNotificationsProvider.getIfAvailable();
        if (service == null) {
            return List.of();
        }
        try {
            var assignments = service.pendingAssignmentsForCurrentProvider();
            if (assignments == null) {
                return List.of();
            }
            return assignments.stream()
                    .map(view -> new NavbarNotificationView(
                            "Hai ricevuto un nuovo incarico: " + view.measureName() + " da " + view.requesterCity(),
                            "/incarichi",
                            view.proposedAt()))
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("Notifiche incarichi non disponibili: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<NavbarNotificationView> rejectedReportNotifications() {
        RejectedReportsNotificationQueryService service = rejectedReportsProvider.getIfAvailable();
        if (service == null) {
            return List.of();
        }
        try {
            var rejected = service.rejectedReportsForCurrentOperator();
            if (rejected == null) {
                return List.of();
            }
            return rejected.stream()
                    .map(view -> new NavbarNotificationView(
                            "Il Banco ha rifiutato la tua scheda trimestrale (" + view.periodShortLabel() + ")",
                            "/schede/" + view.reportId() + "/sezioni/1",
                            view.updatedAt()))
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("Notifiche schede rifiutate non disponibili: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<NavbarNotificationView> bancoRequestNotifications() {
        RequestNotificationQueryService service = requestNotificationsProvider.getIfAvailable();
        if (service == null) {
            return List.of();
        }
        try {
            var pending = service.pendingRequestsForBanco();
            if (pending == null) {
                return List.of();
            }
            return pending.stream()
                    .map(view -> new NavbarNotificationView(
                            "Hai ricevuto una nuova richiesta da: " + view.requesterName() + " (" + view.measureName() + ")",
                            "/banco/richieste/" + view.requestId(),
                            view.createdAt()))
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("Notifiche richieste Banco non disponibili: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<NavbarNotificationView> bancoReportNotifications() {
        ReportsAwaitingReviewNotificationQueryService service = awaitingReportsProvider.getIfAvailable();
        if (service == null) {
            return List.of();
        }
        try {
            var awaiting = service.reportsAwaitingBancoReview();
            if (awaiting == null) {
                return List.of();
            }
            return awaiting.stream()
                    .map(view -> new NavbarNotificationView(
                            "Hai ricevuto una nuova scheda trimestrale da: " + view.operatorName()
                                    + " (" + view.periodShortLabel() + ")",
                            "/banco/rendicontazione/schede/" + view.reportId(),
                            view.submittedAt()))
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("Notifiche schede Banco non disponibili: {}", ex.getMessage());
            return List.of();
        }
    }

    private static boolean isAuthenticated(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
