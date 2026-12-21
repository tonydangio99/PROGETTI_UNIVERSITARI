package it.unina.picus.organizations;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Video;
import com.microsoft.playwright.options.AriaRole;
import it.unina.picus.catalog.application.CatalogService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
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
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Crossover di casi di test sull'interfaccia grafica, applicato al calendario a comparsa
 * condiviso, secondo l'operatore "mutation by crossover" di AGRippin (D. Amalfitano,
 * N. Amatucci, A. R. Fasolino, P. Tramontana, 2015, doi:10.1145/2804345.2804348).
 *
 * <p>Due test esistenti passano per la stessa schermata, "calendario aperto", perché la pagina
 * di ricerca del Banco e il calendario dell'OPT contengono lo stesso widget di selezione della
 * data (il codice è copiato in entrambi i template). Ogni test viene tagliato in quel punto in
 * una prima metà ({@link FirstHalf}) e una seconda metà ({@link SecondHalf}). Combinando ogni
 * prima metà con ogni seconda metà si ottengono i due genitori e i due figli del crossover:
 *
 * <ul>
 *   <li>Genitore T1 = prima metà Banco + "mese successivo, giorno 15, Filtra" (una ricerca normale);</li>
 *   <li>Genitore T2 = prima metà OPT + "mese precedente, giorno 15" con il suo oracolo:
 *       un giorno passato non deve essere selezionabile (la correzione del bug della data passata);</li>
 *   <li>Figlio A = prima metà Banco + seconda metà di T2: l'oracolo di T2 viene verificato
 *       sulla pagina del Banco. Alla prima esecuzione è fallito e ha trovato il bug #104 (la ricerca
 *       erogatori accettava un giorno passato); dopo la correzione (PR #128) passa e resta come
 *       test di regressione;</li>
 *   <li>Figlio B = prima metà OPT + seconda metà di T1: non eseguibile, perché la pagina OPT non
 *       ha il bottone "Filtra"; il test viene interrotto (scartato, come fa AGRippin).</li>
 * </ul>
 *
 * <p>Etichettato {@code e2e}: escluso da {@code mvn verify} e dalla CI (vedi pom.xml).
 * Si lancia da IntelliJ. Con {@code -Dheaded=true} nelle VM options si vede il browser.
 * Per ogni combinazione vengono salvati in {@code target/playwright/} uno screenshot della
 * schermata finale e un video dell'intera esecuzione.
 */
@Tag("e2e")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DatepickerCrossoverE2ETest {

    private static final Logger log = LoggerFactory.getLogger(DatepickerCrossoverE2ETest.class);
    private static final String PASSWORD = "password";
    private static final Path OUTPUT_DIR = Paths.get("target", "playwright");
    private static final AtomicInteger RUN = new AtomicInteger();

    /** Prima metà di un test: dal login allo stato comune "calendario aperto". */
    enum FirstHalf {
        BANCO("Banco, Ricerca erogatori, apre il calendario"),
        OPT("OPT, Calendario, apre il calendario");

        private final String label;

        FirstHalf(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Seconda metà di un test: dallo stato comune "calendario aperto" fino alla fine. */
    enum SecondHalf {
        FUTURE_DAY_AND_FILTER("mese successivo, clic sul 15, Filtra"),
        PAST_DAY("mese precedente, clic sul 15 (passato)");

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
                Arguments.of("Genitore T1", FirstHalf.BANCO, SecondHalf.FUTURE_DAY_AND_FILTER),
                Arguments.of("Genitore T2", FirstHalf.OPT, SecondHalf.PAST_DAY),
                Arguments.of("Figlio A", FirstHalf.BANCO, SecondHalf.PAST_DAY),
                Arguments.of("Figlio B", FirstHalf.OPT, SecondHalf.FUTURE_DAY_AND_FILTER));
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

    private BrowserContext context;
    private Page page;
    private String bancoEmail;
    private String optEmail;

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
        // Il server gira in un thread vero e i dati vengono salvati davvero: utenti diversi per
        // ogni combinazione (banco.e2e1, opt.e2e1, banco.e2e2, ...). I dati demo non vengono usati.
        String run = "e2e" + RUN.incrementAndGet();
        bancoEmail = "banco." + run + "@picus.it";
        optEmail = "opt." + run + "@picus.it";
        identityService.registerUser(bancoEmail, PASSWORD, Role.BANCO);
        UUID optId = identityService.registerUser(optEmail, PASSWORD, Role.OPT);
        UUID measureId = catalogService.addMeasure(
                "Orientamento al lavoro " + run, "Educazione e Lavoro", "Supporto ricerca lavoro");
        recipientRepository.save(new Recipient(optId, "OPT E2E " + run, RecipientType.OPT,
                "Napoli (NA)", optEmail, "081-000000", Set.of(measureId), true));

        context = browser.newContext(new Browser.NewContextOptions()
                .setViewportSize(1280, 800)
                .setRecordVideoDir(OUTPUT_DIR.resolve("video-tmp"))
                .setRecordVideoSize(1280, 800));
        page = context.newPage();
    }

    @AfterEach
    void screenshotAndClose(TestInfo testInfo) {
        String name = testInfo.getDisplayName().replaceAll("[^A-Za-z0-9]+", "_");
        page.screenshot(new Page.ScreenshotOptions().setPath(OUTPUT_DIR.resolve(name + ".png")));
        Video video = page.video();
        context.close(); // il video viene completato alla chiusura del contesto
        if (video != null) {
            video.saveAs(OUTPUT_DIR.resolve(name + ".webm"));
            video.delete();
        }
    }

    @ParameterizedTest(name = "{0}: {1} + {2}")
    @MethodSource("crossover")
    void crossoverOnTheOpenCalendar(String role, FirstHalf firstHalf, SecondHalf secondHalf) {
        Locator openCalendar = runFirstHalf(firstHalf);
        runSecondHalf(secondHalf, openCalendar);
    }

    // ---------------------------------------------------------------------------------------
    // Prime metà: finiscono tutte nello stato comune "calendario aperto"
    // ---------------------------------------------------------------------------------------

    private Locator runFirstHalf(FirstHalf firstHalf) {
        switch (firstHalf) {
            case BANCO -> {
                login(bancoEmail);
                page.navigate(url("/banco/erogatori"));
                page.locator("#datePickerTrigger").click();
            }
            case OPT -> {
                login(optEmail);
                page.navigate(url("/calendario"));
                page.locator("#datePickerTriggerSingle").click();
            }
        }
        Locator openCalendar = page.locator(".picus-datepicker-panel.open");
        openCalendar.waitFor();
        return openCalendar;
    }

    private void login(String email) {
        page.navigate(url("/login"));
        page.locator("input[name=username]").fill(email);
        page.locator("input[name=password]").fill(PASSWORD);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("LOGIN")).click();
        page.waitForURL(address -> !address.contains("/login"));
    }

    // ---------------------------------------------------------------------------------------
    // Seconde metà: partono tutte dallo stato comune "calendario aperto"
    // ---------------------------------------------------------------------------------------

    private void runSecondHalf(SecondHalf secondHalf, Locator openCalendar) {
        switch (secondHalf) {
            case FUTURE_DAY_AND_FILTER -> futureDayAndFilter(openCalendar);
            case PAST_DAY -> pastDay(openCalendar);
        }
    }

    /** Seconda metà di T1: una ricerca normale per una data futura. */
    private void futureDayAndFilter(Locator openCalendar) {
        LocalDate chosen = LocalDate.now().plusMonths(1).withDayOfMonth(15);
        openCalendar.locator("button[title='Mese successivo']").click();
        day15(openCalendar).click();

        Locator filter = filterButton();
        Assumptions.assumeTrue(filter.count() > 0,
                "Figlio non eseguibile: in questa pagina il bottone Filtra non esiste, quindi viene scartato");
        filter.click();

        page.waitForURL(address -> address.contains("date=" + chosen));
        assertThat(page.url()).contains("date=" + chosen);
    }

    /** Seconda metà di T2, con il suo oracolo: un giorno passato non deve essere selezionabile. */
    private void pastDay(Locator openCalendar) {
        LocalDate past = LocalDate.now().minusMonths(1).withDayOfMonth(15);
        openCalendar.locator("button[title='Mese precedente']").click();
        Locator pastDay = day15(openCalendar);

        boolean selectable = pastDay.isEnabled();
        String effect = "";
        if (selectable) {
            pastDay.click();
            effect = submitSearchWithPastDate(past);
        }

        assertThat(selectable)
                .as("Oracolo di T2: il 15 del mese precedente (" + past + ") è un giorno passato"
                        + " e non deve essere selezionabile." + effect)
                .isFalse();
    }

    /**
     * Solo per documentare l'effetto del bug, non fa parte dell'oracolo: se la pagina ha il bottone
     * Filtra, invia davvero la ricerca con la data passata e riporta cosa risponde il sistema.
     */
    private String submitSearchWithPastDate(LocalDate past) {
        Locator filter = filterButton();
        if (filter.count() == 0) {
            return " Invece è stato selezionato.";
        }
        filter.click();
        page.waitForURL(address -> address.contains("date=" + past));
        boolean noResults = page.getByText("Nessun OPT o operatore trovato").isVisible();
        return " Invece è stato selezionato, e la ricerca con data " + past + " è stata accettata dal server"
                + (noResults ? ", che risponde \"Nessun OPT o operatore trovato\"." : ".");
    }

    private Locator filterButton() {
        return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Filtra").setExact(true));
    }

    private static Locator day15(Locator openCalendar) {
        return openCalendar.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("15").setExact(true));
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
