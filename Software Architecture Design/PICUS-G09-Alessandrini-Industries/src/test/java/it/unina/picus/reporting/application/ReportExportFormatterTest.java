package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.ContractType;
import it.unina.picus.reporting.domain.ExportFormat;
import it.unina.picus.reporting.domain.ExportReportRepository;
import it.unina.picus.reporting.domain.ExportReportRow;
import it.unina.picus.reporting.domain.OperatorLevel;
import it.unina.picus.reporting.domain.OperatorType;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReportExportFormatterTest {

    private static final ReportingPeriod PERIOD = new ReportingPeriod(2026, 4);

    @Test
    void writesCsvFollowingMinisterialTemplateWithBomSemicolonPersonalDataAndAggregatedTotals() throws Exception {
        ExportReportRow r1 = sampleRow("Mario", "Rossi", "Napoli", LocalDate.of(1980, 1, 15), "RSSMRA80A15F839W",
                100, 10, 25, 15, 10);
        ExportReportRow r2 = sampleRow("Mario", "Rossi", "Napoli", LocalDate.of(1980, 1, 15), "RSSMRA80A15F839W",
                50, 4, 12, 6, 6);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ReportExportFormatter.write(
                ExportFormat.CSV,
                PERIOD,
                page -> page == 0
                        ? new ExportReportRepository.ExportReportPage(List.of(r1), true)
                        : new ExportReportRepository.ExportReportPage(List.of(r2), false),
                out
        );

        byte[] bytes = out.toByteArray();
        assertThat(bytes[0]).isEqualTo((byte) 0xEF);
        assertThat(bytes[1]).isEqualTo((byte) 0xBB);
        assertThat(bytes[2]).isEqualTo((byte) 0xBF);

        String csv = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        String[] lines = csv.split("\r\n");
        assertThat(lines).hasSize(87);
        assertThat(lines[0]).isEqualTo("DATI ANAGRAFICI;;");
        assertThat(lines[2]).isEqualTo("NOME;Mario;");
        assertThat(lines[3]).isEqualTo("COGNOME;Rossi;");
        assertThat(lines[4]).isEqualTo("NATA/O A ;Napoli;");
        assertThat(lines[5]).isEqualTo("IL ;15/01/1980;");
        assertThat(lines[6]).isEqualTo("CODICE FISCALE;RSSMRA80A15F839W;");
        assertThat(lines[11]).isEqualTo("ASSISTENTE SOCIALE;X;");
        assertThat(lines[13]).isEqualTo("PSICOLOGO;;");
        assertThat(lines[25]).isEqualTo("Contratto Co.Co.Co.;X;");
        assertThat(lines[35]).isEqualTo("Livello D2;X;");
        assertThat(lines[42]).startsWith("COSTO ORARIO LORDO");
        assertThat(lines[42]).endsWith(";;");
        assertThat(lines[44]).isEqualTo("NUMERO ORE PRESTATE NEL TRIMESTRE;150;");
        assertThat(lines[47]).isEqualTo("TRIMESTRE DI MONITORAGGIO;OTTOBRE - NOVEMBRE - DICEMBRE 2026;");
        assertThat(lines[50]).isEqualTo("NUMERO NUCLEI FAMILIANI INCONTRATI;14;");
        assertThat(lines[52]).isEqualTo("NUMERO DESTINATAI FINALI;37;");
        assertThat(lines[54]).isEqualTo("DONNE;21;");
        assertThat(lines[56]).isEqualTo("UOMINI;16;");
        assertThat(lines[58]).isEqualTo(";37;Totale = Numero destinatari finali");
        assertThat(lines[69]).isEqualTo(";37;Totale = Numero destinatari finali");
        assertThat(lines[81]).isEqualTo("NUCLEI ACCOMPAGNATI AI SERVIZI PUBBLICI;4;");
        assertThat(lines[83]).isEqualTo("NUCLEI ACCOMPAGNATI AI SERVIZI PRIVATI;2;");
        assertThat(lines[86]).isEqualTo("FIRMA OPERATORE SOCIALE;;");
    }

    @Test
    void neutralizesCsvFormulaInjectionPrefixes() {
        assertThat(ReportExportFormatter.formatCsvCell("=CMD|'/C calc'!A0")).isEqualTo("'=CMD|'/C calc'!A0");
        assertThat(ReportExportFormatter.formatCsvCell("+SUM(A1:A2)")).isEqualTo("'+SUM(A1:A2)");
        assertThat(ReportExportFormatter.formatCsvCell("-1+1")).isEqualTo("'-1+1");
        assertThat(ReportExportFormatter.formatCsvCell("@SUM(1+1)")).isEqualTo("'@SUM(1+1)");
        assertThat(ReportExportFormatter.formatCsvCell("=1;2\"3")).isEqualTo("\"'=1;2\"\"3\"");
        assertThat(ReportExportFormatter.formatCsvCell("Valore normale")).isEqualTo("Valore normale");
    }

    @Test
    void writesStreamingXlsxFollowingMinisterialTemplateWithPersonalData() throws Exception {
        ExportReportRow r1 = sampleRow("Giulia", "Bianchi", "Salerno", LocalDate.of(1990, 7, 22), "BNCGLI90L62H703K",
                80, 5, 14, 8, 6);
        ExportReportRow r2 = sampleRow("Giulia", "Bianchi", "Salerno", LocalDate.of(1990, 7, 22), "BNCGLI90L62H703K",
                40, 3, 10, 4, 6);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ReportExportFormatter.write(
                ExportFormat.XLSX,
                PERIOD,
                page -> new ExportReportRepository.ExportReportPage(List.of(r1, r2), false),
                out
        );

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(out.toByteArray()))) {
            var sheet = wb.getSheet("Rendicontazione 2026-Q4");
            assertThat(sheet).isNotNull();
            assertThat(sheet.getLastRowNum()).isEqualTo(88);
            assertThat(sheet.getColumnWidth(0)).isGreaterThan(30 * 256);
            assertThat(sheet.getNumMergedRegions()).isEqualTo(5);

            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("DATI ANAGRAFICI");
            assertThat(sheet.getRow(2).getCell(1).getStringCellValue()).isEqualTo("Giulia");
            assertThat(sheet.getRow(3).getCell(1).getStringCellValue()).isEqualTo("Bianchi");
            assertThat(sheet.getRow(4).getCell(1).getStringCellValue()).isEqualTo("Salerno");
            assertThat(sheet.getRow(5).getCell(1).getStringCellValue()).isEqualTo("22/07/1990");
            assertThat(sheet.getRow(6).getCell(1).getStringCellValue()).isEqualTo("BNCGLI90L62H703K");
            assertThat(sheet.getRow(11).getCell(1).getStringCellValue()).isEqualTo("X");
            assertThat(sheet.getRow(44).getCell(1).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(sheet.getRow(44).getCell(1).getNumericCellValue()).isEqualTo(120.0);
            assertThat(sheet.getRow(47).getCell(1).getStringCellValue()).isEqualTo("OTTOBRE - NOVEMBRE - DICEMBRE 2026");
            assertThat(sheet.getRow(52).getCell(1).getNumericCellValue()).isEqualTo(24.0);
            assertThat(sheet.getRow(58).getCell(1).getNumericCellValue()).isEqualTo(24.0);
            assertThat(sheet.getRow(58).getCell(2).getStringCellValue()).isEqualTo("Totale = Numero destinatari finali");
        }
    }

    private static ExportReportRow sampleRow(String firstName, String lastName, String birthPlace,
                                             LocalDate birthDate, String fiscalCode,
                                             int hours, int households, int beneficiaries, int women, int men) {
        return new ExportReportRow(
                UUID.randomUUID(),
                UUID.randomUUID(),
                PERIOD,
                firstName,
                lastName,
                birthPlace,
                birthDate,
                fiscalCode,
                OperatorType.ASSISTENTE_SOCIALE,
                ContractType.CO_CO_CO,
                OperatorLevel.D2,
                hours,
                households,
                beneficiaries,
                women,
                men,
                2,
                3,
                beneficiaries - 7,
                2,
                1,
                2,
                1,
                0,
                2,
                1,
                Instant.parse("2026-12-09T11:30:00Z")
        );
    }
}
