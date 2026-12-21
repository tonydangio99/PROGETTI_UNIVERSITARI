package it.unina.picus;

import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The demo accounts (dev profile) must carry complete profiles: the Operatore's
 * personal data prefill the first section of a new quarterly report (ADR-026).
 */
@SpringBootTest
@ActiveProfiles("dev")
// Own in-memory database: the dev profile loads the demo accounts, and the shared
// jdbc:h2:mem:picusdb of the other tests must not see them.
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:demodata;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
@Transactional
class DemoDataBootstrapTest {

    @Autowired RecipientRepository recipients;

    @Test
    void demoOperatorsHaveCompletePersonalData() {
        List<Recipient> operators = recipients.findAllActive().stream()
                .filter(r -> r.getType() == RecipientType.OPERATORE)
                .toList();

        assertThat(operators).extracting(Recipient::getContactEmail).containsExactlyInAnyOrder(
                "rossi@operatore.it", "esposito@operatore.it", "deluca@operatore.it",
                "bianchi@operatore.it", "ferrara@operatore.it", "moretti@operatore.it",
                "alessandrini@operatore.it", "conti@operatore.it");

        for (Recipient operator : operators) {
            assertThat(operator.getOperatorCategory())
                    .as("operatorCategory di %s", operator.getContactEmail())
                    .isNotNull();
            assertThat(operator.getFirstName()).as("firstName di %s", operator.getContactEmail()).isNotBlank();
            assertThat(operator.getLastName()).as("lastName di %s", operator.getContactEmail()).isNotBlank();
            assertThat(operator.getGender()).as("gender di %s", operator.getContactEmail()).isIn("M", "F");
            assertThat(operator.getBirthPlace()).as("birthPlace di %s", operator.getContactEmail()).isNotBlank();
            assertThat(operator.getBirthDate()).as("birthDate di %s", operator.getContactEmail()).isNotNull();
            assertThat(operator.getTaxCode()).as("taxCode di %s", operator.getContactEmail())
                    .isNotBlank().hasSize(16);
            // IBAN required only for Banco-funded operators; an ESTERNO_OPT has none by design.
            if (operator.getOperatorCategory() == OperatorCategory.ESTERNO_OPT) {
                assertThat(operator.getIban()).as("iban di %s", operator.getContactEmail()).isNull();
            } else {
                assertThat(operator.getIban()).as("iban di %s", operator.getContactEmail()).isNotBlank().hasSize(27);
            }
            assertThat(operator.getAddress()).as("address di %s", operator.getContactEmail()).isNotBlank();
        }
    }

    @Test
    void demoOptsHaveTaxCodeAndAddress() {
        List<Recipient> opts = recipients.findAllActive().stream()
                .filter(r -> r.getType() == RecipientType.OPT)
                .toList();

        assertThat(opts).hasSize(4);
        for (Recipient opt : opts) {
            assertThat(opt.getTaxCode()).as("taxCode di %s", opt.getName()).isNotBlank();
            assertThat(opt.getAddress()).as("address di %s", opt.getName()).isNotBlank();
        }
    }
}