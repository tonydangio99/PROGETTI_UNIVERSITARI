package it.unina.picus;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * ADR-003: {@code api} è l'unica parte di un modulo che gli altri moduli possono usare.
 * Questo test rende automatica la verifica dei confini tra moduli: nessuna classe di un
 * modulo può dipendere dai package interni (web/application/domain/infrastructure) di
 * un altro modulo, e {@code shared} non può dipendere da nessun modulo.
 *
 * <p>Fuori perimetro, di proposito: le classi della root {@code it.unina.picus}
 * (avvio dell'applicazione e bootstrap dei dati demo), che compongono i moduli
 * dall'esterno invece di appartenere a uno di essi.
 */
class ModuleBoundaryTest {

    private static final List<String> MODULES = List.of(
            "audit", "catalog", "communications", "files", "identity",
            "mail", "organizations", "reporting", "requests");

    private static final String[] INTERNAL_LAYERS = {"web", "application", "domain", "infrastructure"};

    // Solo classi di produzione: i test possono attraversare i moduli liberamente.
    private final JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("it.unina.picus");

    @Test
    void modulesOnlyDependOnOtherModulesApi() {
        for (String module : MODULES) {
            for (String other : MODULES) {
                if (module.equals(other)) {
                    continue;
                }
                noClasses()
                        .that().resideInAPackage("it.unina.picus." + module + "..")
                        .should().dependOnClassesThat().resideInAnyPackage(internalPackagesOf(other))
                        .because("ADR-003: " + module + " may use only it.unina.picus." + other + ".api")
                        .check(classes);
            }
        }
    }

    @Test
    void sharedDependsOnNoModule() {
        String[] modulePackages = MODULES.stream()
                .map(m -> "it.unina.picus." + m + "..")
                .toArray(String[]::new);
        noClasses()
                .that().resideInAPackage("it.unina.picus.shared..")
                .should().dependOnClassesThat().resideInAnyPackage(modulePackages)
                .because("ADR-003: shared contains only technical code and depends on no module")
                .check(classes);
    }

    private static String[] internalPackagesOf(String module) {
        String[] packages = new String[INTERNAL_LAYERS.length];
        for (int i = 0; i < INTERNAL_LAYERS.length; i++) {
            packages[i] = "it.unina.picus." + module + "." + INTERNAL_LAYERS[i] + "..";
        }
        return packages;
    }
}
