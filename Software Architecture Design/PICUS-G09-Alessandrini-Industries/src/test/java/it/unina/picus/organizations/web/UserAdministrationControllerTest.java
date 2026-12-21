package it.unina.picus.organizations.web;

import it.unina.picus.communications.application.CommunicationService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.infrastructure.SecurityConfig;
import it.unina.picus.identity.web.RoleBasedSuccessHandler;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.application.AccountAdministrationService;
import it.unina.picus.organizations.application.CreateAccountCommand;
import it.unina.picus.organizations.application.CsvImportException;
import it.unina.picus.organizations.application.CsvUserImportService;
import it.unina.picus.organizations.application.DuplicateEmailException;
import it.unina.picus.organizations.application.DuplicateTaxCodeException;
import it.unina.picus.organizations.application.EditAccountView;
import it.unina.picus.organizations.application.ManagedAccountView;
import it.unina.picus.organizations.application.OrganizationService;
import it.unina.picus.organizations.application.UpdateAccountCommand;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserAdministrationController.class)
@Import({SecurityConfig.class, RoleBasedSuccessHandler.class})
class UserAdministrationControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean AccountAdministrationService accountAdministrationService;
    @MockitoBean CsvUserImportService csvUserImportService;
    @MockitoBean OrganizationService organizationService;
    @MockitoBean CommunicationService communications;
    @MockitoBean CurrentUserProvider currentUser;

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoCanAccessAccountCreationForm() throws Exception {
        when(organizationService.selectableMunicipalities()).thenReturn(List.of());

        mvc.perform(get("/banco/utenti/nuovo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Crea un nuovo account")))
                .andExpect(content().string(containsString("Operatore Interno")))
                .andExpect(content().string(containsString("Operatore Esterno (Banco)")))
                .andExpect(content().string(containsString("Operatore Esterno (OPT)")))
                .andExpect(content().string(containsString("Indirizzo della Sede")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void bancoUserListShowsButtonWithoutPlusAndStyledTable() throws Exception {
        when(accountAdministrationService.listAllManagedAccounts()).thenReturn(List.of());

        mvc.perform(get("/banco/utenti"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Gestione Utenti (OPT &amp; Operatori)")))
                .andExpect(content().string(containsString(">Nuovo Account</a>")))
                .andExpect(content().string(containsString(">Importa Utenti da .CSV</button>")))
                .andExpect(content().string(containsString("csvConfirmBackdrop")))
                .andExpect(content().string(not(containsString("+ Nuovo Account"))));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optCannotAccessBancoUserAdministration() throws Exception {
        mvc.perform(get("/banco/utenti/nuovo"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void creatingBancoRoleAccountIsBlocked() throws Exception {
        when(organizationService.selectableMunicipalities()).thenReturn(List.of());

        mvc.perform(post("/banco/utenti/nuovo")
                        .with(csrf())
                        .param("role", "BANCO")
                        .param("email", "altro@banco.it"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Non è consentito creare account con ruolo Amministratore del Banco")));

        verify(accountAdministrationService, never()).createAccount(any());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void duplicateEmailShowsFieldValidationMessage() throws Exception {
        when(organizationService.selectableMunicipalities()).thenReturn(List.of());
        when(accountAdministrationService.createAccount(any()))
                .thenThrow(new DuplicateEmailException("Email già presente"));

        mvc.perform(post("/banco/utenti/nuovo")
                        .with(csrf())
                        .param("role", "OPT")
                        .param("email", "aversa@opt.it")
                        .param("structureName", "OPT Duplicata")
                        .param("taxCode", "00111220158"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Email già presente")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void duplicateTaxCodeShowsFieldValidationMessage() throws Exception {
        when(organizationService.selectableMunicipalities()).thenReturn(List.of());
        when(accountAdministrationService.createAccount(any()))
                .thenThrow(new DuplicateTaxCodeException("Codice Fiscale o P.IVA già presente"));

        mvc.perform(post("/banco/utenti/nuovo")
                        .with(csrf())
                        .param("role", "OPT")
                        .param("email", "nuova@opt.it")
                        .param("structureName", "OPT Duplicata")
                        .param("taxCode", "00111220158"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Codice Fiscale o P.IVA già presente")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void validOptSubmissionRedirectsToUserList() throws Exception {
        when(accountAdministrationService.createAccount(any())).thenReturn(UUID.randomUUID());

        mvc.perform(post("/banco/utenti/nuovo")
                        .with(csrf())
                        .param("accountType", "OPT")
                        .param("email", "nuova@opt.it")
                        .param("address", "Via Garibaldi 10")
                        .param("structureName", "OPT Nuova")
                        .param("taxCode", "00111220158"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/utenti"));

        ArgumentCaptor<CreateAccountCommand> captor = ArgumentCaptor.forClass(CreateAccountCommand.class);
        verify(accountAdministrationService).createAccount(captor.capture());
        CreateAccountCommand cmd = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(cmd.role()).isEqualTo(Role.OPT);
        org.assertj.core.api.Assertions.assertThat(cmd.address()).isEqualTo("Via Garibaldi 10");
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void validEsternoOptSubmissionMapsAccountTypeAndAddressWithoutIban() throws Exception {
        when(accountAdministrationService.createAccount(any())).thenReturn(UUID.randomUUID());

        mvc.perform(post("/banco/utenti/nuovo")
                        .with(csrf())
                        .param("accountType", "ESTERNO_OPT")
                        .param("email", "op.opt@opt.it")
                        .param("address", "Via Cavour 3")
                        .param("firstName", "Anna")
                        .param("lastName", "Verdi")
                        .param("gender", "F")
                        .param("birthDate", "1992-04-10")
                        .param("birthPlace", "Napoli")
                        .param("phone", "333 1234567"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/utenti"));

        ArgumentCaptor<CreateAccountCommand> captor = ArgumentCaptor.forClass(CreateAccountCommand.class);
        verify(accountAdministrationService).createAccount(captor.capture());
        CreateAccountCommand cmd = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(cmd.role()).isEqualTo(Role.OPERATORE);
        org.assertj.core.api.Assertions.assertThat(cmd.operatorCategory()).isEqualTo(OperatorCategory.ESTERNO_OPT);
        org.assertj.core.api.Assertions.assertThat(cmd.address()).isEqualTo("Via Cavour 3");
        org.assertj.core.api.Assertions.assertThat(cmd.iban()).isNull();
        org.assertj.core.api.Assertions.assertThat(cmd.phone()).isEqualTo("333 1234567");
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void italianBirthDateFormatIsAccepted() throws Exception {
        when(accountAdministrationService.createAccount(any())).thenReturn(UUID.randomUUID());

        mvc.perform(post("/banco/utenti/nuovo")
                        .with(csrf())
                        .param("accountType", "ESTERNO_OPT")
                        .param("email", "mirko.test@opt.it")
                        .param("address", "Via Massacciuccoli 48/50")
                        .param("firstName", "Mirko")
                        .param("lastName", "Alessandrini")
                        .param("gender", "M")
                        .param("birthDate", "27/01/1989")
                        .param("birthPlace", "Roma"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/utenti"));

        ArgumentCaptor<CreateAccountCommand> captor = ArgumentCaptor.forClass(CreateAccountCommand.class);
        verify(accountAdministrationService).createAccount(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().birthDate())
                .isEqualTo(java.time.LocalDate.of(1989, 1, 27));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void userListRendersPicusBadgesAndAddresses() throws Exception {
        when(accountAdministrationService.listAllManagedAccounts()).thenReturn(List.of(
                new ManagedAccountView(UUID.randomUUID(), "OPT Aversa", RecipientType.OPT, null,
                        "OPT", "opt@aversa.it", "00111220158", null, "Aversa (CE)", "Via Roma 1", true),
                new ManagedAccountView(UUID.randomUUID(), "Mario Rossi", RecipientType.OPERATORE,
                        OperatorCategory.INTERNO_BANCO, "Operatore interno al Banco",
                        "rossi@operatore.it", "RSSMRA85E15H501V", "IT60X0542811101000000123456",
                        "Napoli (NA)", "Corso Umberto 20", true, "333 1234567")
        ));

        mvc.perform(get("/banco/utenti"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("cat-category-pill")))
                .andExpect(content().string(containsString("Operatore interno al Banco")))
                .andExpect(content().string(containsString("Via Roma 1")))
                .andExpect(content().string(containsString("Corso Umberto 20")))
                .andExpect(content().string(containsString("Telefono")))
                .andExpect(content().string(containsString("333 1234567")))
                .andExpect(content().string(containsString("banco-detail-btn-outline-danger")))
                .andExpect(content().string(containsString("Rimuovi")))
                .andExpect(content().string(containsString("usr-btn-edit")))
                .andExpect(content().string(containsString("Modifica")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void editPageRendersPrefilledAccount() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(accountAdministrationService.getManagedAccountForEdit(accountId))
                .thenReturn(new EditAccountView(
                        accountId,
                        "Mario Rossi",
                        Role.OPERATORE,
                        "rossi@operatore.it",
                        null,
                        "Via Roma 10",
                        null,
                        "RSSMRA85E15H501V",
                        OperatorCategory.INTERNO_BANCO,
                        "Mario",
                        "Rossi",
                        "M",
                        java.time.LocalDate.of(1985, 5, 15),
                        "Roma",
                        "IT60X0542811101000000123456"
                ));

        mvc.perform(get("/banco/utenti/{id}/modifica", accountId))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Modifica Account")))
                .andExpect(content().string(containsString("rossi@operatore.it")))
                .andExpect(content().string(containsString("15/05/1985")))
                .andExpect(content().string(containsString("Salva modifiche")));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void editSubmissionDelegatesToServiceWithItalianBirthDate() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(accountAdministrationService.getManagedAccountForEdit(accountId))
                .thenReturn(new EditAccountView(
                        accountId, "Dr. Marco Rossi", Role.OPERATORE, "rossi@operatore.it",
                        null, null, null, null, OperatorCategory.INTERNO_BANCO,
                        null, null, null, null, null, null
                ));

        mvc.perform(post("/banco/utenti/{id}/modifica", accountId)
                        .with(csrf())
                        .param("accountType", "ESTERNO_BANCO")
                        .param("email", "marco.rossi@operatore.it")
                        .param("address", "Via Verdi 22")
                        .param("firstName", "Marco")
                        .param("lastName", "Rossi")
                        .param("gender", "M")
                        .param("birthDate", "12/03/1980")
                        .param("birthPlace", "Napoli")
                        .param("iban", "IT60X0542811101000000123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/utenti"));

        ArgumentCaptor<UpdateAccountCommand> captor = ArgumentCaptor.forClass(UpdateAccountCommand.class);
        verify(accountAdministrationService).updateAccount(org.mockito.ArgumentMatchers.eq(accountId), captor.capture());
        UpdateAccountCommand cmd = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(cmd.role()).isEqualTo(Role.OPERATORE);
        org.assertj.core.api.Assertions.assertThat(cmd.operatorCategory()).isEqualTo(OperatorCategory.ESTERNO_BANCO);
        org.assertj.core.api.Assertions.assertThat(cmd.email()).isEqualTo("marco.rossi@operatore.it");
        org.assertj.core.api.Assertions.assertThat(cmd.birthDate()).isEqualTo(java.time.LocalDate.of(1980, 3, 12));
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void removeAccountDelegatesToServiceAndRedirects() throws Exception {
        UUID accountId = UUID.randomUUID();
        mvc.perform(post("/banco/utenti/{id}/rimuovi", accountId).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/utenti"));

        verify(accountAdministrationService).deleteAccount(accountId);
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void csvImportSuccessRedirectsWithSuccessFlashMessage() throws Exception {
        byte[] content = "ruolo;email\nOPT;test@opt.it\n".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "utenti.csv", "text/csv", content);
        when(csvUserImportService.importUsers(content)).thenReturn(2);

        mvc.perform(multipart("/banco/utenti/importa-csv").file(file).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/utenti"))
                .andExpect(flash().attribute("successMessage", containsString("2 utenti importati con successo da CSV")));

        verify(csvUserImportService).importUsers(content);
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void csvImportRejectsNonCsvExtension() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "utenti.txt", "text/plain", "data".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/banco/utenti/importa-csv").file(file).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/utenti"))
                .andExpect(flash().attribute("errorMessage", containsString(".csv")));

        verify(csvUserImportService, never()).importUsers(any());
    }

    @Test
    @WithMockUser(roles = "BANCO")
    void csvImportServiceErrorSetsErrorFlashMessage() throws Exception {
        byte[] content = "ruolo;email\nOPT;bad\n".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "utenti.csv", "text/csv", content);
        when(csvUserImportService.importUsers(content))
                .thenThrow(new CsvImportException("Importazione CSV annullata: Riga 2: Email non valida"));

        mvc.perform(multipart("/banco/utenti/importa-csv").file(file).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/utenti"))
                .andExpect(flash().attribute("errorMessage", containsString("Riga 2")));
    }

    @Test
    @WithMockUser(roles = "OPT")
    void optCannotImportCsv() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "utenti.csv", "text/csv", "a;b".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/banco/utenti/importa-csv").file(file).with(csrf()))
                .andExpect(status().isNotFound());
    }
}
