package it.unina.picus.reporting.application;

import it.unina.picus.reporting.domain.ContractType;
import it.unina.picus.reporting.domain.ExportFormat;
import it.unina.picus.reporting.domain.ExportReportRepository;
import it.unina.picus.reporting.domain.ExportReportRow;
import it.unina.picus.reporting.domain.OperatorLevel;
import it.unina.picus.reporting.domain.OperatorType;
import it.unina.picus.reporting.domain.ReportingPeriod;
import org.apache.commons.compress.archivers.zip.Zip64Mode;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * Generatore streaming per CSV (UTF-8 con BOM, separatore {@code ;}, protezione CSV injection)
 * ed Excel {@code .xlsx} ({@link SXSSFWorkbook}) secondo il modello grafico ministeriale
 * {@code Scheda operatore} (US#40, ADR-030).
 * <p>
 * Popola i dati anagrafici dell'operatore associato (nome, cognome, luogo e data di nascita,
 * codice fiscale) e tutti i dati quantitativi delle schede approvate nel trimestre.
 */
final class ReportExportFormatter {

    private static final byte[] UTF8_BOM = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final String CSV_SEP = ";";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ReportExportFormatter() {
    }

    static void write(ExportFormat format,
                      ReportingPeriod period,
                      IntFunction<ExportReportRepository.ExportReportPage> pageReader,
                      OutputStream out) throws IOException {
        Totals totals = aggregate(pageReader);
        List<TemplateRow> rows = buildTemplateRows(period, totals);
        switch (format) {
            case CSV -> writeCsv(rows, out);
            case XLSX -> writeXlsx(period, rows, out);
        }
    }

    private static Totals aggregate(IntFunction<ExportReportRepository.ExportReportPage> pageReader) {
        Totals totals = new Totals();
        int pageNum = 0;
        ExportReportRepository.ExportReportPage page;
        do {
            page = pageReader.apply(pageNum++);
            for (ExportReportRow row : page.rows()) {
                totals.add(row);
            }
        } while (page.hasNext());
        return totals;
    }

    private static List<TemplateRow> buildTemplateRows(ReportingPeriod period, Totals t) {
        long genderTotal = t.women + t.men;
        long ageTotal = t.under18 + t.from18to29 + t.from30to64 + t.over64;

        return List.of(
                TemplateRow.section("DATI ANAGRAFICI"),
                TemplateRow.empty(),
                TemplateRow.personalBox("NOME", String.join(", ", t.firstNames)),
                TemplateRow.personalBox("COGNOME", String.join(", ", t.lastNames)),
                TemplateRow.personalBox("NATA/O A ", String.join(", ", t.birthPlaces)),
                TemplateRow.personalBox("IL ", String.join(", ", t.birthDates)),
                TemplateRow.personalBox("CODICE FISCALE", String.join(", ", t.fiscalCodes)),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.section("TIPOLOGIA OPERATORE"),
                TemplateRow.empty(),
                TemplateRow.mark("ASSISTENTE SOCIALE", t.operatorTypes.contains(OperatorType.ASSISTENTE_SOCIALE)),
                TemplateRow.empty(),
                TemplateRow.mark("PSICOLOGO", t.operatorTypes.contains(OperatorType.PSICOLOGO)),
                TemplateRow.empty(),
                TemplateRow.mark("MEDIATORE SOCIO CULTURALE", t.operatorTypes.contains(OperatorType.MEDIATORE_SOCIO_CULTURALE)),
                TemplateRow.empty(),
                TemplateRow.instruction("Contrassegnare con la X tipo operatore"),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.section("TIPOLOGIA CONTRATTO"),
                TemplateRow.mark("Dipendente full time - indeterminato", t.contractTypes.contains(ContractType.FULL_TIME_INDETERMINATO)),
                TemplateRow.mark("Dipendente part-time - indeterminato", t.contractTypes.contains(ContractType.PART_TIME_INDETERMINATO)),
                TemplateRow.mark("Dipendente full time - determinato", t.contractTypes.contains(ContractType.FULL_TIME_DETERMINATO)),
                TemplateRow.mark("Dipendente part-time - determinato", t.contractTypes.contains(ContractType.PART_TIME_DETERMINATO)),
                TemplateRow.mark("Contratto Co.Co.Co.", t.contractTypes.contains(ContractType.CO_CO_CO)),
                TemplateRow.mark("Contratto di Prestazione d'opera", t.contractTypes.contains(ContractType.PRESTAZIONE_OPERA)),
                TemplateRow.mark("Prestazione occasionale", t.contractTypes.contains(ContractType.PRESTAZIONE_OCCASIONALE)),
                TemplateRow.empty(),
                TemplateRow.instruction("Contrassegnare con la X la tipologia"),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.section("AREA LIVELLO OPERATORE O EQUIVALENTE"),
                TemplateRow.mark("Livello C3", t.levels.contains(OperatorLevel.C3)),
                TemplateRow.mark("Livello D1", t.levels.contains(OperatorLevel.D1)),
                TemplateRow.mark("Livello D2", t.levels.contains(OperatorLevel.D2)),
                TemplateRow.mark("Livello D3", t.levels.contains(OperatorLevel.D3)),
                TemplateRow.mark("Livello E1", t.levels.contains(OperatorLevel.E1)),
                TemplateRow.mark("Livello E2", t.levels.contains(OperatorLevel.E2)),
                TemplateRow.empty(),
                TemplateRow.instruction("Contrassegnare con la X il livello"),
                TemplateRow.empty(),
                TemplateRow.boxedText("COSTO ORARIO LORDO                        ", ""),
                TemplateRow.empty(),
                TemplateRow.number("NUMERO ORE PRESTATE NEL TRIMESTRE", t.hours, RowTone.PLAIN),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.boxedText("TRIMESTRE DI MONITORAGGIO", period.label().toUpperCase(Locale.ITALY)),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.number("NUMERO NUCLEI FAMILIANI INCONTRATI", t.households, RowTone.PLAIN),
                TemplateRow.empty(),
                TemplateRow.number("NUMERO DESTINATAI FINALI", t.beneficiaries, RowTone.PLAIN),
                TemplateRow.empty(),
                TemplateRow.number("DONNE", t.women, RowTone.PLAIN),
                TemplateRow.empty(),
                TemplateRow.number("UOMINI", t.men, RowTone.PLAIN),
                TemplateRow.empty(),
                TemplateRow.totalRow(genderTotal),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.number("ETA' < 18 ANNI", t.under18, RowTone.AGE),
                TemplateRow.empty(),
                TemplateRow.number("ETA'  18 -29 ANNI", t.from18to29, RowTone.AGE),
                TemplateRow.empty(),
                TemplateRow.number("ETA'  30-64 ANNI", t.from30to64, RowTone.AGE),
                TemplateRow.empty(),
                TemplateRow.number("ETA' > 65 ANNI", t.over64, RowTone.AGE),
                TemplateRow.empty(),
                TemplateRow.totalRow(ageTotal),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.number("PERSONE CON DISABILITA'", t.withDisabilities, RowTone.CATEGORY),
                TemplateRow.empty(),
                TemplateRow.number("CITTADINI PAESI TERZI", t.thirdCountryNationals, RowTone.CATEGORY),
                TemplateRow.empty(),
                TemplateRow.number("STRANIERI E MINORANZE", t.foreignersAndMinorities, RowTone.CATEGORY),
                TemplateRow.empty(),
                TemplateRow.number("SENZA DIMORA", t.homeless, RowTone.CATEGORY),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.number("NUCLEI ACCOMPAGNATI AI SERVIZI PUBBLICI", t.householdsToPublicServices, RowTone.SERVICE),
                TemplateRow.empty(),
                TemplateRow.number("NUCLEI ACCOMPAGNATI AI SERVIZI PRIVATI", t.householdsToPrivateServices, RowTone.SERVICE),
                TemplateRow.empty(),
                TemplateRow.empty(),
                TemplateRow.signature("FIRMA OPERATORE SOCIALE")
        );
    }

    private static void writeCsv(List<TemplateRow> rows, OutputStream out) throws IOException {
        out.write(UTF8_BOM);
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        for (TemplateRow row : rows) {
            writer.write(formatCsvCell(row.col0()));
            writer.write(CSV_SEP);
            writer.write(formatCsvCell(row.col1AsString()));
            writer.write(CSV_SEP);
            writer.write(formatCsvCell(row.col2()));
            writer.write("\r\n");
        }
        writer.flush();
    }

    private static void writeXlsx(ReportingPeriod period,
                                  List<TemplateRow> rows,
                                  OutputStream out) throws IOException {
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100)) {
            workbook.setCompressTempFiles(true);
            workbook.setZip64Mode(Zip64Mode.Never);
            try {
                Sheet sheet = workbook.createSheet("Rendicontazione " + period.code());
                sheet.setDisplayGridlines(true);
                sheet.setColumnWidth(0, 44 * 256);
                sheet.setColumnWidth(1, 14 * 256);
                sheet.setColumnWidth(2, 36 * 256);

                TemplateStyles styles = new TemplateStyles(workbook);

                for (int i = 0; i < rows.size(); i++) {
                    TemplateRow tr = rows.get(i);
                    Row excelRow = sheet.createRow(i);

                    Cell c0 = excelRow.createCell(0);
                    Cell c1 = excelRow.createCell(1);
                    Cell c2 = excelRow.createCell(2);

                    switch (tr.kind()) {
                        case EMPTY -> {
                            // Riga vuota di spaziatura
                        }
                        case SECTION -> {
                            c0.setCellValue(neutralizeFormula(tr.col0()));
                            c0.setCellStyle(styles.sectionHeader);
                        }
                        case INSTRUCTION -> {
                            c0.setCellValue(neutralizeFormula(tr.col0()));
                            c0.setCellStyle(styles.instruction);
                        }
                        case PERSONAL_BOX -> {
                            c0.setCellValue(neutralizeFormula(tr.col0()));
                            c0.setCellStyle(styles.boxedLabel);
                            c1.setCellValue(neutralizeFormula(tr.col1Text()));
                            c1.setCellStyle(styles.boxedValueLeft);
                            c2.setCellStyle(styles.boxedValueLeft);
                            sheet.addMergedRegion(new CellRangeAddress(i, i, 1, 2));
                        }
                        case MARK, BOXED_TEXT, NUMBER -> {
                            c0.setCellValue(neutralizeFormula(tr.col0()));
                            c0.setCellStyle(styles.labelStyle(tr.tone()));
                            if (tr.numericValue() != null) {
                                c1.setCellValue((double) tr.numericValue());
                            } else {
                                c1.setCellValue(neutralizeFormula(tr.col1Text()));
                            }
                            c1.setCellStyle(styles.boxedCenter);
                        }
                        case TOTAL -> {
                            c1.setCellValue((double) tr.numericValue());
                            c1.setCellStyle(styles.totalRedBox);
                            c2.setCellValue(neutralizeFormula(tr.col2()));
                            c2.setCellStyle(styles.plainText);
                        }
                        case SIGNATURE -> {
                            c0.setCellValue(neutralizeFormula(tr.col0()));
                            c0.setCellStyle(styles.centeredText);
                        }
                    }
                }

                // Linea di firma sotto "FIRMA OPERATORE SOCIALE" (riga 89 in 1-based = index 88)
                Row sigLineRow = sheet.createRow(rows.size() + 1);
                Cell sigLineCell = sigLineRow.createCell(0);
                sigLineCell.setCellStyle(styles.signatureLine);

                workbook.write(out);
            } finally {
                workbook.dispose();
            }
        }
    }

    /**
     * Neutralizza potenziali formule Excel (CSV injection, ADR-030) ed effettua l'escape CSV RFC-4180
     * con separatore {@code ;}.
     */
    static String formatCsvCell(String raw) {
        String safe = neutralizeFormula(raw);
        if (safe.indexOf(';') >= 0 || safe.indexOf('"') >= 0 || safe.indexOf('\n') >= 0 || safe.indexOf('\r') >= 0) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    static String neutralizeFormula(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    private enum RowKind {
        EMPTY, SECTION, INSTRUCTION, PERSONAL_BOX, MARK, BOXED_TEXT, NUMBER, TOTAL, SIGNATURE
    }

    private enum RowTone {
        PLAIN, AGE, CATEGORY, SERVICE
    }

    private record TemplateRow(
            RowKind kind,
            RowTone tone,
            String col0,
            String col1Text,
            Long numericValue,
            String col2) {

        static TemplateRow empty() {
            return new TemplateRow(RowKind.EMPTY, RowTone.PLAIN, "", "", null, "");
        }

        static TemplateRow section(String title) {
            return new TemplateRow(RowKind.SECTION, RowTone.PLAIN, title, "", null, "");
        }

        static TemplateRow instruction(String text) {
            return new TemplateRow(RowKind.INSTRUCTION, RowTone.PLAIN, text, "", null, "");
        }

        static TemplateRow personalBox(String label, String value) {
            return new TemplateRow(RowKind.PERSONAL_BOX, RowTone.PLAIN, label, value == null ? "" : value, null, "");
        }

        static TemplateRow mark(String label, boolean selected) {
            return new TemplateRow(RowKind.MARK, RowTone.PLAIN, label, selected ? "X" : "", null, "");
        }

        static TemplateRow boxedText(String label, String value) {
            return new TemplateRow(RowKind.BOXED_TEXT, RowTone.PLAIN, label, value == null ? "" : value, null, "");
        }

        static TemplateRow number(String label, long value, RowTone tone) {
            return new TemplateRow(RowKind.NUMBER, tone, label, "", value, "");
        }

        static TemplateRow totalRow(long value) {
            return new TemplateRow(RowKind.TOTAL, RowTone.PLAIN, "", "", value, "Totale = Numero destinatari finali");
        }

        static TemplateRow signature(String label) {
            return new TemplateRow(RowKind.SIGNATURE, RowTone.PLAIN, label, "", null, "");
        }

        String col1AsString() {
            return numericValue != null ? Long.toString(numericValue) : col1Text;
        }
    }

    private static final class TemplateStyles {
        final CellStyle sectionHeader;
        final CellStyle instruction;
        final CellStyle plainText;
        final CellStyle centeredText;
        final CellStyle boxedLabel;
        final CellStyle boxedValueLeft;
        final CellStyle boxedCenter;
        final CellStyle totalRedBox;
        final CellStyle ageLabel;
        final CellStyle categoryLabel;
        final CellStyle serviceLabel;
        final CellStyle signatureLine;

        TemplateStyles(SXSSFWorkbook wb) {
            Font baseFont = wb.createFont();
            baseFont.setFontName("Calibri");
            baseFont.setFontHeightInPoints((short) 11);

            Font boldFont = wb.createFont();
            boldFont.setFontName("Calibri");
            boldFont.setFontHeightInPoints((short) 11);
            boldFont.setBold(true);

            Font italicBoldFont = wb.createFont();
            italicBoldFont.setFontName("Calibri");
            italicBoldFont.setFontHeightInPoints((short) 11);
            italicBoldFont.setBold(true);
            italicBoldFont.setItalic(true);

            Font redBoldFont = wb.createFont();
            redBoldFont.setFontName("Calibri");
            redBoldFont.setFontHeightInPoints((short) 11);
            redBoldFont.setBold(true);
            redBoldFont.setColor(IndexedColors.RED.getIndex());

            this.sectionHeader = wb.createCellStyle();
            sectionHeader.setFont(boldFont);
            sectionHeader.setFillForegroundColor(IndexedColors.YELLOW.getIndex());
            sectionHeader.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            this.instruction = wb.createCellStyle();
            instruction.setFont(italicBoldFont);

            this.plainText = wb.createCellStyle();
            plainText.setFont(baseFont);
            plainText.setVerticalAlignment(VerticalAlignment.CENTER);

            this.centeredText = wb.createCellStyle();
            centeredText.setFont(baseFont);
            centeredText.setAlignment(HorizontalAlignment.CENTER);

            this.boxedLabel = wb.createCellStyle();
            boxedLabel.setFont(baseFont);
            applyThinBorder(boxedLabel);

            this.boxedValueLeft = wb.createCellStyle();
            boxedValueLeft.setFont(baseFont);
            applyThinBorder(boxedValueLeft);

            this.boxedCenter = wb.createCellStyle();
            boxedCenter.setFont(boldFont);
            boxedCenter.setAlignment(HorizontalAlignment.CENTER);
            boxedCenter.setVerticalAlignment(VerticalAlignment.CENTER);
            applyThinBorder(boxedCenter);

            this.totalRedBox = wb.createCellStyle();
            totalRedBox.setFont(redBoldFont);
            totalRedBox.setAlignment(HorizontalAlignment.CENTER);
            totalRedBox.setVerticalAlignment(VerticalAlignment.CENTER);
            applyThinBorder(totalRedBox);

            this.ageLabel = createTonedStyle(wb, baseFont, new byte[]{(byte) 248, (byte) 203, (byte) 173});
            this.categoryLabel = createTonedStyle(wb, baseFont, new byte[]{(byte) 217, (byte) 225, (byte) 242});
            this.serviceLabel = createTonedStyle(wb, baseFont, new byte[]{(byte) 255, (byte) 230, (byte) 153});

            this.signatureLine = wb.createCellStyle();
            signatureLine.setBorderBottom(BorderStyle.MEDIUM);
        }

        CellStyle labelStyle(RowTone tone) {
            return switch (tone) {
                case PLAIN -> plainText;
                case AGE -> ageLabel;
                case CATEGORY -> categoryLabel;
                case SERVICE -> serviceLabel;
            };
        }

        private static CellStyle createTonedStyle(SXSSFWorkbook wb, Font font, byte[] rgb) {
            XSSFCellStyle style = (XSSFCellStyle) wb.createCellStyle();
            style.setFont(font);
            style.setFillForegroundColor(new XSSFColor(rgb, null));
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            style.setVerticalAlignment(VerticalAlignment.CENTER);
            return style;
        }

        private static void applyThinBorder(CellStyle style) {
            style.setBorderTop(BorderStyle.THIN);
            style.setBorderBottom(BorderStyle.THIN);
            style.setBorderLeft(BorderStyle.THIN);
            style.setBorderRight(BorderStyle.THIN);
        }
    }

    private static final class Totals {
        private final Set<String> firstNames = new LinkedHashSet<>();
        private final Set<String> lastNames = new LinkedHashSet<>();
        private final Set<String> birthPlaces = new LinkedHashSet<>();
        private final Set<String> birthDates = new LinkedHashSet<>();
        private final Set<String> fiscalCodes = new LinkedHashSet<>();
        private final Set<OperatorType> operatorTypes = EnumSet.noneOf(OperatorType.class);
        private final Set<ContractType> contractTypes = EnumSet.noneOf(ContractType.class);
        private final Set<OperatorLevel> levels = EnumSet.noneOf(OperatorLevel.class);
        private long hours;
        private long households;
        private long beneficiaries;
        private long women;
        private long men;
        private long under18;
        private long from18to29;
        private long from30to64;
        private long over64;
        private long withDisabilities;
        private long thirdCountryNationals;
        private long foreignersAndMinorities;
        private long homeless;
        private long householdsToPublicServices;
        private long householdsToPrivateServices;

        void add(ExportReportRow r) {
            addText(firstNames, r.firstName());
            addText(lastNames, r.lastName());
            addText(birthPlaces, r.birthPlace());
            if (r.birthDate() != null) {
                birthDates.add(r.birthDate().format(DATE_FMT));
            }
            addText(fiscalCodes, r.fiscalCode());
            if (r.operatorType() != null) {
                operatorTypes.add(r.operatorType());
            }
            if (r.contractType() != null) {
                contractTypes.add(r.contractType());
            }
            if (r.level() != null) {
                levels.add(r.level());
            }
            hours += val(r.hours());
            households += val(r.households());
            beneficiaries += val(r.beneficiaries());
            women += val(r.women());
            men += val(r.men());
            under18 += val(r.under18());
            from18to29 += val(r.from18to29());
            from30to64 += val(r.from30to64());
            over64 += val(r.over64());
            withDisabilities += val(r.withDisabilities());
            thirdCountryNationals += val(r.thirdCountryNationals());
            foreignersAndMinorities += val(r.foreignersAndMinorities());
            homeless += val(r.homeless());
            householdsToPublicServices += val(r.householdsToPublicServices());
            householdsToPrivateServices += val(r.householdsToPrivateServices());
        }

        private static void addText(Set<String> target, String value) {
            if (value != null && !value.isBlank()) {
                target.add(value.trim());
            }
        }

        private static long val(Integer v) {
            return v == null ? 0L : v;
        }
    }
}
