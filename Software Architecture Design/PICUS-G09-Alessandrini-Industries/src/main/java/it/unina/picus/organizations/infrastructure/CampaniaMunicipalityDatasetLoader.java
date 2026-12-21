package it.unina.picus.organizations.infrastructure;

import it.unina.picus.organizations.domain.Municipality;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads the ISTAT Campania municipalities dataset into the {@code municipalities} table at startup
 * only when the table is empty (ADR-019). Works on both H2 (dev/test) and PostgreSQL (prod).
 */
@Component
@Order(1)
public class CampaniaMunicipalityDatasetLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CampaniaMunicipalityDatasetLoader.class);
    static final String DATASET_PATH = "data/municipalities-campania.csv";

    private final MunicipalityRepository municipalityRepository;

    public CampaniaMunicipalityDatasetLoader(MunicipalityRepository municipalityRepository) {
        this.municipalityRepository = municipalityRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        loadIfEmpty();
    }

    @Transactional
    public void loadIfEmpty() {
        if (municipalityRepository.count() > 0) {
            return;
        }
        List<Municipality> parsed = readDataset();
        municipalityRepository.saveAll(parsed);
        log.info("Loaded {} Campania municipalities from {}", parsed.size(), DATASET_PATH);
    }

    List<Municipality> readDataset() {
        ClassPathResource resource = new ClassPathResource(DATASET_PATH);
        List<Municipality> result = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            boolean headerSkipped = false;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                if (!headerSkipped) {
                    headerSkipped = true;
                    continue;
                }
                String[] parts = trimmed.split(",", 4);
                if (parts.length != 4) {
                    throw new IllegalStateException(
                            "Malformed row at line " + lineNumber + " in " + DATASET_PATH + ": " + line);
                }
                String istatCode = parts[0].trim();
                String name = parts[1].trim();
                double latitude = Double.parseDouble(parts[2].trim());
                double longitude = Double.parseDouble(parts[3].trim());
                result.add(new Municipality(istatCode, name, latitude, longitude));
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to load Campania municipalities dataset from " + DATASET_PATH, ex);
        }
        return result;
    }
}
