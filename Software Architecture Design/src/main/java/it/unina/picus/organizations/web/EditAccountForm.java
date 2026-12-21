package it.unina.picus.organizations.web;

import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.application.EditAccountView;
import it.unina.picus.organizations.application.UpdateAccountCommand;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public class EditAccountForm {

    @NotNull(message = "Selezionare un ruolo")
    private Role role = Role.OPT;

    @NotBlank(message = "L'email è obbligatoria")
    @Email(message = "Inserire un indirizzo email valido")
    @Size(max = 255, message = "L'email non può superare 255 caratteri")
    private String email;

    private String municipalityCode;

    @Size(max = 255, message = "L'indirizzo non può superare 255 caratteri")
    private String address;

    // Campi OPT
    @Size(max = 200, message = "Il nome struttura non può superare 200 caratteri")
    private String structureName;

    @Size(max = 16, message = "Il Codice Fiscale / Partita IVA non può superare 16 caratteri")
    private String taxCode;

    // Campi Operatore
    private OperatorCategory operatorCategory = OperatorCategory.INTERNO_BANCO;

    @Size(max = 100, message = "Il nome non può superare 100 caratteri")
    private String firstName;

    @Size(max = 100, message = "Il cognome non può superare 100 caratteri")
    private String lastName;

    private String gender = "M";

    private LocalDate birthDate;

    @Size(max = 120, message = "Il luogo di nascita non può superare 120 caratteri")
    private String birthPlace;

    @Size(max = 34, message = "L'IBAN non può superare 34 caratteri")
    private String iban;

    @Size(max = 16, message = "Il Codice Fiscale non può superare 16 caratteri")
    private String taxCodeOverride;

    @Size(max = 20, message = "Il numero di telefono non può superare 20 caratteri")
    @Pattern(regexp = "^$|^[+0-9][0-9 .\\-/]*$", message = "Inserire un numero di telefono valido")
    private String phone;

    public static EditAccountForm fromView(EditAccountView view) {
        EditAccountForm form = new EditAccountForm();
        form.setRole(view.role());
        form.setEmail(view.email());
        form.setMunicipalityCode(view.municipalityCode());
        form.setAddress(view.address());
        form.setStructureName(view.structureName());
        form.setTaxCode(view.role() == Role.OPT ? view.taxCode() : null);
        form.setOperatorCategory(view.operatorCategory() != null
                ? view.operatorCategory()
                : OperatorCategory.INTERNO_BANCO);
        form.setFirstName(view.firstName());
        form.setLastName(view.lastName());
        form.setGender(view.gender() != null && !view.gender().isBlank() ? view.gender() : "M");
        form.setBirthDate(view.birthDate());
        form.setBirthPlace(view.birthPlace());
        form.setIban(view.iban());
        form.setPhone(view.phone());
        return form;
    }

    public UpdateAccountCommand toCommand() {
        return new UpdateAccountCommand(
                role,
                email,
                municipalityCode,
                address,
                structureName,
                taxCode,
                operatorCategory,
                firstName,
                lastName,
                gender,
                birthDate,
                birthPlace,
                iban,
                taxCodeOverride,
                phone
        );
    }

    public String getAccountType() {
        if (role == null || role == Role.OPT) {
            return "OPT";
        }
        return operatorCategory != null ? operatorCategory.name() : OperatorCategory.INTERNO_BANCO.name();
    }

    public void setAccountType(String accountType) {
        if (accountType == null || accountType.isBlank()) {
            return;
        }
        if ("OPT".equals(accountType)) {
            this.role = Role.OPT;
            return;
        }
        if ("BANCO".equals(accountType)) {
            this.role = Role.BANCO;
            return;
        }
        this.role = Role.OPERATORE;
        this.operatorCategory = OperatorCategory.valueOf(accountType);
    }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getMunicipalityCode() { return municipalityCode; }
    public void setMunicipalityCode(String municipalityCode) { this.municipalityCode = municipalityCode; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getStructureName() { return structureName; }
    public void setStructureName(String structureName) { this.structureName = structureName; }

    public String getTaxCode() { return taxCode; }
    public void setTaxCode(String taxCode) { this.taxCode = taxCode; }

    public OperatorCategory getOperatorCategory() { return operatorCategory; }
    public void setOperatorCategory(OperatorCategory operatorCategory) { this.operatorCategory = operatorCategory; }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }

    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }

    public String getBirthPlace() { return birthPlace; }
    public void setBirthPlace(String birthPlace) { this.birthPlace = birthPlace; }

    public String getIban() { return iban; }
    public void setIban(String iban) { this.iban = iban; }

    public String getTaxCodeOverride() { return taxCodeOverride; }
    public void setTaxCodeOverride(String taxCodeOverride) { this.taxCodeOverride = taxCodeOverride; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
}
