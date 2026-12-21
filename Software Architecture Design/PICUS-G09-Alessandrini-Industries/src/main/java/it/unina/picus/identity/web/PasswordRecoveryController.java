package it.unina.picus.identity.web;

import it.unina.picus.identity.application.PasswordRecoveryService;
import it.unina.picus.identity.application.PasswordRecoveryService.InvalidResetTokenException;
import it.unina.picus.identity.application.PasswordRecoveryService.PasswordValidationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
public class PasswordRecoveryController {

    private final PasswordRecoveryService passwordRecoveryService;

    public PasswordRecoveryController(PasswordRecoveryService passwordRecoveryService) {
        this.passwordRecoveryService = passwordRecoveryService;
    }

    @GetMapping("/forgot-password")
    public String forgotPasswordPage() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String submitForgotPassword(@RequestParam(name = "email", required = false) String email, Model model) {
        if (email == null || email.isBlank()) {
            model.addAttribute("error", "Inserisci un indirizzo email valido.");
            return "forgot-password";
        }
        passwordRecoveryService.requestReset(email);
        return "redirect:/forgot-password?sent";
    }

    @GetMapping("/reset-password")
    public String resetPasswordPage(@RequestParam(name = "token", required = false) String token, Model model) {
        boolean usable = passwordRecoveryService.isTokenUsable(token);
        model.addAttribute("tokenInvalid", !usable);
        model.addAttribute("token", token);
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String submitResetPassword(@RequestParam(name = "token", required = false) String token,
                                      @RequestParam(name = "newPassword", required = false) String newPassword,
                                      @RequestParam(name = "confirmPassword", required = false) String confirmPassword,
                                      Model model) {
        try {
            passwordRecoveryService.completeReset(token, newPassword, confirmPassword);
            return "redirect:/login?reset";
        } catch (InvalidResetTokenException ex) {
            model.addAttribute("tokenInvalid", true);
            model.addAttribute("tokenError", ex.getMessage());
            return "reset-password";
        } catch (PasswordValidationException ex) {
            model.addAttribute("tokenInvalid", false);
            model.addAttribute("token", token);
            model.addAttribute("validationErrors", ex.getErrors());
            return "reset-password";
        }
    }
}
