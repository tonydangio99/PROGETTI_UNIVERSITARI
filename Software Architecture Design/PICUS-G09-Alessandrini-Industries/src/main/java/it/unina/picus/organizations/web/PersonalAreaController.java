package it.unina.picus.organizations.web;

import it.unina.picus.identity.api.PasswordChangeService;
import it.unina.picus.identity.api.PasswordChangeValidationException;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.application.DuplicateEmailException;
import it.unina.picus.organizations.application.OrganizationService;
import it.unina.picus.organizations.application.PersonalAreaService;
import it.unina.picus.organizations.application.PersonalAreaView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Controller per l'Area Personale di ciascun attore autenticato (ADR-022).
 */
@Controller
@RequestMapping("/area-personale")
public class PersonalAreaController {

    private final PersonalAreaService personalAreaService;
    private final OrganizationService organizationService;
    private final PasswordChangeService passwordChangeService;

    public PersonalAreaController(PersonalAreaService personalAreaService,
                                  OrganizationService organizationService,
                                  PasswordChangeService passwordChangeService) {
        this.personalAreaService = personalAreaService;
        this.organizationService = organizationService;
        this.passwordChangeService = passwordChangeService;
    }

    @GetMapping
    public String showPersonalArea(Model model) {
        PersonalAreaView profile = personalAreaService.getCurrentPersonalArea();
        populateModel(model, profile);
        return "organizations/area-personale";
    }

    @PostMapping
    public String updatePersonalArea(@Valid @ModelAttribute("personalAreaForm") PersonalAreaForm form,
                                     BindingResult bindingResult,
                                     Model model,
                                     HttpServletRequest request,
                                     RedirectAttributes redirectAttributes) {
        PersonalAreaView profile = personalAreaService.getCurrentPersonalArea();
        if (bindingResult.hasErrors()) {
            populateModel(model, profile);
            return "organizations/area-personale";
        }

        try {
            personalAreaService.updateCurrentPersonalArea(form.toCommand());
        } catch (DuplicateEmailException ex) {
            bindingResult.rejectValue("email", "duplicateEmail", ex.getMessage());
            populateModel(model, profile);
            return "organizations/area-personale";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateModel(model, profile);
            return "organizations/area-personale";
        }

        HttpSession session = request.getSession(false);
        if (session != null) {
            session.setAttribute(
                    HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                    SecurityContextHolder.getContext()
            );
        }

        redirectAttributes.addFlashAttribute("successMessage",
                "Dati personali aggiornati con successo.");
        return "redirect:/area-personale";
    }

    @PostMapping("/password")
    public String changePassword(@ModelAttribute("changePasswordForm") ChangePasswordForm form,
                                 BindingResult bindingResult,
                                 Model model,
                                 HttpServletRequest request,
                                 RedirectAttributes redirectAttributes) {
        PersonalAreaView profile = personalAreaService.getCurrentPersonalArea();
        HttpSession existingSession = request.getSession(false);
        String currentSessionId = existingSession != null ? existingSession.getId() : null;

        try {
            passwordChangeService.changeOwnPassword(
                    form.getCurrentPassword(),
                    form.getNewPassword(),
                    form.getConfirmPassword(),
                    currentSessionId
            );
        } catch (PasswordChangeValidationException ex) {
            for (PasswordChangeValidationException.FieldError err : ex.getFieldErrors()) {
                bindingResult.rejectValue(err.field(), "invalidPassword", err.message());
            }
            populateModel(model, profile);
            return "organizations/area-personale";
        }

        if (existingSession != null) {
            request.changeSessionId();
        }

        redirectAttributes.addFlashAttribute("passwordSuccessMessage", "Password modificata");
        return "redirect:/area-personale";
    }

    private void populateModel(Model model, PersonalAreaView profile) {
        model.addAttribute("profile", profile);
        if (!model.containsAttribute("personalAreaForm")) {
            model.addAttribute("personalAreaForm", PersonalAreaForm.fromView(profile));
        }
        if (!model.containsAttribute("changePasswordForm")) {
            model.addAttribute("changePasswordForm", new ChangePasswordForm());
        }
        if (profile.role() == Role.OPT) {
            model.addAttribute("municipalities", organizationService.selectableMunicipalities());
        }
    }
}
