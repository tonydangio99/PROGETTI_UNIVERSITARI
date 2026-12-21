package it.unina.picus.organizations;

import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.application.CsvImportException;
import it.unina.picus.organizations.application.CsvUserImportService;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class CsvUserImportServiceIntegrationTest {

    @Autowired CsvUserImportService csvUserImportService;
    @Autowired RecipientRepository recipientRepository;
    @Autowired UserAccountRepository userAccountRepository;

    @Test
    void importsOptAndOperatorsFromSemicolonCsvWithBomAndItalianDate() {
        String csv = "\uFEFF"
                + "ruolo;email;comune;indirizzo;nomeStruttura;codiceFiscale;nome;cognome;sesso;dataNascita;luogoNascita;iban;telefono\n"
                + "OPT;csv-opt-1@picus.it;Napoli;Via Toledo 10;OPT CSV Uno;07612345673;;;;;;;0811234567\n"
                + "INTERNO_BANCO;csv-op-1@picus.it;Salerno;Corso Vittorio Emanuele 5;;;Mario;Rossi;M;15/05/1985;Napoli;IT60X0542811101000000123456;347 1234567\n"
                + "ESTERNO_OPT;csv-op-2@picus.it;Aversa;Via Roma 22;;;Laura;Bianchi;F;20/08/1990;Roma;;3337654321\n";

        int imported = csvUserImportService.importUsers(csv.getBytes(StandardCharsets.UTF_8));

        assertThat(imported).isEqualTo(3);

        UserAccount optAccount = userAccountRepository.findByEmail("csv-opt-1@picus.it").orElseThrow();
        Recipient opt = recipientRepository.findById(optAccount.getId()).orElseThrow();
        assertThat(opt.getType()).isEqualTo(RecipientType.OPT);
        assertThat(opt.getName()).isEqualTo("OPT CSV Uno");
        assertThat(opt.getTaxCode()).isEqualTo("07612345673");
        assertThat(opt.getAddress()).isEqualTo("Via Toledo 10");
        assertThat(opt.getPhone()).isEqualTo("0811234567");

        UserAccount internoAccount = userAccountRepository.findByEmail("csv-op-1@picus.it").orElseThrow();
        Recipient interno = recipientRepository.findById(internoAccount.getId()).orElseThrow();
        assertThat(interno.getType()).isEqualTo(RecipientType.OPERATORE);
        assertThat(interno.getOperatorCategory()).isEqualTo(OperatorCategory.INTERNO_BANCO);
        assertThat(interno.getIban()).isEqualTo("IT60X0542811101000000123456");
        assertThat(interno.getTaxCode()).isNotBlank();
        assertThat(interno.getPhone()).isEqualTo("347 1234567");

        UserAccount esternoOptAccount = userAccountRepository.findByEmail("csv-op-2@picus.it").orElseThrow();
        Recipient esternoOpt = recipientRepository.findById(esternoOptAccount.getId()).orElseThrow();
        assertThat(esternoOpt.getOperatorCategory()).isEqualTo(OperatorCategory.ESTERNO_OPT);
        assertThat(esternoOpt.getIban()).isNull();
        assertThat(esternoOpt.getPhone()).isEqualTo("3337654321");
        assertThat(esternoOptAccount.getRole()).isEqualTo(Role.OPERATORE);
    }

    @Test
    void rollsBackEntireImportWhenAnyRowHasValidationError() {
        String csv = "ruolo,email,comune,indirizzo,nomeStruttura,codiceFiscale,nome,cognome,sesso,dataNascita,luogoNascita,iban\n"
                + "OPT,csv-rollback-ok@picus.it,Napoli,Via Duomo 1,OPT Valida,08912345678,,,,,,\n"
                + "INTERNO_BANCO,csv-rollback-bad@picus.it,Napoli,Via Duomo 2,,,Luca,Verdi,M,10/01/1980,Napoli,IBAN_NON_VALIDO\n";

        assertThatThrownBy(() -> csvUserImportService.importUsers(csv.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(CsvImportException.class)
                .hasMessageContaining("Riga 3");

        assertThat(userAccountRepository.findByEmail("csv-rollback-ok@picus.it")).isEmpty();
        assertThat(recipientRepository.findAllActive())
                .noneMatch(r -> "csv-rollback-ok@picus.it".equalsIgnoreCase(r.getContactEmail()));
    }

    @Test
    void rollsBackEntireImportWhenPhoneNumberIsInvalid() {
        String csv = "ruolo,email,comune,indirizzo,nomeStruttura,codiceFiscale,nome,cognome,sesso,dataNascita,luogoNascita,iban,telefono\n"
                + "OPT,csv-phone-ok@picus.it,Napoli,Via Duomo 1,OPT Valida,08912345679,,,,,,,0811234567\n"
                + "INTERNO_BANCO,csv-phone-bad@picus.it,Napoli,Via Duomo 2,,,Luca,Verdi,M,10/01/1980,Napoli,IT60X0542811101000000123456,abc\n";

        assertThatThrownBy(() -> csvUserImportService.importUsers(csv.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(CsvImportException.class)
                .hasMessageContaining("Riga 3")
                .hasMessageContaining("Numero di telefono non valido");

        assertThat(userAccountRepository.findByEmail("csv-phone-ok@picus.it")).isEmpty();
        assertThat(recipientRepository.findAllActive())
                .noneMatch(r -> "csv-phone-ok@picus.it".equalsIgnoreCase(r.getContactEmail()));
    }
}
