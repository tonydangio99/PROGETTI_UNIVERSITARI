package it.unina.picus.organizations.web;

import it.unina.picus.organizations.application.PersonalAreaView;
import it.unina.picus.organizations.application.UpdatePersonalAreaCommand;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Form backing object per la pagina Area Personale (ADR-022).
 */
public class PersonalAreaForm {

    @NotBlank(message = "L'email è obbligatoria")
    @Email(message = "Inserire un indirizzo email valido")
    @Size(max = 255, message = "L'email non può superare 255 caratteri")
    private String email;

    @Size(max = 120, message = "Il nome non può superare 120 caratteri")
    private String firstName;

    @Size(max = 120, message = "Il cognome non può superare 120 caratteri")
    private String lastName;

    private String gender;

    @Size(max = 34, message = "L'IBAN non può superare 34 caratteri")
    private String iban;

    @Size(max = 255, message = "Il nome della struttura non può superare 255 caratteri")
    private String structureName;

    @Size(max = 16, message = "Il Codice Fiscale / P. IVA non può superare 16 caratteri")
    private String taxCode;

    private String municipalityCode;

    @Size(max = 255, message = "L'indirizzo non può superare 255 caratteri")
    private String address;

    @Size(max = 20, message = "Il numero di telefono non può superare 20 caratteri")
    @Pattern(regexp = "^$|^[+0-9][0-9 .\\-/]*$", message = "Inserire un numero di telefono valido")
    private String phone;

    public static PersonalAreaForm fromView(PersonalAreaView view) {
        PersonalAreaForm form = new PersonalAreaForm();
        form.setEmail(view.email());
        form.setFirstName(view.firstName());
        form.setLastName(view.lastName());
        form.setGender(view.gender());
        form.setIban(view.iban());
        form.setStructureName(view.structureName());
        form.setTaxCode(view.taxCode());
        form.setMunicipalityCode(view.municipalityCode());
        form.setAddress(view.address());
        form.setPhone(view.phone());
        return form;
    }

    public UpdatePersonalAreaCommand toCommand() {
        return new UpdatePersonalAreaCommand(
                email,
                firstName,
                lastName,
                gender,
                iban,
                structureName,
                taxCode,
                municipalityCode,
                address,
                phone
        );
    }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }

    public String getIban() { return iban; }
    public void setIban(String iban) { this.iban = iban; }

    public String getStructureName() { return structureName; }
    public void setStructureName(String structureName) { this.structureName = structureName; }

    public String getTaxCode() { return taxCode; }
    public void setTaxCode(String taxCode) { this.taxCode = taxCode; }

    public String getMunicipalityCode() { return municipalityCode; }
    public void setMunicipalityCode(String municipalityCode) { this.municipalityCode = municipalityCode; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
}
