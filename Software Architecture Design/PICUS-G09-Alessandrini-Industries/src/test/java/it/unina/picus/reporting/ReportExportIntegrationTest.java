package it.unina.picus.reporting;

import it.unina.picus.audit.api.AuditAction;
import it.unina.picus.audit.api.AuditOutcome;
import it.unina.picus.files.api.FileStorageService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.reporting.application.ReportExportCleanupJob;
import it.unina.picus.reporting.application.ReportExportStartupCleaner;
import it.unina.picus.reporting.domain.BeneficiaryCounts;
import it.unina.picus.reporting.domain.ContractType;
import it.unina.picus.reporting.domain.Effort;
import it.unina.picus.reporting.domain.Employment;
import it.unina.picus.reporting.domain.ExportFormat;
import it.unina.picus.reporting.domain.ExportJob;
import it.unina.picus.reporting.domain.ExportJobRepository;
import it.unina.picus.reporting.domain.ExportStatus;
import it.unina.picus.reporting.domain.OperatorLevel;
import it.unina.picus.reporting.domain.OperatorType;
import it.unina.picus.reporting.domain.PersonalData;
import it.unina.picus.reporting.domain.QuarterlyReport;
import it.unina.picus.reporting.domain.QuarterlyReportRepository;
import it.unina.picus.reporting.domain.ReportingPeriod;
import it.unina.picus.reporting.domain.ServiceNetwork;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test end-to-end per US#40, QS#31 e #103 (ADR-028, ADR-029, ADR-030, ADR-031).
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReportExportIntegrationTest {

    // Fixed clock at 10/01/2027: inside the submission window of Q4 2026 (HTTP submits below).
    @TestConfiguration
    static class FixedClockConfig {
        @Bean(name = "fixedReportingClock")
        @Primary
        java.time.Clock fixedReportingClock() {
            return java.time.Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneId.of("Europe/Rome"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired IdentityService identityService;
    @Autowired RecipientRepository recipients;
    @Autowired QuarterlyReportRepository reports;
    @Autowired ExportJobRepository exportJobs;
    @Autowired FileStorageService fileStorage;
    @Autowired ReportExportCleanupJob cleanupJob;
    @Autowired ReportExportStartupCleaner startupCleaner;
    @Autowired JdbcTemplate jdbc;
    @Autowired @Qualifier("exportExecutor") ThreadPoolTaskExecutor exportExecutor;

    private String bancoEmail;
    private String operatoreEmail;
    private String optEmail;
    private UUID bancoId;
    private UUID operatoreId;
    private UUID otherOperatoreId;
    private UUID submittedOnlyOperatoreId;
    private UUID rejectedOperatoreId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        bancoEmail = "banco.exp." + suffix + "@picus.it";
        operatoreEmail = "op1.exp." + suffix + "@picus.it";
        optEmail = "opt.exp." + suffix + "@picus.it";

        bancoId = identityService.registerUser(bancoEmail, "password", Role.BANCO);
        operatoreId = registerOperator(operatoreEmail);
        otherOperatoreId = registerOperator("op2.exp." + suffix + "@picus.it");
        submittedOnlyOperatoreId = registerOperator("op3.exp." + suffix + "@picus.it");
        rejectedOperatoreId = registerOperator("op4.exp." + suffix + "@picus.it");

        UUID optId = identityService.registerUser(optEmail, "password", Role.OPT);
        recipients.save(new Recipient(optId, "OPT Export", RecipientType.OPT, "Napoli (NA)", optEmail, null, Set.of(), true));
    }

    @AfterEach
    void cleanDb() {
        jdbc.update("DELETE FROM report_export_jobs");
        jdbc.update("DELETE FROM quarterly_reports");
        jdbc.update("DELETE FROM audit_events");
        jdbc.update("DELETE FROM stored_file_contents");
        jdbc.update("DELETE FROM stored_files");
    }

    private UUID registerOperator(String email) {
        UUID id = identityService.registerUser(email, "password", Role.OPERATORE);
        recipients.save(new Recipient(id, email, RecipientType.OPERATORE, "Napoli (NA)", email, null, Set.of(), true));
        return id;
    }

    private static RequestPostProcessor as(String email, Role role) {
        return user(email).roles(role.name());
    }

    private ReportingPeriod currentPeriod() {
        return new ReportingPeriod(2026, 4);
    }

    private QuarterlyReport buildSubmittedReport(UUID operatorId, ReportingPeriod period,
                                                 String firstName, String lastName, String fiscalCode,
                                                 int hours, int households, int beneficiaries) {
        Instant now = Instant.now();
        QuarterlyReport r = QuarterlyReport.draft(operatorId, period, now);
        r.updatePersonalData(new PersonalData(firstName, lastName, "Napoli", LocalDate.of(1985, 5, 10), fiscalCode), now);
        r.updateEmployment(new Employment(OperatorType.PSICOLOGO, ContractType.CO_CO_CO, OperatorLevel.D2), now);
        r.updateEffort(new Effort(new BigDecimal("24.50"), hours), now);
        int women = beneficiaries / 2;
        int men = beneficiaries - women;
        r.updateBeneficiaries(new BeneficiaryCounts(
                households, beneficiaries, women, men,
                0, 0, beneficiaries, 0,
                Math.min(1, beneficiaries), Math.min(1, beneficiaries), Math.min(1, beneficiaries), 0), now);
        r.updateServiceNetwork(new ServiceNetwork(Math.min(1, households), Math.min(1, households)), now);
        r.submit(now);
        return r;
    }

    private QuarterlyReport createApprovedReport(UUID operatorId, ReportingPeriod period,
                                                 String firstName, String lastName, String fiscalCode,
                                                 int hours, int households, int beneficiaries) {
        QuarterlyReport r = buildSubmittedReport(operatorId, period, firstName, lastName, fiscalCode,
                hours, households, beneficiaries);
        r.approve(Instant.now());
        return reports.save(r);
    }

    private UUID awaitCompletion(UUID jobId) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            ExportJob job = exportJobs.findById(jobId).orElseThrow();
            if (!job.getStatus().isRunning()) {
                return job.getId();
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Timeout in attesa del completamento dell'export job " + jobId);
    }

    @Test
    void csvExportIncludesOnlyApprovedReportsWithPersonalDataAndWritesAudit() throws Exception {
        ReportingPeriod period = currentPeriod();
        createApprovedReport(operatoreId, period, "Mario", "Rossi", "RSSMRA80A01F839W", 120, 8, 20);

        // Bozza da escludere
        QuarterlyReport draft = QuarterlyReport.draft(otherOperatoreId, period, Instant.now());
        draft.updateBeneficiaries(new BeneficiaryCounts(99, 99, 50, 49, 10, 10, 70, 9, 0, 0, 0, 0), Instant.now());
        reports.save(draft);

        // Inviata ma non ancora approvata da escludere
        QuarterlyReport submittedOnly = buildSubmittedReport(submittedOnlyOperatoreId, period,
                "PaoloInviato", "Verdi", "RSSMRA80A01F839W", 70, 5, 12);
        reports.save(submittedOnly);

        // Rifiutata da escludere
        QuarterlyReport rejected = buildSubmittedReport(rejectedOperatoreId, period,
                "LuigiRifiutato", "Neri", "RSSMRA80A01F839W", 50, 3, 10);
        rejected.reject("Correggere", Instant.now());
        reports.save(rejected);

        String redirect = mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .param("formato", "CSV")
                        .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/banco/rendicontazione/export/*"))
                .andReturn().getResponse().getRedirectedUrl();

        UUID jobId = UUID.fromString(redirect.substring(redirect.lastIndexOf('/') + 1));
        awaitCompletion(jobId);

        mvc.perform(get("/banco/rendicontazione/export/{jobId}", jobId).with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Pronto per il download")))
                .andExpect(content().string(containsString("/download")));

        MvcResult dl = mvc.perform(get("/banco/rendicontazione/export/{jobId}/download", jobId)
                        .with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("rendicontazione-" + period.code() + ".csv")))
                .andReturn();

        byte[] bytes = dl.getResponse().getContentAsByteArray();
        assertThat(bytes[0]).isEqualTo((byte) 0xEF);
        assertThat(bytes[1]).isEqualTo((byte) 0xBB);
        assertThat(bytes[2]).isEqualTo((byte) 0xBF);

        String csv = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        assertThat(csv).contains("NOME;Mario;");
        assertThat(csv).contains("COGNOME;Rossi;");
        assertThat(csv).contains("NATA/O A ;Napoli;");
        assertThat(csv).contains("IL ;10/05/1985;");
        assertThat(csv).contains("CODICE FISCALE;RSSMRA80A01F839W;");
        assertThat(csv).contains("PSICOLOGO;X;");
        assertThat(csv).contains("NUMERO ORE PRESTATE NEL TRIMESTRE;120;");
        assertThat(csv).contains("NUMERO NUCLEI FAMILIANI INCONTRATI;8;");
        assertThat(csv).contains("NUMERO DESTINATAI FINALI;20;");
        assertThat(csv).contains(";20;Totale = Numero destinatari finali");
        // Nessun costo orario né schede BOZZA / INVIATA non approvate / RIFIUTATA
        assertThat(csv).doesNotContain("24.50", "24,50", "PaoloInviato", "LuigiRifiutato");

        Integer auditCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND action = ? AND resource_id = ? AND outcome = ?",
                Integer.class,
                bancoId, AuditAction.REPORT_EXPORTED.name(), jobId, AuditOutcome.SUCCESS.name());
        assertThat(auditCount).isEqualTo(1);
    }

    @Test
    void xlsxExportProducesValidWorkbookWithOperatorPersonalData() throws Exception {
        ReportingPeriod period = currentPeriod();
        createApprovedReport(operatoreId, period, "Anna", "Bianchi", "RSSMRA80A01F839W", 60, 4, 10);

        String redirect = mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .param("formato", "XLSX")
                        .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        UUID jobId = UUID.fromString(redirect.substring(redirect.lastIndexOf('/') + 1));
        awaitCompletion(jobId);

        byte[] xlsxBytes = mvc.perform(get("/banco/rendicontazione/export/{jobId}/download", jobId)
                        .with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", containsString(".xlsx")))
                .andReturn().getResponse().getContentAsByteArray();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            var sheet = wb.getSheet("Rendicontazione " + period.code());
            assertThat(sheet).isNotNull();
            assertThat(sheet.getRow(2).getCell(1).getStringCellValue()).isEqualTo("Anna");
            assertThat(sheet.getRow(3).getCell(1).getStringCellValue()).isEqualTo("Bianchi");
            assertThat(sheet.getRow(4).getCell(1).getStringCellValue()).isEqualTo("Napoli");
            assertThat(sheet.getRow(5).getCell(1).getStringCellValue()).isEqualTo("10/05/1985");
            assertThat(sheet.getRow(6).getCell(1).getStringCellValue()).isEqualTo("RSSMRA80A01F839W");
            assertThat(sheet.getRow(13).getCell(1).getStringCellValue()).isEqualTo("X");
            assertThat(sheet.getRow(44).getCell(1).getNumericCellValue()).isEqualTo(60.0);
            assertThat(sheet.getRow(52).getCell(1).getNumericCellValue()).isEqualTo(10.0);
        }
    }

    @Test
    void exportWithoutApprovedReportsShowsWarningWithoutCreatingJob() throws Exception {
        ReportingPeriod period = new ReportingPeriod(2024, 1);
        QuarterlyReport draft = QuarterlyReport.draft(operatoreId, period, Instant.now());
        reports.save(draft);

        QuarterlyReport submittedOnly = buildSubmittedReport(otherOperatoreId, period,
                "Mario", "Rossi", "RSSMRA80A01F839W", 20, 2, 4);
        reports.save(submittedOnly);

        mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .param("formato", "CSV")
                        .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/rendicontazione"))
                .andExpect(flash().attribute("exportWarning", "Nessuna scheda approvata disponibile per il trimestre selezionato"));

        Integer jobsCount = jdbc.queryForObject("SELECT COUNT(*) FROM report_export_jobs", Integer.class);
        assertThat(jobsCount).isZero();
    }

    @Test
    void nonBancoRolesGet404AndMissingJobGets404() throws Exception {
        ReportingPeriod period = currentPeriod();
        createApprovedReport(operatoreId, period, "Mario", "Rossi", "RSSMRA80A01F839W", 10, 1, 2);

        String redirect = mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                .andReturn().getResponse().getRedirectedUrl();
        UUID jobId = UUID.fromString(redirect.substring(redirect.lastIndexOf('/') + 1));
        awaitCompletion(jobId);

        mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .with(csrf()).with(as(operatoreEmail, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/rendicontazione/export/{jobId}", jobId)
                        .with(as(optEmail, Role.OPT)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/rendicontazione/export/{jobId}/download", jobId)
                        .with(as(operatoreEmail, Role.OPERATORE)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/banco/rendicontazione/export/{jobId}", UUID.randomUUID())
                        .with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bancoReportingPageRendersExportPanelWithFormatsAndOperatorSelector() throws Exception {
        mvc.perform(get("/banco/rendicontazione").with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Esportazione dati aggregati")))
                .andExpect(content().string(containsString("action=\"/banco/rendicontazione/export\"")))
                .andExpect(content().string(containsString("id=\"export-operatore\"")))
                .andExpect(content().string(containsString(operatoreId.toString())))
                .andExpect(content().string(containsString("CSV (.csv)")))
                .andExpect(content().string(containsString("Excel (.xlsx)")));
    }

    @Test
    void exportFilteredByOperatorExportsOnlyThatOperatorsApprovedReport() throws Exception {
        ReportingPeriod period = currentPeriod();
        createApprovedReport(operatoreId, period, "MarioSelezionato", "Rossi", "RSSMRA80A01F839W", 120, 8, 20);
        createApprovedReport(otherOperatoreId, period, "GiuliaAltra", "Bianchi", "RSSMRA80A01F839W", 60, 4, 10);

        // Filtering /banco/rendicontazione by operator shows only that operator's report card
        QuarterlyReport op1Report = reports.findByOperatorIdAndPeriod(operatoreId, period).orElseThrow();
        QuarterlyReport op2Report = reports.findByOperatorIdAndPeriod(otherOperatoreId, period).orElseThrow();
        mvc.perform(get("/banco/rendicontazione")
                        .param("operatorId", operatoreId.toString())
                        .with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(op1Report.getId().toString())))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(op2Report.getId().toString()))));

        // Exporting with operatore param exports only the selected operator's approved report
        String redirect = mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .param("operatore", operatoreId.toString())
                        .param("formato", "CSV")
                        .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/banco/rendicontazione/export/*"))
                .andReturn().getResponse().getRedirectedUrl();

        UUID jobId = UUID.fromString(redirect.substring(redirect.lastIndexOf('/') + 1));
        awaitCompletion(jobId);

        byte[] bytes = mvc.perform(get("/banco/rendicontazione/export/{jobId}/download", jobId)
                        .with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String csv = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        assertThat(csv).contains("NOME;MarioSelezionato;");
        assertThat(csv).contains("NUMERO ORE PRESTATE NEL TRIMESTRE;120;");
        assertThat(csv).doesNotContain("GiuliaAltra");
    }

    @Test
    void exportFilteredByOperatorRejectsUnapprovedReportWithoutCreatingJob() throws Exception {
        ReportingPeriod period = currentPeriod();
        createApprovedReport(operatoreId, period, "MarioAccettato", "Rossi", "RSSMRA80A01F839W", 40, 2, 6);

        QuarterlyReport submittedOnly = buildSubmittedReport(submittedOnlyOperatoreId, period,
                "PaoloInviato", "Verdi", "RSSMRA80A01F839W", 70, 5, 12);
        reports.save(submittedOnly);

        mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .param("operatore", submittedOnlyOperatoreId.toString())
                        .param("formato", "CSV")
                        .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/banco/rendicontazione"))
                .andExpect(flash().attribute("exportWarning",
                        "Nessuna scheda approvata disponibile per l'operatore e il trimestre selezionati"));

        Integer jobsCount = jdbc.queryForObject("SELECT COUNT(*) FROM report_export_jobs", Integer.class);
        assertThat(jobsCount).isZero();
    }

    @Test
    void statusPageIncludesMetaRefreshWhileRunning() throws Exception {
        ExportJob running = ExportJob.start(bancoId, currentPeriod(), ExportFormat.CSV, Instant.now());
        exportJobs.save(running);

        mvc.perform(get("/banco/rendicontazione/export/{jobId}", running.getId())
                        .with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("http-equiv=\"refresh\" content=\"3\"")))
                .andExpect(content().string(containsString("Elaborazione in corso")));
    }

    @Test
    void startupCleanerMarksInterruptedJobsAsFallito() {
        ExportJob stuck = ExportJob.start(bancoId, currentPeriod(), ExportFormat.CSV, Instant.now().minusSeconds(60));
        exportJobs.save(stuck);

        startupCleaner.failInterruptedJobs();

        ExportJob reloaded = exportJobs.findById(stuck.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ExportStatus.FALLITO);
        assertThat(reloaded.getCompletedAt()).isNotNull();
    }

    @Test
    void cleanupJobDeletesExpiredFilesAfter24HoursAndDownloadReturns404() throws Exception {
        ReportingPeriod period = currentPeriod();
        createApprovedReport(operatoreId, period, "Mario", "Rossi", "RSSMRA80A01F839W", 20, 2, 4);

        String redirect = mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                .andReturn().getResponse().getRedirectedUrl();
        UUID jobId = UUID.fromString(redirect.substring(redirect.lastIndexOf('/') + 1));
        awaitCompletion(jobId);

        ExportJob ready = exportJobs.findById(jobId).orElseThrow();
        UUID fileId = ready.getFileId();
        assertThat(fileId).isNotNull();

        Instant expiredTime = Instant.now().minus(25, ChronoUnit.HOURS);
        jdbc.update("UPDATE report_export_jobs SET completed_at = ?, created_at = ? WHERE id = ?",
                expiredTime, expiredTime, jobId);

        cleanupJob.purgeExpiredExports();

        ExportJob cleaned = exportJobs.findById(jobId).orElseThrow();
        assertThat(cleaned.getFileId()).isNull();
        assertThatThrownBy(() -> fileStorage.metadata(fileId))
                .isInstanceOf(IllegalArgumentException.class);

        mvc.perform(get("/banco/rendicontazione/export/{jobId}/download", jobId)
                        .with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().isNotFound());
    }

    @Test
    void queueSaturationRejectsNewExportMarksJobFallitoAndAuditsFailure() throws Exception {
        ReportingPeriod period = currentPeriod();
        createApprovedReport(operatoreId, period, "Mario", "Rossi", "RSSMRA80A01F839W", 15, 2, 5);

        CountDownLatch workersStarted = new CountDownLatch(2);
        CountDownLatch releaseHold = new CountDownLatch(1);
        for (int i = 0; i < 12; i++) {
            exportExecutor.execute(() -> {
                workersStarted.countDown();
                try {
                    releaseHold.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        assertThat(workersStarted.await(5, TimeUnit.SECONDS)).isTrue();

        try {
            mvc.perform(post("/banco/rendicontazione/export")
                            .param("periodo", period.code())
                            .param("formato", "CSV")
                            .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/banco/rendicontazione"))
                    .andExpect(flash().attribute("exportError",
                            "Troppe esportazioni in corso, riprova tra qualche minuto"));

            Integer failedJobs = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM report_export_jobs WHERE status = ?",
                    Integer.class, ExportStatus.FALLITO.name());
            Integer runningJobs = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM report_export_jobs WHERE status = ?",
                    Integer.class, ExportStatus.IN_CORSO.name());
            Integer failedAudits = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND action = ? AND outcome = ?",
                    Integer.class, bancoId, AuditAction.REPORT_EXPORTED.name(), AuditOutcome.FAILURE.name());

            assertThat(failedJobs).isEqualTo(1);
            assertThat(runningJobs).isZero();
            assertThat(failedAudits).isEqualTo(1);
        } finally {
            releaseHold.countDown();
            for (int i = 0; i < 50 && exportExecutor.getActiveCount() > 0; i++) {
                Thread.sleep(50);
            }
        }
    }

    @Test
    void concurrentSubmissionsDuringAsyncExportLoseZeroReports() throws Exception {
        ReportingPeriod period = currentPeriod();
        createApprovedReport(operatoreId, period, "Seed", "Operatore", "RSSMRA80A01F839W", 30, 3, 6);

        int concurrentOperators = 20;
        List<String> operatorEmails = new ArrayList<>();
        for (int i = 0; i < concurrentOperators; i++) {
            String email = "peak." + i + "." + UUID.randomUUID().toString().substring(0, 6) + "@picus.it";
            registerOperator(email);
            operatorEmails.add(email);
        }

        String exportRedirect = mvc.perform(post("/banco/rendicontazione/export")
                        .param("periodo", period.code())
                        .param("formato", "CSV")
                        .with(csrf()).with(as(bancoEmail, Role.BANCO)))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        UUID jobId = UUID.fromString(exportRedirect.substring(exportRedirect.lastIndexOf('/') + 1));

        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (String email : operatorEmails) {
                results.add(pool.submit(() -> {
                    String draftRedirect = mvc.perform(post("/schede/nuova")
                                    .param("periodo", period.code())
                                    .with(csrf()).with(as(email, Role.OPERATORE)))
                            .andReturn().getResponse().getRedirectedUrl();
                    String id = draftRedirect.split("/")[2];
                    mvc.perform(post("/schede/{id}/sezioni/1", id).with(csrf()).with(as(email, Role.OPERATORE))
                            .param("firstName", "Nome").param("lastName", "Cognome")
                            .param("birthPlace", "Napoli").param("birthDate", "1985-01-01")
                            .param("fiscalCode", "RSSMRA80A01F839W"));
                    mvc.perform(post("/schede/{id}/sezioni/2", id).with(csrf()).with(as(email, Role.OPERATORE))
                            .param("operatorType", "ASSISTENTE_SOCIALE")
                            .param("contractType", "FULL_TIME_INDETERMINATO").param("level", "D2"));
                    mvc.perform(post("/schede/{id}/sezioni/3", id).with(csrf()).with(as(email, Role.OPERATORE))
                            .param("hourlyCost", "20.00").param("hours", "100"));
                    mvc.perform(post("/schede/{id}/sezioni/4", id).with(csrf()).with(as(email, Role.OPERATORE))
                            .param("households", "5").param("beneficiaries", "10")
                            .param("women", "5").param("men", "5")
                            .param("under18", "2").param("from18to29", "3").param("from30to64", "3").param("over64", "2")
                            .param("withDisabilities", "1").param("thirdCountryNationals", "1")
                            .param("foreignersAndMinorities", "1").param("homeless", "0"));
                    mvc.perform(post("/schede/{id}/sezioni/5", id).with(csrf()).with(as(email, Role.OPERATORE))
                            .param("householdsToPublicServices", "2").param("householdsToPrivateServices", "1"));
                    return mvc.perform(post("/schede/{id}/invia", id).param("conferma", "true")
                                    .with(csrf()).with(as(email, Role.OPERATORE)))
                            .andReturn().getResponse().getStatus();
                }));
            }

            for (Future<Integer> f : results) {
                assertThat(f.get(15, TimeUnit.SECONDS)).isEqualTo(302);
            }
        } finally {
            pool.shutdownNow();
        }

        awaitCompletion(jobId);
        ExportJob completed = exportJobs.findById(jobId).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(ExportStatus.PRONTO);

        Integer totalNonDraftCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM quarterly_reports WHERE status IN ('INVIATA', 'APPROVATA')",
                Integer.class);
        assertThat(totalNonDraftCount).isEqualTo(1 + concurrentOperators);
    }
}
