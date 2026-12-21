package it.unina.picus.requests;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Video;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;
import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.requests.domain.AppointmentDetails;
import it.unina.picus.requests.domain.Assignment;
import it.unina.picus.requests.domain.BeneficiaryType;
import it.unina.picus.requests.domain.ServiceRequest;
import it.unina.picus.requests.domain.ServiceRequestRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Secondo crossover di casi di test sull'interfaccia grafica (operatore "mutation by crossover" di AGRippin,
 * D. Amalfitano, N. Amatucci, A. R. Fasolino, P. Tramontana, 2015, doi:10.1145/2804345.2804348),
 * applicato alla pagina "Incarichi" dell'erogatore.
 *
 * <p>Due test passano per lo stesso stato, "incarico accettato": la scheda dell'incarico con lo stato
 * "Accettato" e il riquadro "Appuntamento confermato". Si tagliano in quel punto in una prima metà
 * ({@link FirstHalf}) e una seconda metà ({@link SecondHalf}) e si combinano:
 *
 * <ul>
 *   <li>Genitore T1 (US#92) = incarico accettato con appuntamento già finito + "Registra esito":
 *       non erogata, con motivazione e misura suggerita;</li>
 *   <li>Genitore T2 (US#90) = proposta accettata dalla pagina (slot, luogo, referente) per un appuntamento
 *       futuro + "Rinuncia all'incarico" con motivazione;</li>
 *   <li>Figlio A = prima metà di T1 + seconda metà di T2: rinuncia dopo l'appuntamento;</li>
 *   <li>Figlio B = prima metà di T2 + seconda metà di T1: esito prima dell'appuntamento.</li>
 * </ul>
 *
 * <p>Per ADR-032 la rinuncia è possibile solo prima dell'inizio dell'appuntamento e l'esito solo dopo la
 * fine: i due figli sono eseguibili solo se la pagina offre l'azione nello stato sbagliato. Se la pagina
 * rispetta la regola il primo passo della seconda metà non si può eseguire e il figlio viene scartato,
 * come fa AGRippin. Se invece un giorno il pulsante comparisse (o fosse abilitato) nello stato sbagliato,
 * il figlio verrebbe eseguito e fallirebbe sull'oracolo del genitore: è così che il primo crossover,
 * sul calendario, ha trovato il bug #104.
 *
 * <p>Il primo passo della prima metà di T1 prepara i dati invece di usare la pagina: un appuntamento
 * già finito non si può fissare dall'interfaccia (il calendario non accetta giorni passati), nella realtà
 * ci si arriva lasciando passare il tempo.
 *
 * <p>Etichettato {@code e2e}: escluso da {@code mvn verify} e dalla CI (vedi pom.xml). Si lancia da
 * IntelliJ; con {@code -Dheaded=true} nelle VM options si vede il browser. Per ogni combinazione
 * vengono salvati in {@code target/playwright/} uno screenshot della schermata finale e un video.
 */
@Tag("e2e")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AssignmentCrossoverE2ETest {

    private static final Logger log = LoggerFactory.getLogger(AssignmentCrossoverE2ETest.class);
    private static final String PASSWORD = "password";
    private static final Path OUTPUT_DIR = Paths.get("target", "playwright");
    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final AtomicInteger RUN = new AtomicInteger();
    private static final String NOT_DELIVERED_REASON = "Il beneficiario non si è presentato";
    private static final String RENOUNCE_REASON = "Imprevisto organizzativo della sede";

    /** Prima metà di un test: dal login allo stato comune "incarico accettato". */
    enum FirstHalf {
        ENDED("incarico accettato, appuntamento di ieri (già finito)"),
        ACCEPTED_NOW("accetta dalla pagina la proposta, appuntamento fra 7 giorni");

        private final String label;

        FirstHalf(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Seconda metà di un test: dallo stato comune "incarico accettato" fino alla fine. */
    enum SecondHalf {
        RECORD_OUTCOME("Registra esito: non erogata, motivazione, misura suggerita"),
        RENOUNCE("Rinuncia all'incarico con motivazione");

        private final String label;

        SecondHalf(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    static Stream<Arguments> crossover() {
        return Stream.of(
                Arguments.of("Genitore T1", FirstHalf.ENDED, SecondHalf.RECORD_OUTCOME),
                Arguments.of("Genitore T2", FirstHalf.ACCEPTED_NOW, SecondHalf.RENOUNCE),
                Arguments.of("Figlio A", FirstHalf.ENDED, SecondHalf.RENOUNCE),
                Arguments.of("Figlio B", FirstHalf.ACCEPTED_NOW, SecondHalf.RECORD_OUTCOME));
    }

    private static Playwright playwright;
    private static Browser browser;

    @LocalServerPort
    private int port;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private RecipientRepository recipientRepository;

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private ServiceRequestRepository requestRepository;

    private BrowserContext context;
    private Page page;
    private String providerEmail;
    private UUID providerId;
    private UUID requesterId;
    private UUID measureId;
    private String measureName;
    private String suggestedMeasureName;

    @BeforeAll
    static void launchBrowser() {
        boolean headed = Boolean.getBoolean("headed");
        log.info("Playwright: browser {}", headed ? "VISIBILE (-Dheaded=true)" : "nascosto (aggiungi -Dheaded=true per vederlo)");
        playwright = Playwright.create();
        // Rallentato apposta, così il browser e i video si seguono a occhio.
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                .setHeadless(!headed)
                .setSlowMo(headed ? 700 : 400));
    }

    @AfterAll
    static void closeBrowser() {
        if (playwright != null) {
            playwright.close();
        }
    }

    @BeforeEach
    void createUsersAndOpenBrowser() {
        // Il server gira in un thread vero e i dati vengono salvati davvero: utenti e misure diversi per ogni
        // combinazione (erogatrice.inc1, erogatrice.inc2, ...). Prefisso diverso dal test del calendario,
        // che usa lo stesso database. I dati demo non vengono usati.
        String run = "inc" + RUN.incrementAndGet();
        providerEmail = "erogatrice." + run + "@picus.it";
        measureName = "Sostegno psicologico " + run;
        suggestedMeasureName = "Tutela legale " + run;
        measureId = catalogService.addMeasure(measureName, "Salute e Benessere", "Supporto psicologico");
        catalogService.addMeasure(suggestedMeasureName, "Tutela Diritti e Finanza", "Consulenza legale");

        requesterId = identityService.registerUser("richiedente." + run + "@picus.it", PASSWORD, Role.OPT);
        recipientRepository.save(new Recipient(requesterId, "OPT Richiedente " + run, RecipientType.OPT,
                "Aversa (CE)", "richiedente." + run + "@picus.it", null, Set.of(), true));

        // L'erogatrice offre la misura e ha uno slot libero fra 7 giorni, che serve alla prima metà di T2.
        providerId = identityService.registerUser(providerEmail, PASSWORD, Role.OPT);
        AvailabilitySlot freeSlot = AvailabilitySlot.create(measureId, LocalDate.now(ROME).plusDays(7),
                LocalTime.of(10, 0), LocalTime.of(11, 0));
        recipientRepository.save(new Recipient(providerId, "OPT Erogatrice " + run, RecipientType.OPT,
                "Caserta (CE)", providerEmail, null, Set.of(measureId), Set.of(freeSlot), true));

        context = browser.newContext(new Browser.NewContextOptions()
                .setViewportSize(1280, 800)
                .setRecordVideoDir(OUTPUT_DIR.resolve("video-tmp"))
                .setRecordVideoSize(1280, 800));
        page = context.newPage();
    }

    @AfterEach
    void screenshotAndClose(TestInfo testInfo) {
        String name = testInfo.getDisplayName().replaceAll("[^A-Za-z0-9]+", "_");
        page.screenshot(new Page.ScreenshotOptions().setPath(OUTPUT_DIR.resolve(name + ".png")).setFullPage(true));
        Video video = page.video();
        context.close(); // il video viene completato alla chiusura del contesto
        if (video != null) {
            video.saveAs(OUTPUT_DIR.resolve(name + ".webm"));
            video.delete();
        }
    }

    @ParameterizedTest(name = "{0}: {1} + {2}")
    @MethodSource("crossover")
    void crossoverOnTheAcceptedAssignment(String role, FirstHalf firstHalf, SecondHalf secondHalf) {
        Locator acceptedCard = runFirstHalf(firstHalf);
        runSecondHalf(secondHalf, acceptedCard);
    }

    // ---------------------------------------------------------------------------------------
    // Prime metà: finiscono tutte nello stato comune "incarico accettato"
    // ---------------------------------------------------------------------------------------

    private Locator runFirstHalf(FirstHalf firstHalf) {
        switch (firstHalf) {
            case ENDED -> {
                acceptedAssignmentWithAppointmentYesterday();
                login(providerEmail);
                page.navigate(url("/incarichi"));
            }
            case ACCEPTED_NOW -> {
                proposedAssignment();
                login(providerEmail);
                page.navigate(url("/incarichi"));
                acceptFromThePage();
            }
        }
        Locator card = assignmentCard();
        PlaywrightAssertions.assertThat(statusPill(card)).hasText("Accettato");
        PlaywrightAssertions.assertThat(card.getByText("Appuntamento confermato")).isVisible();
        return card;
    }

    /** Prima metà di T1: l'incarico è stato accettato giorni fa per un appuntamento di ieri, dalle 10 alle 11. */
    private void acceptedAssignmentWithAppointmentYesterday() {
        Instant threeDaysAgo = Instant.now().minus(Duration.ofDays(3));
        ServiceRequest request = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, threeDaysAgo);
        Assignment assignment = request.assignTo(providerId, threeDaysAgo.plusSeconds(60));
        request.acceptAssignment(assignment.getId(),
                AppointmentDetails.inPerson(LocalDate.now(ROME).minusDays(1), LocalTime.of(10, 0), LocalTime.of(11, 0),
                        "Via Garibaldi 5, Caserta", "Dott. Esposito"),
                threeDaysAgo.plusSeconds(120));
        requestRepository.save(request);
    }

    /** Prima metà di T2, dati: il Banco ha proposto la richiesta all'erogatrice un'ora fa. */
    private void proposedAssignment() {
        Instant anHourAgo = Instant.now().minus(Duration.ofHours(1));
        ServiceRequest request = ServiceRequest.submit(requesterId, measureId, BeneficiaryType.PERSONA, null, anHourAgo);
        request.assignTo(providerId, anHourAgo.plusSeconds(60));
        requestRepository.save(request);
    }

    /** Prima metà di T2, pagina: "Accetta incarico", primo slot libero, in presenza, luogo e referente. */
    private void acceptFromThePage() {
        Locator card = assignmentCard();
        card.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Accetta incarico").setExact(true)).click();
        Locator panel = card.locator(".assign-accept-panel");
        panel.locator("select[name=slotId]").selectOption(new SelectOption().setIndex(1));
        panel.locator("input[name=location]").fill("Via Garibaldi 5, Caserta");
        panel.locator("input[name=contactPerson]").fill("Dott. Esposito");
        panel.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Conferma Accettazione")).click();
        PlaywrightAssertions.assertThat(statusPill(card)).hasText("Accettato");
    }

    private void login(String email) {
        page.navigate(url("/login"));
        page.locator("input[name=username]").fill(email);
        page.locator("input[name=password]").fill(PASSWORD);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("LOGIN")).click();
        page.waitForURL(address -> !address.contains("/login"));
    }

    /** La scheda dell'incarico nella pagina Incarichi (la misura ha un nome diverso per ogni combinazione). */
    private Locator assignmentCard() {
        return page.locator("article.assign-card").filter(new Locator.FilterOptions().setHasText(measureName));
    }

    private static Locator statusPill(Locator card) {
        return card.locator(".req-status-pill");
    }

    // ---------------------------------------------------------------------------------------
    // Seconde metà: partono tutte dallo stato comune "incarico accettato"
    // ---------------------------------------------------------------------------------------

    private void runSecondHalf(SecondHalf secondHalf, Locator card) {
        switch (secondHalf) {
            case RECORD_OUTCOME -> recordNotDelivered(card);
            case RENOUNCE -> renounce(card);
        }
    }

    /** Seconda metà di T1, con il suo oracolo: l'esito "Non erogata" viene registrato e mostrato nella scheda. */
    private void recordNotDelivered(Locator card) {
        Locator register = card.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Registra esito").setExact(true));
        Assumptions.assumeTrue(register.count() > 0 && register.isEnabled(),
                "Figlio non eseguibile: prima della fine dell'appuntamento \"Registra esito\" è disabilitato ("
                        + (register.count() > 0 ? register.getAttribute("title") : "pulsante assente")
                        + "), quindi viene scartato");
        register.click();

        Locator panel = card.locator(".assign-outcome-panel");
        // L'esito si sceglie con due schede (Erogata / Non erogata); la motivazione compare solo per "Non erogata".
        panel.locator("label.cal-mode-tab").filter(new Locator.FilterOptions().setHasText("Non erogata")).click();
        panel.locator("textarea[name=reason]").fill(NOT_DELIVERED_REASON);
        // La misura suggerita è un menu a tendina della pagina (pulsante + elenco di opzioni), non un select nativo.
        panel.locator(".assign-select-btn").click();
        panel.getByRole(AriaRole.OPTION, new Locator.GetByRoleOptions().setName(suggestedMeasureName).setExact(true)).click();
        panel.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Conferma esito")).click();

        // Oracolo di T1: dopo il salvataggio la scheda mostra l'esito registrato (Playwright riprova finché la pagina si ricarica)
        PlaywrightAssertions.assertThat(statusPill(card)).hasText("Non erogata");
        assertThat(card.textContent())
                .as("Oracolo di T1: motivazione e misura suggerita restano visibili all'erogatore")
                .contains("Esito registrato", NOT_DELIVERED_REASON, suggestedMeasureName);
    }

    /** Seconda metà di T2, con il suo oracolo: l'incarico risulta rinunciato, con la motivazione. */
    private void renounce(Locator card) {
        Locator renounce = card.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Rinuncia all'incarico").setExact(true));
        Assumptions.assumeTrue(renounce.count() > 0,
                "Figlio non eseguibile: dopo l'inizio dell'appuntamento la pagina non offre la rinuncia,"
                        + " quindi viene scartato");
        renounce.click();

        Locator panel = card.locator(".assign-renounce-panel");
        panel.locator("textarea[name=reason]").fill(RENOUNCE_REASON);
        panel.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Conferma rinuncia")).click();

        // Oracolo di T2: dopo il salvataggio la scheda mostra la rinuncia
        PlaywrightAssertions.assertThat(statusPill(card)).hasText("Rinunciato");
        assertThat(card.textContent())
                .as("Oracolo di T2: la motivazione della rinuncia resta visibile all'erogatore")
                .contains("Hai rinunciato all'incarico", RENOUNCE_REASON);
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
