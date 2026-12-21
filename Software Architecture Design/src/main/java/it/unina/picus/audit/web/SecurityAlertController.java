package it.unina.picus.audit.web;

import it.unina.picus.audit.application.AuditService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Pagina degli avvisi di sicurezza del Banco (ADR-029, QS#28), utile anche se l'email non arriva.
 * È sotto /banco/**, quindi protetta anche dalla regola della SecurityFilterChain (ADR-008).
 */
@Controller
@RequestMapping("/banco/sicurezza")
@PreAuthorize("hasRole('BANCO')")
public class SecurityAlertController {

    private final AuditService auditService;

    public SecurityAlertController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public String alerts(Model model) {
        model.addAttribute("alerts", auditService.latestAlerts());
        return "audit/sicurezza";
    }
}
