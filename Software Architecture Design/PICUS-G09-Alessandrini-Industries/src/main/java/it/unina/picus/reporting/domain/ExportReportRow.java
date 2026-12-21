package it.unina.picus.reporting.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Proiezione dei dati di una scheda {@code APPROVATA} per l'esportazione (ADR-027, ADR-030),
 * comprensiva dei dati anagrafici decifrati dell'operatore ma priva del costo orario.
 */
public record ExportReportRow(
        UUID reportId,
        UUID operatorId,
        ReportingPeriod period,
        String firstName,
        String lastName,
        String birthPlace,
        LocalDate birthDate,
        String fiscalCode,
        OperatorType operatorType,
        ContractType contractType,
        OperatorLevel level,
        Integer hours,
        Integer households,
        Integer beneficiaries,
        Integer women,
        Integer men,
        Integer under18,
        Integer from18to29,
        Integer from30to64,
        Integer over64,
        Integer withDisabilities,
        Integer thirdCountryNationals,
        Integer foreignersAndMinorities,
        Integer homeless,
        Integer householdsToPublicServices,
        Integer householdsToPrivateServices,
        Instant submittedAt) {
}
