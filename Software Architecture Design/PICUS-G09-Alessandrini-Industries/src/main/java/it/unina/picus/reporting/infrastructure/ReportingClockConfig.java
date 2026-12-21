package it.unina.picus.reporting.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * System clock for the reporting submission window (Europe/Rome), exposed as a bean so
 * tests can pin "today" inside the window instead of depending on the real date.
 */
@Configuration
public class ReportingClockConfig {

    @Bean(name = "reportingClock")
    public Clock reportingClock() {
        return Clock.system(ZoneId.of("Europe/Rome"));
    }
}
