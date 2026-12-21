package it.unina.picus.organizations.application;

import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.domain.Municipality;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Importa massivamente account OPT e Operatori da file CSV (lato BANCO).
 */
@Service
public class CsvUserImportService {

    private static final DateTimeFormatter ITALIAN_DATE = DateTimeFormatter.ofPattern("d/M/yyyy");
    private static final int MAX_REPORTED_ERRORS = 5;

    private final AccountAdministrationService accountAdministrationService;
    private final MunicipalityRepository municipalityRepository;

    public CsvUserImportService(AccountAdministrationService accountAdministrationService,
                                MunicipalityRepository municipalityRepository) {
        this.accountAdministrationService = accountAdministrationService;
        this.municipalityRepository = municipalityRepository;
    }

    @Transactional
    public int importUsers(byte[] csvBytes) {
        if (csvBytes == null || csvBytes.length == 0) {
            throw new CsvImportException("Il file CSV selezionato è vuoto.");
        }

        List<String> lines = readNonEmptyLines(csvBytes);
        if (lines.isEmpty()) {
            throw new CsvImportException("Il file CSV non contiene alcuna riga.");
        }

        String headerLine = stripUtf8Bom(lines.get(0));
        char delimiter = detectDelimiter(headerLine);
        List<String> rawHeaders = parseCsvLine(headerLine, delimiter);
        Map<String, Integer> headerIndex = buildHeaderIndex(rawHeaders);

        if (!hasAnyColumn(headerIndex, "email", "mail")
                || !hasAnyColumn(headerIndex, "ruolo", "role", "tipologia", "accounttype", "tipo")) {
            throw new CsvImportException(
                    "Intestazione CSV non valida. Colonne richieste: ruolo, email, comune, indirizzo "
                            + "(e per OPT: nomeStruttura, codiceFiscale; per Operatore: nome, cognome, sesso, dataNascita, luogoNascita, iban).");
        }

        if (lines.size() < 2) {
            throw new CsvImportException("Il file CSV contiene solo l'intestazione e nessun utente da importare.");
        }

        Map<String, String> municipalityLookup = buildMunicipalityLookup();
        Set<String> seenEmails = new HashSet<>();
        List<String> errors = new ArrayList<>();
        int importedCount = 0;

        for (int i = 1; i < lines.size(); i++) {
            int rowNumber = i + 1;
            List<String> fields = parseCsvLine(lines.get(i), delimiter);
            try {
                CreateAccountCommand command = toCommand(fields, headerIndex, municipalityLookup);
                String normalizedEmail = command.email().trim().toLowerCase(Locale.ROOT);
                if (!seenEmails.add(normalizedEmail)) {
                    throw new IllegalArgumentException("Email duplicata nel file CSV: " + normalizedEmail);
                }
                accountAdministrationService.createAccount(command);
                importedCount++;
            } catch (RuntimeException ex) {
                errors.add("Riga " + rowNumber + ": " + ex.getMessage());
            }
        }

        if (!errors.isEmpty()) {
            String summary = formatErrors(errors);
            throw new CsvImportException(summary, errors);
        }

        return importedCount;
    }

    private CreateAccountCommand toCommand(List<String> fields,
                                           Map<String, Integer> headerIndex,
                                           Map<String, String> municipalityLookup) {
        String rawRole = getValue(fields, headerIndex, "ruolo", "role", "tipologia", "accounttype", "tipo");
        String rawCategory = getValue(fields, headerIndex, "categoria", "operatorcategory", "categoriaoperatore");
        RoleAndCategory roleAndCategory = parseRoleAndCategory(rawRole, rawCategory);

        String email = getValue(fields, headerIndex, "email", "mail", "emailaccesso");
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("L'email è obbligatoria");
        }

        String rawMunicipality = getValue(fields, headerIndex,
                "comune", "municipality", "municipalitycode", "codiceistat");
        String municipalityCode = resolveMunicipalityCode(rawMunicipality, municipalityLookup);
        String address = getValue(fields, headerIndex, "indirizzo", "address", "indirizzosede");
        String phone = getValue(fields, headerIndex,
                "telefono", "phone", "numeroditelefono", "telefonocellulare", "cellulare");

        if (roleAndCategory.role() == Role.OPT) {
            String structureName = getValue(fields, headerIndex,
                    "nomestruttura", "structurename", "struttura", "nome");
            String taxCode = getValue(fields, headerIndex,
                    "codicefiscale", "taxcode", "cf", "piva", "partitaiva");
            return new CreateAccountCommand(
                    Role.OPT,
                    email.trim(),
                    municipalityCode,
                    address,
                    structureName,
                    taxCode,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    phone
            );
        }

        String firstName = getValue(fields, headerIndex, "nome", "firstname");
        String lastName = getValue(fields, headerIndex, "cognome", "lastname");
        String gender = getValue(fields, headerIndex, "sesso", "gender");
        LocalDate birthDate = parseBirthDate(getValue(fields, headerIndex,
                "datanascita", "birthdate", "datadinascita"));
        String birthPlace = getValue(fields, headerIndex,
                "luogonascita", "birthplace", "luogodinascita");
        String iban = roleAndCategory.category().requiresIban()
                ? getValue(fields, headerIndex, "iban")
                : null;
        String taxCodeOverride = getValue(fields, headerIndex,
                "codicefiscale", "taxcodeoverride", "taxcode", "cf");

        return new CreateAccountCommand(
                Role.OPERATORE,
                email.trim(),
                municipalityCode,
                address,
                null,
                null,
                roleAndCategory.category(),
                firstName,
                lastName,
                gender,
                birthDate,
                birthPlace,
                iban,
                taxCodeOverride,
                phone
        );
    }

    private RoleAndCategory parseRoleAndCategory(String rawRole, String rawCategory) {
        if (rawRole == null || rawRole.isBlank()) {
            throw new IllegalArgumentException("Il ruolo/tipologia è obbligatorio");
        }
        String normRole = normalizeToken(rawRole);
        if ("opt".equals(normRole) || "organizzazionepartnerterritoriale".equals(normRole)) {
            return new RoleAndCategory(Role.OPT, null);
        }
        OperatorCategory fromRole = tryParseCategory(normRole);
        if (fromRole != null) {
            return new RoleAndCategory(Role.OPERATORE, fromRole);
        }
        if ("operatore".equals(normRole)) {
            OperatorCategory category = tryParseCategory(normalizeToken(rawCategory));
            if (category == null) {
                throw new IllegalArgumentException(
                        "Categoria operatore mancante o non valida (usare INTERNO_BANCO, ESTERNO_BANCO o ESTERNO_OPT)");
            }
            return new RoleAndCategory(Role.OPERATORE, category);
        }
        throw new IllegalArgumentException(
                "Ruolo non valido '" + rawRole.trim()
                        + "' (usare OPT, INTERNO_BANCO, ESTERNO_BANCO oppure ESTERNO_OPT)");
    }

    private static OperatorCategory tryParseCategory(String normalized) {
        if (normalized == null || normalized.isEmpty()) {
            return null;
        }
        return switch (normalized) {
            case "internobanco", "operatoreinternoalbanco", "operatoreinterno" -> OperatorCategory.INTERNO_BANCO;
            case "esternobanco", "operatoreesternoalbanco" -> OperatorCategory.ESTERNO_BANCO;
            case "esternoopt", "operatoreesternoappartenenteaunaopt", "operatoreesternoopt" ->
                    OperatorCategory.ESTERNO_OPT;
            default -> null;
        };
    }

    private static LocalDate parseBirthDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        String trimmed = rawDate.trim();
        try {
            return LocalDate.parse(trimmed, ITALIAN_DATE);
        } catch (DateTimeParseException ex) {
            try {
                return LocalDate.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException ex2) {
                throw new IllegalArgumentException(
                        "Data di nascita non valida '" + trimmed + "' (usare formato gg/mm/yyyy)");
            }
        }
    }

    private Map<String, String> buildMunicipalityLookup() {
        Map<String, String> lookup = new HashMap<>();
        for (Municipality m : municipalityRepository.findAll()) {
            lookup.put(m.istatCode().toLowerCase(Locale.ROOT), m.istatCode());
            lookup.put(m.name().toLowerCase(Locale.ROOT), m.istatCode());
            int paren = m.name().indexOf('(');
            if (paren > 0) {
                String baseName = m.name().substring(0, paren).trim().toLowerCase(Locale.ROOT);
                lookup.putIfAbsent(baseName, m.istatCode());
            }
        }
        return lookup;
    }

    private static String resolveMunicipalityCode(String rawMunicipality, Map<String, String> lookup) {
        if (rawMunicipality == null || rawMunicipality.isBlank()) {
            return null;
        }
        String key = rawMunicipality.trim().toLowerCase(Locale.ROOT);
        String resolved = lookup.get(key);
        return resolved != null ? resolved : rawMunicipality.trim();
    }

    private static List<String> readNonEmptyLines(byte[] csvBytes) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new ByteArrayInputStream(csvBytes), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    lines.add(line);
                }
            }
        } catch (IOException ex) {
            throw new CsvImportException("Impossibile leggere il file CSV.");
        }
        return lines;
    }

    private static String stripUtf8Bom(String line) {
        if (line != null && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
            return line.substring(1);
        }
        return line;
    }

    private static char detectDelimiter(String headerLine) {
        int semicolons = 0;
        int commas = 0;
        boolean inQuotes = false;
        for (int i = 0; i < headerLine.length(); i++) {
            char c = headerLine.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (c == ';') {
                    semicolons++;
                } else if (c == ',') {
                    commas++;
                }
            }
        }
        return semicolons >= commas ? ';' : ',';
    }

    private static List<String> parseCsvLine(String line, char delimiter) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == delimiter && !inQuotes) {
                fields.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString().trim());
        return fields;
    }

    private static Map<String, Integer> buildHeaderIndex(List<String> rawHeaders) {
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < rawHeaders.size(); i++) {
            String normalized = normalizeToken(rawHeaders.get(i));
            if (!normalized.isEmpty()) {
                index.putIfAbsent(normalized, i);
            }
        }
        return index;
    }

    private static boolean hasAnyColumn(Map<String, Integer> headerIndex, String... aliases) {
        for (String alias : aliases) {
            if (headerIndex.containsKey(alias)) {
                return true;
            }
        }
        return false;
    }

    private static String getValue(List<String> fields, Map<String, Integer> headerIndex, String... aliases) {
        for (String alias : aliases) {
            Integer idx = headerIndex.get(alias);
            if (idx != null && idx < fields.size()) {
                String val = fields.get(idx);
                if (val != null && !val.isBlank()) {
                    return val.trim();
                }
            }
        }
        return null;
    }

    private static String normalizeToken(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String formatErrors(List<String> errors) {
        StringBuilder sb = new StringBuilder("Importazione CSV annullata: ");
        int limit = Math.min(errors.size(), MAX_REPORTED_ERRORS);
        for (int i = 0; i < limit; i++) {
            if (i > 0) {
                sb.append(" | ");
            }
            sb.append(errors.get(i));
        }
        if (errors.size() > MAX_REPORTED_ERRORS) {
            sb.append(" (e altri ").append(errors.size() - MAX_REPORTED_ERRORS).append(" errori)");
        }
        return sb.toString();
    }

    private record RoleAndCategory(Role role, OperatorCategory category) {}
}
