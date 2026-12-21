package it.unina.picus.reporting.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.organizations.api.RecipientQueryService;
import it.unina.picus.reporting.domain.OptMeasureCount;
import it.unina.picus.reporting.domain.OptQuarterlyReport;
import it.unina.picus.reporting.domain.OptQuarterlyReportRepository;
import it.unina.picus.reporting.domain.OptReportStatus;
import it.unina.picus.reporting.domain.ReportingCalendar;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The OPT 7-day window (ADR-034) at the service level, with a fixed clock: the Spring
 * integration tests always run "today", so only a fixed {@link Clock} can place the OPT
 * exactly on day 7 after the quarter ends — and on day 8. The calendar arithmetic itself
 * is covered by {@code ReportingCalendarTest}.
 */
class OptQuarterlyReportServiceTest {

    private static final UUID OPT_ID = UUID.randomUUID();
    private static final UUID MEASURE = UUID.randomUUID();
    private static final ReportingPeriod Q4_2026 = new ReportingPeriod(2026, 4);
    private static final LocalDate DAY_SEVEN = LocalDate.of(2027, 1, 7);
    private static final LocalDate DAY_EIGHT = LocalDate.of(2027, 1, 8);

    private record Fixture(OptQuarterlyReportService service, OptQuarterlyReport report) {
    }

    private Fixture serviceAt(LocalDate date) {
        OptQuarterlyReport report = OptQuarterlyReport.draft(OPT_ID, Q4_2026,
                List.of(new OptMeasureCount(MEASURE, "Supporto psicologico", 3)),
                Instant.parse("2027-01-02T10:00:00Z"));

        OptQuarterlyReportRepository reports = mock(OptQuarterlyReportRepository.class);
        when(reports.findByIdAndOptId(report.getId(), OPT_ID)).thenReturn(Optional.of(report));
        when(reports.findByOptId(OPT_ID)).thenReturn(List.of());
        when(reports.findByOptIdAndPeriod(OPT_ID, Q4_2026)).thenReturn(Optional.empty());
        when(reports.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
        when(currentUser.currentUserId()).thenReturn(OPT_ID);

        RecipientQueryService profiles = mock(RecipientQueryService.class);
        when(profiles.findOfferedMeasureIdsByUserId(OPT_ID)).thenReturn(Set.of(MEASURE));

        CatalogQueryService catalog = mock(CatalogQueryService.class);
        when(catalog.findByIds(any())).thenReturn(List.of(
                new MeasureDto(MEASURE, "Supporto psicologico", "Salute e Benessere", "Colloqui.", true)));

        Clock clock = Clock.fixed(date.atTime(10, 0).toInstant(ZoneOffset.UTC), ZoneId.of("Europe/Rome"));
        var service = new OptQuarterlyReportService(reports, currentUser, profiles, catalog,
                new ReportingCalendar(7), clock);
        return new Fixture(service, report);
    }

    @Test
    void submitOnTheSeventhDayStillWorks() {
        Fixture fixture = serviceAt(DAY_SEVEN);

        fixture.service().submit(fixture.report().getId().toString());

        assertThat(fixture.report().getStatus()).isEqualTo(OptReportStatus.INVIATA);
    }

    @Test
    void submitAndSaveAfterTheSeventhDayAreRejected() {
        Fixture fixture = serviceAt(DAY_EIGHT);
        String id = fixture.report().getId().toString();

        assertThatThrownBy(() -> fixture.service().submit(id))
                .isInstanceOf(ReportingPeriodClosedException.class);
        assertThatThrownBy(() -> fixture.service().saveDraft(id, java.util.Map.of(MEASURE, 5), java.util.Map.of()))
                .isInstanceOf(ReportingPeriodClosedException.class);

        // Nothing was sent or changed: the window is closed, the report stays a draft.
        assertThat(fixture.report().getStatus()).isEqualTo(OptReportStatus.BOZZA);
        assertThat(fixture.report().totalBeneficiaries()).isEqualTo(3);
    }

    @Test
    void previousQuarterLeavesTheStartablePeriodsAfterTheSeventhDay() {
        assertThat(serviceAt(DAY_SEVEN).service().periodsToStart())
                .extracting(OpenPeriodView::code).containsExactly("2027-Q1", "2026-Q4");
        assertThat(serviceAt(DAY_EIGHT).service().periodsToStart())
                .extracting(OpenPeriodView::code).containsExactly("2027-Q1");
    }

    @Test
    void createDraftAfterTheDeadlineIsRejected() {
        Fixture fixture = serviceAt(DAY_EIGHT);

        assertThatThrownBy(() -> fixture.service().createDraft("2026-Q4"))
                .isInstanceOf(ReportingPeriodClosedException.class);
    }
}
