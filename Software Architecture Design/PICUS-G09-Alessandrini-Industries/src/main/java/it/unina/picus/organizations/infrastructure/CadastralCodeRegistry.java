package it.unina.picus.organizations.infrastructure;

import it.unina.picus.organizations.domain.CadastralCodeResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Component
public class CadastralCodeRegistry implements CadastralCodeResolver {

    public record CadastralEntry(String belfioreCode, String label) {}

    private static final String DATASET_PATH = "data/codici-catastali.csv";

    private final Map<String, String> byNormalizedName;
    private final List<CadastralEntry> entries;

    public CadastralCodeRegistry() {
        Map<String, String> map = new LinkedHashMap<>();
        List<CadastralEntry> list = new ArrayList<>();
        ClassPathResource resource = new ClassPathResource(DATASET_PATH);
        if (resource.exists()) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                boolean headerSkipped = false;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                        continue;
                    }
                    if (!headerSkipped) {
                        headerSkipped = true;
                        continue;
                    }
                    String[] parts = trimmed.split(",", 3);
                    if (parts.length < 2) {
                        continue;
                    }
                    String code = parts[0].trim().toUpperCase(Locale.ROOT);
                    String name = parts[1].trim();
                    String province = (parts.length == 3) ? parts[2].trim().toUpperCase(Locale.ROOT) : "";
                    String label = province.isEmpty() ? name : name + " (" + province + ")";

                    list.add(new CadastralEntry(code, label));
                    map.putIfAbsent(normalize(name), code);
                    map.putIfAbsent(normalize(label), code);
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Impossibile caricare i codici catastali da " + DATASET_PATH, ex);
            }
        }
        this.byNormalizedName = Collections.unmodifiableMap(map);
        this.entries = Collections.unmodifiableList(list);
    }

    @Override
    public Optional<String> resolveBelfioreCode(String placeOrCode) {
        if (placeOrCode == null || placeOrCode.isBlank()) {
            return Optional.empty();
        }
        String trimmed = placeOrCode.trim();
        if (trimmed.matches("(?i)^[A-Z][0-9]{3}$")) {
            return Optional.of(trimmed.toUpperCase(Locale.ROOT));
        }
        String direct = byNormalizedName.get(normalize(trimmed));
        if (direct != null) {
            return Optional.of(direct);
        }
        int parenIdx = trimmed.indexOf('(');
        if (parenIdx > 0) {
            String withoutProvince = trimmed.substring(0, parenIdx).trim();
            return Optional.ofNullable(byNormalizedName.get(normalize(withoutProvince)));
        }
        return Optional.empty();
    }

    public List<CadastralEntry> findAll() {
        return entries;
    }

    private static String normalize(String s) {
        return s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
