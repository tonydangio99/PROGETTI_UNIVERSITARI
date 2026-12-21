package it.unina.picus.identity.web;

import org.springframework.core.env.Profiles;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginController {

    private final Environment environment;

    public LoginController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/dashboard";
    }

    @GetMapping("/login")
    public String loginPage(Model model) {
        // Demo accounts are seeded only by the dev/demo profiles (DemoDataBootstrap):
        // show their credentials on the login page only in those profiles.
        model.addAttribute("showDemoAccounts",
                environment.acceptsProfiles(Profiles.of("dev", "demo")));
        return "login";
    }
}
