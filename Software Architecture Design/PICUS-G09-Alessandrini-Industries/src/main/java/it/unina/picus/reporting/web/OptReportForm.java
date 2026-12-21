package it.unina.picus.reporting.web;

import it.unina.picus.reporting.application.OptReportDetailView;
import it.unina.picus.reporting.domain.OptAgeCounts;
import org.springframework.validation.BindingResult;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Form of the OPT quarterly report (US#143): one row per declared measure with its total
 * count of assisted people. The measure name travels hidden only so the page can be
 * re-rendered with the typed values after an error; the server never trusts it.
 * <p>
 * The counts stay raw strings here and are converted by {@link #toCounts(BindingResult)}:
 * a plain {@code Integer} binding would collapse every conversion problem (letters,
 * {@code 1e3} notation, overflow beyond {@code Integer.MAX_VALUE}) into the same generic
 * "not an integer" message, while each case deserves its own explanation.
 */
public class OptReportForm {

    private List<Line> lines = new ArrayList<>();

    public static OptReportForm from(OptReportDetailView report) {
        OptReportForm form = new OptReportForm();
        form.lines = report.lines().stream()
                .map(line -> {
                    Line row = new Line();
                    row.measureId = line.measureId();
                    row.measureName = line.measureName();
                    row.beneficiaries = line.beneficiaries() == null ? null : line.beneficiaries().toString();
                    row.under18 = asString(line.ages().under18());
                    row.from18to29 = asString(line.ages().from18to29());
                    row.from30to64 = asString(line.ages().from30to64());
                    row.over64 = asString(line.ages().over64());
                    return row;
                })
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        return form;
    }

    /**
     * Converts the typed counts by measure id, in form order (blank stays null, as drafts allow
     * it). Values that are not plain integers syntax-wise, or out of the {@code int} range, are
     * rejected into {@code errors} with a message named for the actual problem; negative values
     * in range convert fine and are refused by the domain rules instead.
     */
    public Map<UUID, Integer> toCounts(BindingResult errors) {
        Map<UUID, Integer> counts = new LinkedHashMap<>();
        if (lines != null) {
            for (int i = 0; i < lines.size(); i++) {
                Line line = lines.get(i);
                if (line.measureId == null) {
                    continue;
                }
                counts.put(line.measureId, convert(line.beneficiaries, "lines[" + i + "].beneficiaries", errors));
            }
        }
        return counts;
    }

    /** Converts the optional age subdivision of each line, with the same rules as the totals. */
    public Map<UUID, OptAgeCounts> toAgeCounts(BindingResult errors) {
        Map<UUID, OptAgeCounts> agesByMeasure = new LinkedHashMap<>();
        if (lines != null) {
            for (int i = 0; i < lines.size(); i++) {
                Line line = lines.get(i);
                if (line.measureId == null) {
                    continue;
                }
                String prefix = "lines[" + i + "].";
                agesByMeasure.put(line.measureId, new OptAgeCounts(
                        convert(line.under18, prefix + "under18", errors),
                        convert(line.from18to29, prefix + "from18to29", errors),
                        convert(line.from30to64, prefix + "from30to64", errors),
                        convert(line.over64, prefix + "over64", errors)));
            }
        }
        return agesByMeasure;
    }

    private static String asString(Integer value) {
        return value == null ? null : value.toString();
    }

    private static Integer convert(String rawValue, String field, BindingResult errors) {
        String raw = rawValue == null ? "" : rawValue.trim();
        if (raw.isEmpty()) {
            return null;
        }
        if (!raw.matches("-?\\d+")) {
            errors.rejectValue(field, "report.invalidNumber",
                    "Inserisci solo cifre: niente decimali, segno più o notazione scientifica (es. 1e3)");
            return null;
        }
        BigInteger value = new BigInteger(raw);
        if (value.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) > 0
                || value.compareTo(BigInteger.valueOf(Integer.MIN_VALUE)) < 0) {
            errors.rejectValue(field, "report.numberTooLarge",
                    "Il numero è troppo grande");
            return null;
        }
        return value.intValue();
    }

    public List<Line> getLines() {
        return lines;
    }

    public void setLines(List<Line> lines) {
        this.lines = lines;
    }

    public static class Line {
        private UUID measureId;
        private String measureName;
        private String beneficiaries;
        private String under18;
        private String from18to29;
        private String from30to64;
        private String over64;

        public UUID getMeasureId() {
            return measureId;
        }

        public void setMeasureId(UUID measureId) {
            this.measureId = measureId;
        }

        public String getMeasureName() {
            return measureName;
        }

        public void setMeasureName(String measureName) {
            this.measureName = measureName;
        }

        public String getBeneficiaries() {
            return beneficiaries;
        }

        public void setBeneficiaries(String beneficiaries) {
            this.beneficiaries = beneficiaries;
        }

        public String getUnder18() {
            return under18;
        }

        public void setUnder18(String under18) {
            this.under18 = under18;
        }

        public String getFrom18to29() {
            return from18to29;
        }

        public void setFrom18to29(String from18to29) {
            this.from18to29 = from18to29;
        }

        public String getFrom30to64() {
            return from30to64;
        }

        public void setFrom30to64(String from30to64) {
            this.from30to64 = from30to64;
        }

        public String getOver64() {
            return over64;
        }

        public void setOver64(String over64) {
            this.over64 = over64;
        }
    }
}
