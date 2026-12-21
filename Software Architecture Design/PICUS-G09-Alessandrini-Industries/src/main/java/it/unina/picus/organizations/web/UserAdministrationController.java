package it.unina.picus.organizations.web;

import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.application.AccountAdministrationService;
import it.unina.picus.organizations.application.CsvImportException;
import it.unina.picus.organizations.application.CsvUserImportService;
import it.unina.picus.organizations.application.DuplicateEmailException;
import it.unina.picus.organizations.application.DuplicateTaxCodeException;
import it.unina.picus.organizations.application.EditAccountView;
import it.unina.picus.organizations.application.OrganizationService;
import it.unina.picus.organizations.infrastructure.CadastralCodeRegistry;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.beans.PropertyEditorSupport;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/banco/utenti")
@PreAuthorize("hasRole('BANCO')")
public class UserAdministrationController {

    private final AccountAdministrationService accountAdministrationService;
    private final CsvUserImportService csvUserImportService;
    private final OrganizationService organizationService;
    private final ObjectProvider<CadastralCodeRegistry> cadastralCodeRegistryProvider;

    public UserAdministrationController(AccountAdministrationService accountAdministrationService,
                                        CsvUserImportService csvUserImportService,
                                        OrganizationService organizationService,
                                        ObjectProvider<CadastralCodeRegistry> cadastralCodeRegistryProvider) {
        this.accountAdministrationService = accountAdministrationService;
        this.csvUserImportService = csvUserImportService;
        this.organizationService = organizationService;
        this.cadastralCodeRegistryProvider = cadastralCodeRegistryProvider;
    }

    @InitBinder({"createAccountForm", "editAccountForm"})
    public void initBirthDateBinder(WebDataBinder binder) {
        DateTimeFormatter italian = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        binder.registerCustomEditor(LocalDate.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String text) {
                if (text == null || text.isBlank()) {
                    setValue(null);
                    return;
                }
                String trimmed = text.trim();
                try {
                    setValue(LocalDate.parse(trimmed, italian));
                } catch (DateTimeParseException ex) {
                    try {
                        setValue(LocalDate.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE));
                    } catch (DateTimeParseException ex2) {
                        throw new IllegalArgumentException("Inserire la data nel formato gg/mm/yyyy");
                    }
                }
            }

            @Override
            public String getAsText() {
                LocalDate value = (LocalDate) getValue();
                return value != null ? value.format(italian) : "";
            }
        });
    }

    @GetMapping
    public String listAccounts(Model model) {
        model.addAttribute("accounts", accountAdministrationService.listAllManagedAccounts());
        return "organizations/utenti";
    }

    @GetMapping("/nuovo")
    public String showCreateForm(Model model) {
        if (!model.containsAttribute("createAccountForm")) {
            model.addAttribute("createAccountForm", new CreateAccountForm());
        }
        populateFormModel(model);
        return "organizations/utente-nuovo";
    }

    @PostMapping("/nuovo")
    public String createAccount(@Valid @ModelAttribute("createAccountForm") CreateAccountForm form,
                                BindingResult bindingResult,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (form.getRole() == Role.BANCO) {
            bindingResult.rejectValue("role", "invalidRole",
                    "Non è consentito creare account con ruolo Amministratore del Banco");
        }
        if (bindingResult.hasErrors()) {
            populateFormModel(model);
            return "organizations/utente-nuovo";
        }

        try {
            accountAdministrationService.createAccount(form.toCommand());
        } catch (DuplicateEmailException ex) {
            bindingResult.rejectValue("email", "duplicateEmail", ex.getMessage());
            populateFormModel(model);
            return "organizations/utente-nuovo";
        } catch (DuplicateTaxCodeException ex) {
            bindingResult.rejectValue(form.getRole() == Role.OPT ? "taxCode" : "taxCodeOverride",
                    "duplicateTaxCode", ex.getMessage());
            populateFormModel(model);
            return "organizations/utente-nuovo";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormModel(model);
            return "organizations/utente-nuovo";
        }

        redirectAttributes.addFlashAttribute("successMessage",
                "Account creato con successo. Email di benvenuto con password temporanea inviata.");
        return "redirect:/banco/utenti";
    }

    @GetMapping("/{id}/modifica")
    public String showEditForm(@PathVariable UUID id, Model model, RedirectAttributes redirectAttributes) {
        EditAccountView view;
        try {
            view = accountAdministrationService.getManagedAccountForEdit(id);
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/banco/utenti";
        }
        if (!model.containsAttribute("editAccountForm")) {
            model.addAttribute("editAccountForm", EditAccountForm.fromView(view));
        }
        populateEditModel(model, view);
        return "organizations/utente-modifica";
    }

    @PostMapping("/{id}/modifica")
    public String updateAccount(@PathVariable UUID id,
                                @Valid @ModelAttribute("editAccountForm") EditAccountForm form,
                                BindingResult bindingResult,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        EditAccountView view;
        try {
            view = accountAdministrationService.getManagedAccountForEdit(id);
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/banco/utenti";
        }

        if (form.getRole() == Role.BANCO) {
            bindingResult.rejectValue("role", "invalidRole",
                    "Non è consentito assegnare il ruolo Amministratore del Banco");
        }
        if (bindingResult.hasErrors()) {
            populateEditModel(model, view);
            return "organizations/utente-modifica";
        }

        try {
            accountAdministrationService.updateAccount(id, form.toCommand());
        } catch (DuplicateEmailException ex) {
            bindingResult.rejectValue("email", "duplicateEmail", ex.getMessage());
            populateEditModel(model, view);
            return "organizations/utente-modifica";
        } catch (DuplicateTaxCodeException ex) {
            bindingResult.rejectValue(form.getRole() == Role.OPT ? "taxCode" : "taxCodeOverride",
                    "duplicateTaxCode", ex.getMessage());
            populateEditModel(model, view);
            return "organizations/utente-modifica";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateEditModel(model, view);
            return "organizations/utente-modifica";
        }

        redirectAttributes.addFlashAttribute("successMessage",
                "Account aggiornato con successo.");
        return "redirect:/banco/utenti";
    }

    @PostMapping("/{id}/credenziali")
    public String resendCredentials(@PathVariable UUID id, RedirectAttributes redirectAttributes) {
        try {
            accountAdministrationService.resendCredentials(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Nuova password temporanea generata e inviata via email.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/banco/utenti";
    }

    @PostMapping("/{id}/rimuovi")
    public String removeAccount(@PathVariable UUID id, RedirectAttributes redirectAttributes) {
        try {
            accountAdministrationService.deleteAccount(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Account rimosso definitivamente.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/banco/utenti";
    }

    @PostMapping("/importa-csv")
    public String importUsersFromCsv(@RequestParam("file") MultipartFile file,
                                     RedirectAttributes redirectAttributes) {
        if (file == null || file.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Selezionare un file CSV non vuoto.");
            return "redirect:/banco/utenti";
        }
        String originalFilename = file.getOriginalFilename();
        if (originalFilename != null && !originalFilename.isBlank()
                && !originalFilename.toLowerCase().endsWith(".csv")) {
            redirectAttributes.addFlashAttribute("errorMessage", "Il file selezionato deve avere estensione .csv.");
            return "redirect:/banco/utenti";
        }
        try {
            int importedCount = csvUserImportService.importUsers(file.getBytes());
            String label = importedCount == 1 ? "utente importato" : "utenti importati";
            redirectAttributes.addFlashAttribute("successMessage",
                    importedCount + " " + label + " con successo da CSV. Email con password temporanea inviate.");
        } catch (CsvImportException | IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (IOException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", "Errore nella lettura del file CSV.");
        }
        return "redirect:/banco/utenti";
    }

    private void populateFormModel(Model model) {
        model.addAttribute("assignableRoles", List.of(Role.OPT, Role.OPERATORE));
        model.addAttribute("operatorCategories", OperatorCategory.values());
        model.addAttribute("municipalities", organizationService.selectableMunicipalities());
        CadastralCodeRegistry registry = cadastralCodeRegistryProvider.getIfAvailable();
        model.addAttribute("cadastralEntries", registry != null ? registry.findAll() : List.of());
    }

    private void populateEditModel(Model model, EditAccountView view) {
        populateFormModel(model);
        model.addAttribute("accountId", view.id());
        model.addAttribute("accountDisplayName", view.displayName());
        model.addAttribute("currentTaxCode", view.taxCode());
    }
}
