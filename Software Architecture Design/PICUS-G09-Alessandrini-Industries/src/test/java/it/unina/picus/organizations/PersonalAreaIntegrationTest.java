package it.unina.picus.organizations;

import it.unina.picus.identity.api.IdentityQueryService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.application.AccountAdministrationService;
import it.unina.picus.organizations.application.CreateAccountCommand;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PersonalAreaIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountAdministrationService accountAdministrationService;

    @Autowired
    private RecipientRepository recipientRepository;

    @Autowired
    private IdentityQueryService identityQueryService;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SessionRegistry sessionRegistry;

    @Test
    void unauthenticatedAccessRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/area-personale"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }

    @Test
    void bancoCanViewAndUpdateOwnEmail() throws Exception {
        String bancoEmail = "banco.area." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(bancoEmail, "password", Role.BANCO);

        mockMvc.perform(get("/area-personale").with(user(bancoEmail).roles("BANCO")))
                .andExpect(status().isOk())
                .andExpect(view().name("organizations/area-personale"))
                .andExpect(content().string(containsString("Area Personale")))
                .andExpect(content().string(containsString(bancoEmail)));

        String updatedBancoEmail = "banco.nuovo." + UUID.randomUUID() + "@banco.it";
        mockMvc.perform(post("/area-personale")
                        .with(user(bancoEmail).roles("BANCO"))
                        .with(csrf())
                        .param("email", updatedBancoEmail))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"));

        assertThat(identityQueryService.findByEmail(updatedBancoEmail)).isPresent();
    }

    @Test
    void operatorePagatoDalBancoCanEditNameSurnameGenderEmailAndIbanAndRecalculatesTaxCode() throws Exception {
        String email = "op.banco.area." + UUID.randomUUID() + "@test.it";
        UUID opId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPERATORE,
                email,
                "063049",
                "Via Roma 10",
                null,
                null,
                OperatorCategory.INTERNO_BANCO,
                "Mario",
                "Rossi",
                "M",
                LocalDate.of(1990, 5, 15),
                "F839",
                "IT60X0542811101000000123456",
                null
        ));

        Recipient before = recipientRepository.findById(opId).orElseThrow();

        mockMvc.perform(get("/area-personale").with(user(email).roles("OPERATORE")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("IBAN (Operatore pagato dal Banco)")));

        String newEmail = "op.banco.updated." + UUID.randomUUID() + "@test.it";
        mockMvc.perform(post("/area-personale")
                        .with(user(email).roles("OPERATORE"))
                        .with(csrf())
                        .param("firstName", "Maria")
                        .param("lastName", "Bianchi")
                        .param("gender", "F")
                        .param("email", newEmail)
                        .param("phone", "333 7654321")
                        .param("iban", "IT33X0542811101000000123457"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"));

        Recipient after = recipientRepository.findById(opId).orElseThrow();
        assertThat(after.getFirstName()).isEqualTo("Maria");
        assertThat(after.getLastName()).isEqualTo("Bianchi");
        assertThat(after.getName()).isEqualTo("Maria Bianchi");
        assertThat(after.getGender()).isEqualTo("F");
        assertThat(after.getContactEmail()).isEqualTo(newEmail);
        assertThat(after.getIban()).isEqualTo("IT33X0542811101000000123457");
        assertThat(after.getPhone()).isEqualTo("333 7654321");
        assertThat(after.getTaxCode()).isNotEqualTo(before.getTaxCode());
        assertThat(identityQueryService.findById(opId).orElseThrow().email()).isEqualTo(newEmail);
    }

    @Test
    void operatorePagatoDallaOptDoesNotSeeOrSaveIban() throws Exception {
        String email = "op.opt.area." + UUID.randomUUID() + "@test.it";
        UUID opId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPERATORE,
                email,
                "063049",
                "Via Toledo 20",
                null,
                null,
                OperatorCategory.ESTERNO_OPT,
                "Luca",
                "Verdi",
                "M",
                LocalDate.of(1992, 3, 10),
                "F839",
                null,
                null
        ));

        mockMvc.perform(get("/area-personale").with(user(email).roles("OPERATORE")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("IBAN (Operatore pagato dal Banco)"))));

        String newEmail = "op.opt.updated." + UUID.randomUUID() + "@test.it";
        mockMvc.perform(post("/area-personale")
                        .with(user(email).roles("OPERATORE"))
                        .with(csrf())
                        .param("firstName", "Marco")
                        .param("lastName", "Neri")
                        .param("gender", "M")
                        .param("email", newEmail)
                        .param("iban", "IT28W8000000292100645211151"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"));

        Recipient after = recipientRepository.findById(opId).orElseThrow();
        assertThat(after.getFirstName()).isEqualTo("Marco");
        assertThat(after.getLastName()).isEqualTo("Neri");
        assertThat(after.getIban()).isNull();
        assertThat(after.getContactEmail()).isEqualTo(newEmail);
    }

    @Test
    void optCanUpdateStructureNameEmailAddressAndRejectsDuplicateEmail() throws Exception {
        String existingEmail = "other.banco." + UUID.randomUUID() + "@banco.it";
        identityService.registerUser(existingEmail, "password", Role.BANCO);

        String email = "opt.area." + UUID.randomUUID() + "@test.it";
        UUID optId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT,
                email,
                "063049",
                "Via Napoli 1",
                "OPT Test Area",
                "12345678903",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        ));

        mockMvc.perform(post("/area-personale")
                        .with(user(email).roles("OPT"))
                        .with(csrf())
                        .param("structureName", "OPT Test Aggiornata")
                        .param("email", email)
                        .param("taxCode", "12345678903")
                        .param("municipalityCode", "063049")
                        .param("address", "Via Nuova 99"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"));

        Recipient updated = recipientRepository.findById(optId).orElseThrow();
        assertThat(updated.getName()).isEqualTo("OPT Test Aggiornata");
        assertThat(updated.getAddress()).isEqualTo("Via Nuova 99");

        // Duplicate email check against existingEmail
        mockMvc.perform(post("/area-personale")
                        .with(user(email).roles("OPT"))
                        .with(csrf())
                        .param("structureName", "OPT Test Aggiornata")
                        .param("email", existingEmail)
                        .param("taxCode", "12345678903")
                        .param("municipalityCode", "063049")
                        .param("address", "Via Nuova 99"))
                .andExpect(status().isOk())
                .andExpect(view().name("organizations/area-personale"))
                .andExpect(model().attributeHasFieldErrors("personalAreaForm", "email"));
    }

    @Test
    void changePasswordRejectsInvalidInputsWithFieldErrors() throws Exception {
        String email = "pwd.err." + UUID.randomUUID() + "@banco.it";
        String initialPassword = "VecchiaPassword!1";
        UUID userId = identityService.registerUser(email, initialPassword, Role.BANCO);

        // 1. Password attuale errata
        mockMvc.perform(post("/area-personale/password")
                        .with(user(email).roles("BANCO"))
                        .with(csrf())
                        .param("currentPassword", "Sbagliata!12345")
                        .param("newPassword", "NuovaPassword!2")
                        .param("confirmPassword", "NuovaPassword!2"))
                .andExpect(status().isOk())
                .andExpect(view().name("organizations/area-personale"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "currentPassword"));

        // 2. Nuova password < 12 caratteri
        mockMvc.perform(post("/area-personale/password")
                        .with(user(email).roles("BANCO"))
                        .with(csrf())
                        .param("currentPassword", initialPassword)
                        .param("newPassword", "Corta!1")
                        .param("confirmPassword", "Corta!1"))
                .andExpect(status().isOk())
                .andExpect(view().name("organizations/area-personale"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "newPassword"));

        // 3. Nuova password uguale alla password attuale
        mockMvc.perform(post("/area-personale/password")
                        .with(user(email).roles("BANCO"))
                        .with(csrf())
                        .param("currentPassword", initialPassword)
                        .param("newPassword", initialPassword)
                        .param("confirmPassword", initialPassword))
                .andExpect(status().isOk())
                .andExpect(view().name("organizations/area-personale"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "newPassword"));

        // 4. Nuova password senza numero
        mockMvc.perform(post("/area-personale/password")
                        .with(user(email).roles("BANCO"))
                        .with(csrf())
                        .param("currentPassword", initialPassword)
                        .param("newPassword", "PasswordSenzaNumero!")
                        .param("confirmPassword", "PasswordSenzaNumero!"))
                .andExpect(status().isOk())
                .andExpect(view().name("organizations/area-personale"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "newPassword"));

        // 5. Nuova password senza carattere speciale
        mockMvc.perform(post("/area-personale/password")
                        .with(user(email).roles("BANCO"))
                        .with(csrf())
                        .param("currentPassword", initialPassword)
                        .param("newPassword", "PasswordConNumero123")
                        .param("confirmPassword", "PasswordConNumero123"))
                .andExpect(status().isOk())
                .andExpect(view().name("organizations/area-personale"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "newPassword"));

        // 6. Conferma non coincidente
        mockMvc.perform(post("/area-personale/password")
                        .with(user(email).roles("BANCO"))
                        .with(csrf())
                        .param("currentPassword", initialPassword)
                        .param("newPassword", "NuovaPassword!2")
                        .param("confirmPassword", "DiversaPassword!2"))
                .andExpect(status().isOk())
                .andExpect(view().name("organizations/area-personale"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "confirmPassword"));

        UserAccount unchanged = userAccountRepository.findById(userId).orElseThrow();
        assertThat(passwordEncoder.matches(initialPassword, unchanged.getPasswordHash())).isTrue();
    }

    @Test
    void validPasswordChangeUpdatesHashClearsMustChangeRegeneratesSessionAndExpiresOtherSessions() throws Exception {
        String email = "pwd.ok." + UUID.randomUUID() + "@opt.it";
        String initialPassword = "VecchiaPassword!1";
        // L'OPT deve avere anche il profilo Recipient, altrimenti l'area personale non si carica
        UUID userId = accountAdministrationService.createAccount(new CreateAccountCommand(
                Role.OPT, email, "063049", "Via Roma 1", "OPT Password", "12345678903",
                null, null, null, null, null, null, null, null
        ));
        String initialPasswordHash = passwordEncoder.encode(initialPassword);

        // Simula account con password nota e mustChangePassword=true
        UserAccount initial = userAccountRepository.findById(userId).orElseThrow();
        userAccountRepository.save(new UserAccount(
                initial.getId(),
                initial.getEmail(),
                initialPasswordHash,
                initial.getRole(),
                true,
                0,
                null,
                true,
                Instant.now().plus(Duration.ofHours(24))
        ));

        MockHttpSession currentSession = new MockHttpSession();
        String oldSessionId = currentSession.getId();
        String otherSessionId = "other-session-" + UUID.randomUUID();

        UserDetails principal = User.withUsername(email)
                .password(initialPasswordHash)
                .roles("OPT")
                .build();
        sessionRegistry.registerNewSession(oldSessionId, principal);
        sessionRegistry.registerNewSession(otherSessionId, principal);

        MvcResult result = mockMvc.perform(post("/area-personale/password")
                        .session(currentSession)
                        .with(user(email).roles("OPT"))
                        .with(csrf())
                        .param("currentPassword", initialPassword)
                        .param("newPassword", "NuovaPasswordSicura!2026")
                        .param("confirmPassword", "NuovaPasswordSicura!2026"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/area-personale"))
                .andExpect(flash().attribute("passwordSuccessMessage", "Password modificata"))
                .andReturn();

        String regeneratedSessionId = result.getRequest().getSession(false).getId();
        assertThat(regeneratedSessionId).isNotEqualTo(oldSessionId);

        UserAccount updated = userAccountRepository.findById(userId).orElseThrow();
        assertThat(passwordEncoder.matches("NuovaPasswordSicura!2026", updated.getPasswordHash())).isTrue();
        assertThat(updated.isMustChangePassword()).isFalse();
        assertThat(updated.getTemporaryPasswordExpiresAt()).isNull();

        SessionInformation currentSessionInfo = sessionRegistry.getSessionInformation(oldSessionId);
        SessionInformation otherSessionInfo = sessionRegistry.getSessionInformation(otherSessionId);
        assertThat(currentSessionInfo).isNotNull();
        assertThat(currentSessionInfo.isExpired()).isFalse();
        assertThat(otherSessionInfo).isNotNull();
        assertThat(otherSessionInfo.isExpired()).isTrue();
    }
}
