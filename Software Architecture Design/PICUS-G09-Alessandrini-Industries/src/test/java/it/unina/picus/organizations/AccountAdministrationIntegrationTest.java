package it.unina.picus.organizations;

import it.unina.picus.identity.api.AccountProvisioningService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import it.unina.picus.mail.api.MailService;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.application.AccountAdministrationService;
import it.unina.picus.organizations.application.CreateAccountCommand;
import it.unina.picus.organizations.application.DuplicateEmailException;
import it.unina.picus.organizations.application.DuplicateTaxCodeException;
import it.unina.picus.organizations.application.UpdateAccountCommand;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

@SpringBootTest
class AccountAdministrationIntegrationTest {

    @Autowired AccountAdministrationService accountAdmin;
    @Autowired RecipientRepository recipientRepository;
    @Autowired UserAccountRepository userAccountRepository;

    @MockitoSpyBean AccountProvisioningService accountProvisioningService;
    @MockitoSpyBean MailService mailService;

    @Test
    void createsOptAccountAtomicallyWithSameIdAndTemporaryPassword() {
        String email = "nuova.opt." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        String taxCode = uniquePartitaIva();
        CreateAccountCommand cmd = new CreateAccountCommand(
                Role.OPT,
                email,
                "061005",
                "Via Roma 12",
                "OPT San Giuseppe Aversa",
                taxCode,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        UUID id = accountAdmin.createAccount(cmd);

        Recipient recipient = recipientRepository.findById(id).orElseThrow();
        UserAccount account = userAccountRepository.findById(id).orElseThrow();

        assertThat(recipient.getType()).isEqualTo(RecipientType.OPT);
        assertThat(recipient.getName()).isEqualTo("OPT San Giuseppe Aversa");
        assertThat(recipient.getTaxCode()).isEqualTo(taxCode);
        assertThat(recipient.getCity()).isEqualTo("Aversa (CE)");
        assertThat(recipient.getAddress()).isEqualTo("Via Roma 12");

        assertThat(account.getEmail()).isEqualTo(email);
        assertThat(account.getRole()).isEqualTo(Role.OPT);
        assertThat(account.isActive()).isTrue();
        assertThat(account.isMustChangePassword()).isTrue();
        assertThat(account.getTemporaryPasswordExpiresAt()).isAfter(Instant.now().plusSeconds(71 * 3600));

        verify(mailService, timeout(2000)).send(eq(email), eq("welcome-account"), anyMap());
    }

    @Test
    void createsOperatoreInternoWithCalculatedCodiceFiscaleAndIban() {
        String email = "mario.rossi." + UUID.randomUUID().toString().substring(0, 6) + "@operatore.it";
        CreateAccountCommand cmd = new CreateAccountCommand(
                Role.OPERATORE,
                email,
                "063049",
                "Corso Umberto I, 24",
                null,
                null,
                OperatorCategory.INTERNO_BANCO,
                "Mario",
                "Rossi",
                "M",
                LocalDate.of(1985, 5, 15),
                "Roma",
                "IT60X0542811101000000123456",
                null
        );

        UUID id = accountAdmin.createAccount(cmd);
        Recipient recipient = recipientRepository.findById(id).orElseThrow();

        assertThat(recipient.getType()).isEqualTo(RecipientType.OPERATORE);
        assertThat(recipient.getOperatorCategory()).isEqualTo(OperatorCategory.INTERNO_BANCO);
        assertThat(recipient.getTaxCode()).isEqualTo("RSSMRA85E15H501V");
        assertThat(recipient.getIban()).isEqualTo("IT60X0542811101000000123456");
        assertThat(recipient.getAddress()).isEqualTo("Corso Umberto I, 24");
    }

    @Test
    void createsOperatoreEsternoOptWithoutIban() {
        String email = "giulia.bianchi." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        CreateAccountCommand cmd = new CreateAccountCommand(
                Role.OPERATORE,
                email,
                "063049",
                "Via Toledo 105",
                null,
                null,
                OperatorCategory.ESTERNO_OPT,
                "Giulia",
                "Bianchi",
                "F",
                LocalDate.of(1990, 8, 22),
                "Napoli",
                null,
                null
        );

        UUID id = accountAdmin.createAccount(cmd);
        Recipient recipient = recipientRepository.findById(id).orElseThrow();

        assertThat(recipient.getOperatorCategory()).isEqualTo(OperatorCategory.ESTERNO_OPT);
        assertThat(recipient.getTaxCode()).isEqualTo("BNCGLI90M62F839E");
        assertThat(recipient.getIban()).isNull();
        assertThat(recipient.getAddress()).isEqualTo("Via Toledo 105");
    }

    @Test
    void createsAndUpdatesOperatoreWithPhoneNumberAndRejectsInvalidPhone() {
        String email = "phone.verdi." + UUID.randomUUID().toString().substring(0, 6) + "@operatore.it";
        CreateAccountCommand cmd = new CreateAccountCommand(
                Role.OPERATORE, email, "063049", "Via Roma 1", null, null,
                OperatorCategory.INTERNO_BANCO, "Paolo", "Verdi", "M",
                LocalDate.of(1990, 1, 20), "Napoli", "IT60X0542811101000000123456", null,
                "333 1234567");

        UUID id = accountAdmin.createAccount(cmd);

        assertThat(recipientRepository.findById(id).orElseThrow().getPhone()).isEqualTo("333 1234567");
        assertThat(accountAdmin.getManagedAccountForEdit(id).phone()).isEqualTo("333 1234567");
        assertThat(accountAdmin.listAllManagedAccounts().stream()
                .filter(a -> a.id().equals(id)).findFirst().orElseThrow().phone())
                .isEqualTo("333 1234567");

        accountAdmin.updateAccount(id, new UpdateAccountCommand(
                Role.OPERATORE, email, "063049", "Via Roma 1", null, null,
                OperatorCategory.INTERNO_BANCO, "Paolo", "Verdi", "M",
                LocalDate.of(1990, 1, 20), "Napoli", "IT60X0542811101000000123456", null,
                "081 5551234"));
        assertThat(recipientRepository.findById(id).orElseThrow().getPhone()).isEqualTo("081 5551234");

        String badEmail = "badphone." + UUID.randomUUID().toString().substring(0, 6) + "@operatore.it";
        CreateAccountCommand badCmd = new CreateAccountCommand(
                Role.OPERATORE, badEmail, "063049", "Via Roma 1", null, null,
                OperatorCategory.INTERNO_BANCO, "Paolo", "Verdi", "M",
                LocalDate.of(1990, 1, 20), "Napoli", "IT60X0542811101000000123456", null,
                "abc!!");
        assertThatThrownBy(() -> accountAdmin.createAccount(badCmd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Numero di telefono non valido");
    }

    @Test
    void rejectsMissingAddress() {
        String email = "noaddr." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        CreateAccountCommand cmd = new CreateAccountCommand(
                Role.OPT, email, null, "   ", "OPT Senza Indirizzo", "00111220158",
                null, null, null, null, null, null, null, null
        );

        assertThatThrownBy(() -> accountAdmin.createAccount(cmd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("L'indirizzo è obbligatorio");
    }

    @Test
    void rejectsDuplicateEmail() {
        String email = "duplicata." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        CreateAccountCommand cmd = new CreateAccountCommand(
                Role.OPT, email, null, "Via Garibaldi 1", "OPT Uno", "00111220158",
                null, null, null, null, null, null, null, null
        );
        accountAdmin.createAccount(cmd);

        assertThatThrownBy(() -> accountAdmin.createAccount(cmd))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessage("Email già presente");
    }

    @Test
    void rejectsDuplicateTaxCodeOnOptCreation() {
        String taxCode = uniquePartitaIva();
        accountAdmin.createAccount(new CreateAccountCommand(
                Role.OPT, "cf.uno." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it",
                null, "Via Garibaldi 1", "OPT Uno", taxCode,
                null, null, null, null, null, null, null, null
        ));

        CreateAccountCommand duplicate = new CreateAccountCommand(
                Role.OPT, "cf.due." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it",
                null, "Via Garibaldi 2", "OPT Due", taxCode,
                null, null, null, null, null, null, null, null
        );
        assertThatThrownBy(() -> accountAdmin.createAccount(duplicate))
                .isInstanceOf(DuplicateTaxCodeException.class)
                .hasMessage("Codice Fiscale o P.IVA già presente");
    }

    @Test
    void rejectsDuplicateCalculatedTaxCodeOnOperatoreCreation() {
        accountAdmin.createAccount(new CreateAccountCommand(
                Role.OPERATORE, "paolo.uno." + UUID.randomUUID().toString().substring(0, 6) + "@op.it",
                "063049", "Via Milano 1", null, null,
                OperatorCategory.ESTERNO_OPT, "Paolo", "Neri", "M",
                LocalDate.of(1975, 1, 20), "Milano", null, null
        ));

        // Same person (same calculated codice fiscale), different email: blocked.
        CreateAccountCommand duplicate = new CreateAccountCommand(
                Role.OPERATORE, "paolo.due." + UUID.randomUUID().toString().substring(0, 6) + "@op.it",
                "063049", "Via Milano 2", null, null,
                OperatorCategory.ESTERNO_OPT, "Paolo", "Neri", "M",
                LocalDate.of(1975, 1, 20), "Milano", null, null
        );
        assertThatThrownBy(() -> accountAdmin.createAccount(duplicate))
                .isInstanceOf(DuplicateTaxCodeException.class)
                .hasMessage("Codice Fiscale già presente");
    }

    @Test
    void rejectsUpdateToAnotherAccountsTaxCode() {
        String taxCodeA = uniquePartitaIva();
        accountAdmin.createAccount(new CreateAccountCommand(
                Role.OPT, "upd.a." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it",
                null, "Via Uno 1", "OPT A", taxCodeA,
                null, null, null, null, null, null, null, null
        ));
        String emailB = "upd.b." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        UUID idB = accountAdmin.createAccount(new CreateAccountCommand(
                Role.OPT, emailB, null, "Via Due 2", "OPT B", uniquePartitaIva(),
                null, null, null, null, null, null, null, null
        ));

        UpdateAccountCommand updateToDuplicate = new UpdateAccountCommand(
                Role.OPT, emailB, null, "Via Due 2", "OPT B", taxCodeA,
                null, null, null, null, null, null, null, null
        );
        assertThatThrownBy(() -> accountAdmin.updateAccount(idB, updateToDuplicate))
                .isInstanceOf(DuplicateTaxCodeException.class)
                .hasMessage("Codice Fiscale o P.IVA già presente");
    }

    /** A valid 11-digit Partita IVA different at every call (shared in-memory DB). */
    private static String uniquePartitaIva() {
        long first10 = Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 10_000_000_000L);
        String firstTen = String.format("%010d", first10);
        int sum = 0;
        for (int i = 0; i < firstTen.length(); i++) {
            int digit = firstTen.charAt(i) - '0';
            if (i % 2 == 0) {
                sum += digit;
            } else {
                int doubled = digit * 2;
                sum += doubled > 9 ? doubled - 9 : doubled;
            }
        }
        return firstTen + ((10 - (sum % 10)) % 10);
    }

    @Test
    void rollsBackRecipientWhenIdentityAccountCreationFails() {
        String email = "rollback." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        doThrow(new RuntimeException("Errore simulato identity"))
                .when(accountProvisioningService).createAccount(any(), eq(email), eq(Role.OPT));

        CreateAccountCommand cmd = new CreateAccountCommand(
                Role.OPT, email, null, "Via Mazzini 5", "OPT Rollback", uniquePartitaIva(),
                null, null, null, null, null, null, null, null
        );

        assertThatThrownBy(() -> accountAdmin.createAccount(cmd))
                .isInstanceOf(RuntimeException.class);

        assertThat(recipientRepository.findAllActive())
                .noneMatch(r -> email.equals(r.getContactEmail()));
    }

    @Test
    void deletesAccountFromBothRecipientAndIdentity() {
        String email = "delete." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        CreateAccountCommand cmd = new CreateAccountCommand(
                Role.OPT, email, null, "Via Roma 10", "OPT Da Eliminare", uniquePartitaIva(),
                null, null, null, null, null, null, null, null
        );
        UUID id = accountAdmin.createAccount(cmd);

        assertThat(recipientRepository.findById(id)).isPresent();
        assertThat(userAccountRepository.findById(id)).isPresent();

        accountAdmin.deleteAccount(id);

        assertThat(recipientRepository.findById(id)).isEmpty();
        assertThat(userAccountRepository.findById(id)).isEmpty();
    }

    @Test
    void updatesExistingAccountRecalculatesCfAndPreservesOfferedMeasures() {
        String email = "edit." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        CreateAccountCommand createCmd = new CreateAccountCommand(
                Role.OPT, email, null, "Via Roma 1", "OPT Originale", uniquePartitaIva(),
                null, null, null, null, null, null, null, null
        );
        UUID id = accountAdmin.createAccount(createCmd);

        String newEmail = "updated." + UUID.randomUUID().toString().substring(0, 6) + "@operatore.it";
        UpdateAccountCommand updateCmd = new UpdateAccountCommand(
                Role.OPERATORE, newEmail, null, "Via Nuova 9", null, null,
                OperatorCategory.INTERNO_BANCO, "Mario", "Rossi", "M",
                LocalDate.of(1985, 5, 16), "Roma", "IT60X0542811101000000123456", null
        );
        accountAdmin.updateAccount(id, updateCmd);

        var updatedRecipient = recipientRepository.findById(id).orElseThrow();
        var updatedUser = userAccountRepository.findById(id).orElseThrow();

        assertThat(updatedRecipient.getType()).isEqualTo(it.unina.picus.organizations.api.RecipientType.OPERATORE);
        assertThat(updatedRecipient.getOperatorCategory()).isEqualTo(OperatorCategory.INTERNO_BANCO);
        assertThat(updatedRecipient.getName()).isEqualTo("Mario Rossi");
        assertThat(updatedRecipient.getTaxCode()).isEqualTo("RSSMRA85E16H501X");
        assertThat(updatedRecipient.getIban()).isEqualTo("IT60X0542811101000000123456");
        assertThat(updatedRecipient.getContactEmail()).isEqualTo(newEmail);
        assertThat(updatedUser.getEmail()).isEqualTo(newEmail);
        assertThat(updatedUser.getRole()).isEqualTo(Role.OPERATORE);
    }

    @Test
    void updatesPreExistingSeededOptWithNullTaxCodeAndAddress() {
        UUID id = UUID.randomUUID();
        String email = "seeded." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        accountProvisioningService.createAccount(id, email, Role.OPT);
        recipientRepository.save(new it.unina.picus.organizations.domain.Recipient(
                id, "OPT Seeded", it.unina.picus.organizations.api.RecipientType.OPT,
                "Aversa (CE)", "061005", email, "081-5550101",
                java.util.Set.of(), java.util.Set.of(), true
        ));

        String newEmail = "seeded.new." + UUID.randomUUID().toString().substring(0, 6) + "@opt.it";
        UpdateAccountCommand updateCmd = new UpdateAccountCommand(
                Role.OPT, newEmail, "061005", null, "OPT Seeded Aggiornata", null,
                null, null, null, null, null, null, null, null
        );
        accountAdmin.updateAccount(id, updateCmd);

        var updated = recipientRepository.findById(id).orElseThrow();
        assertThat(updated.getName()).isEqualTo("OPT Seeded Aggiornata");
        assertThat(updated.getContactEmail()).isEqualTo(newEmail);
        assertThat(updated.getPhone()).isEqualTo("081-5550101");
    }
}
