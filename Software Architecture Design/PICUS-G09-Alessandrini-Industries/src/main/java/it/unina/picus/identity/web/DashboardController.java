package it.unina.picus.identity.web;

import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.IdentityQueryService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.api.UserView;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

    private final IdentityQueryService identityQueryService;
    private final CurrentUserProvider currentUserProvider;

    public DashboardController(IdentityQueryService identityQueryService,
                               CurrentUserProvider currentUserProvider) {
        this.identityQueryService = identityQueryService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/dashboard")
    public String dispatchByRole() {
        Role role = currentUserProvider.currentRole();
        return switch (role) {
            case BANCO -> "redirect:/banco";
            case OPT -> "redirect:/opt";
            case OPERATORE -> "redirect:/operatore";
        };
    }

    @GetMapping({"/banco", "/banco/dashboard"})
    public String bancoDashboard(Authentication authentication, Model model) {
        return renderDashboard(authentication, model, "dashboard");
    }

    @GetMapping({"/opt", "/opt/dashboard"})
    public String optDashboard(Authentication authentication, Model model) {
        return renderDashboard(authentication, model, "dashboard");
    }

    @GetMapping({"/operatore", "/operatore/dashboard"})
    public String operatoreDashboard(Authentication authentication, Model model) {
        return renderDashboard(authentication, model, "dashboard");
    }

    private String renderDashboard(Authentication authentication, Model model, String viewName) {
        UserView currentUser = identityQueryService.findByEmail(authentication.getName())
                .orElseThrow();
        model.addAttribute("currentUser", currentUser);
        return viewName;
    }
}
