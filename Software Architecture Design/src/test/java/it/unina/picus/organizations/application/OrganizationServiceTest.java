package it.unina.picus.organizations.application;

import it.unina.picus.catalog.api.CatalogQueryService;
import it.unina.picus.catalog.api.MeasureDto;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.GeoPointDto;
import it.unina.picus.organizations.api.RecipientDto;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.AvailabilitySlot;
import it.unina.picus.organizations.domain.Municipality;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OrganizationServiceTest {

    private static final UUID PSICOLOGICO = UUID.randomUUID();
    private static final Municipality NAPOLI = new Municipality("063049", "Napoli (NA)", 40.8518, 14.2681);
    private static final Municipality AVERSA = new Municipality("061005", "Aversa (CE)", 40.9730, 14.2063);
    private static final Municipality SALERNO = new Municipality("065116", "Salerno (SA)", 40.6824, 14.7681);

    private final RecipientRepository repository = mock(RecipientRepository.class);
    private final MunicipalityRepository municipalities = mock(MunicipalityRepository.class);
    private final CatalogQueryService catalog = mock(CatalogQueryService.class);
    private final CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
    private final OrganizationService service = new OrganizationService(
            repository, municipalities, catalog, currentUser);

    private final Recipient caritas = new Recipient(UUID.randomUUID(), "OPT Caritas Aversa", RecipientType.OPT,
            "Aversa (CE)", "061005", "aversa@opt.it", "081-5550101", Set.of(PSICOLOGICO), true);
    private final Recipient bianchi = new Recipient(UUID.randomUUID(), "Avv. Laura Bianchi", RecipientType.OPERATORE,
            "Napoli (NA)", "063049", "bianchi@operatore.it", "081-5550404", Set.of(), true);

    @BeforeEach
    void bancoIsLoggedIn() {
        when(currentUser.currentRole()).thenReturn(Role.BANCO);
        when(repository.findAllActive()).thenReturn(List.of(bianchi, caritas));
        when(municipalities.findAll()).thenReturn(List.of(AVERSA, NAPOLI, SALERNO));
        when(municipalities.findByIstatCode("063049")).thenReturn(Optional.of(NAPOLI));
        when(municipalities.findByIstatCode("061005")).thenReturn(Optional.of(AVERSA));
        when(municipalities.findByIstatCode("065116")).thenReturn(Optional.of(SALERNO));
    }

    @Test
    void searchWithoutFiltersListsEveryActiveRecipientWithItsDetails() {
        when(catalog.findByIds(Set.of(PSICOLOGICO))).thenReturn(List.of(
                new MeasureDto(PSICOLOGICO, "Sostegno psicologico", "Salute e Benessere", "", true)));

        List<RecipientView> rows = service.search(ErogatoriFilter.empty());

        assertThat(rows).extracting(RecipientView::name)
                .containsExactly("Avv. Laura Bianchi", "OPT Caritas Aversa");
        assertThat(rows.get(1).city()).isEqualTo("Aversa (CE)");
        assertThat(rows.get(1).contactEmail()).isEqualTo("aversa@opt.it");
        assertThat(rows.get(1).offeredMeasureNames()).containsExactly("Sostegno psicologico");
        assertThat(rows.get(1).distanceKm()).isNull();
    }

    @Test
    void searchMatchesTheTextOnNameOrCity() {
        assertThat(service.search(new ErogatoriFilter(null, "napoli", null, null, null, null, null, null)))
                .extracting(RecipientView::name)
                .containsExactly("Avv. Laura Bianchi");
        assertThat(service.search(new ErogatoriFilter(null, "CARITAS", null, null, null, null, null, null)))
                .extracting(RecipientView::name)
                .containsExactly("OPT Caritas Aversa");
    }

    @Test
    void searchByMeasureListsOnlyWhoOffersIt() {
        when(catalog.isActive(PSICOLOGICO)).thenReturn(true);
        when(repository.findActiveByOfferedMeasureId(PSICOLOGICO)).thenReturn(List.of(caritas));

        assertThat(service.search(new ErogatoriFilter(PSICOLOGICO, null, null, null, null, null, null, null)))
                .extracting(RecipientView::name)
                .containsExactly("OPT Caritas Aversa");
    }

    @Test
    void searchByADeactivatedMeasureFindsNobody() {
        when(catalog.isActive(PSICOLOGICO)).thenReturn(false);
        when(repository.findActiveByOfferedMeasureId(PSICOLOGICO)).thenReturn(List.of(caritas));

        assertThat(service.search(new ErogatoriFilter(PSICOLOGICO, null, null, null, null, null, null, null)))
                .isEmpty();
    }

    @Test
    void deactivatedMeasuresAreNotShownAmongTheOfferedOnes() {
        UUID chiusa = UUID.randomUUID();
        Recipient rossi = new Recipient(UUID.randomUUID(), "Dr. Marco Rossi", RecipientType.OPERATORE,
                "Aversa (CE)", "061005", "rossi@operatore.it", null, Set.of(PSICOLOGICO, chiusa), true);
        when(repository.findAllActive()).thenReturn(List.of(rossi));
        when(catalog.findByIds(Set.of(PSICOLOGICO, chiusa))).thenReturn(List.of(
                new MeasureDto(PSICOLOGICO, "Sostegno psicologico", "Salute e Benessere", "", true),
                new MeasureDto(chiusa, "Misura chiusa", "Salute e Benessere", "", false)));

        assertThat(service.search(ErogatoriFilter.empty()).getFirst().offeredMeasureNames())
                .containsExactly("Sostegno psicologico");
    }

    @Test
    void searchIsReservedToTheBanco() {
        when(currentUser.currentRole()).thenReturn(Role.OPT);

        assertThatThrownBy(() -> service.search(ErogatoriFilter.empty()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void searchOrdersByDistanceFromReferenceMunicipalityAndPutsMissingCoordinatesLast() {
        Recipient salernoOpt = new Recipient(UUID.randomUUID(), "OPT Salerno", RecipientType.OPT,
                "Salerno (SA)", "065116", "salerno@opt.it", null, Set.of(PSICOLOGICO), true);
        Recipient noMunicipality = new Recipient(UUID.randomUUID(), "Operatore Senza Comune", RecipientType.OPERATORE,
                "Campania", null, "nocomune@opt.it", null, Set.of(PSICOLOGICO), true);
        Recipient aversaOp = new Recipient(UUID.randomUUID(), "Dr. Aversa", RecipientType.OPERATORE,
                "Aversa (CE)", "061005", "dr@aversa.it", null, Set.of(PSICOLOGICO), true);

        when(repository.findAllActive()).thenReturn(List.of(salernoOpt, noMunicipality, bianchi, caritas, aversaOp));

        List<RecipientView> rows = service.search(
                new ErogatoriFilter(null, null, null, null, null, null, "061005", null));

        // Same municipality (Aversa) first in alphabetical order, then Napoli (~14.4 km), then Salerno (~58 km), then null last
        assertThat(rows).extracting(RecipientView::name)
                .containsExactly(
                        "Dr. Aversa",
                        "OPT Caritas Aversa",
                        "Avv. Laura Bianchi",
                        "OPT Salerno",
                        "Operatore Senza Comune");
        assertThat(rows.get(0).distanceKm()).isZero();
        assertThat(rows.get(1).distanceKm()).isZero();
        assertThat(rows.get(2).distanceKm()).isCloseTo(14.44, offset(0.5));
        assertThat(rows.get(3).distanceKm()).isGreaterThan(50.0);
        assertThat(rows.get(4).distanceKm()).isNull();
    }

    @Test
    void searchExcludesRecipientsBeyondRadiusOrWithoutMunicipalityCode() {
        Recipient salernoOpt = new Recipient(UUID.randomUUID(), "OPT Salerno", RecipientType.OPT,
                "Salerno (SA)", "065116", "salerno@opt.it", null, Set.of(PSICOLOGICO), true);
        Recipient noMunicipality = new Recipient(UUID.randomUUID(), "Operatore Senza Comune", RecipientType.OPERATORE,
                "Campania", null, "nocomune@opt.it", null, Set.of(PSICOLOGICO), true);

        when(repository.findAllActive()).thenReturn(List.of(salernoOpt, noMunicipality, bianchi, caritas));

        List<RecipientView> within20KmFromNapoli = service.search(
                new ErogatoriFilter(null, null, null, null, null, null, "063049", 20.0));

        assertThat(within20KmFromNapoli).extracting(RecipientView::name)
                .containsExactly("Avv. Laura Bianchi", "OPT Caritas Aversa");
    }

    @Test
    void searchCombinesMeasureAvailabilityAndTerritorialRadiusInAnd() {
        when(catalog.isActive(PSICOLOGICO)).thenReturn(true);

        AvailabilitySlot freeSlot = AvailabilitySlot.create(
                PSICOLOGICO, LocalDate.now().plusDays(1), LocalTime.of(9, 0), LocalTime.of(11, 0));

        Recipient aversaAvailable = new Recipient(UUID.randomUUID(), "OPT Caritas Disponibile", RecipientType.OPT,
                "Aversa (CE)", "061005", "aversa@opt.it", null, Set.of(PSICOLOGICO), Set.of(freeSlot), true);
        Recipient aversaUnavailable = new Recipient(UUID.randomUUID(), "OPT Caritas Senza Slot", RecipientType.OPT,
                "Aversa (CE)", "061005", "noslot@opt.it", null, Set.of(PSICOLOGICO), Set.of(), true);
        Recipient salernoAvailable = new Recipient(UUID.randomUUID(), "OPT Salerno Disponibile", RecipientType.OPT,
                "Salerno (SA)", "065116", "salerno@opt.it", null, Set.of(PSICOLOGICO), Set.of(freeSlot), true);

        when(repository.findActiveByOfferedMeasureId(PSICOLOGICO))
                .thenReturn(List.of(salernoAvailable, aversaUnavailable, aversaAvailable));

        List<RecipientView> result = service.search(
                new ErogatoriFilter(PSICOLOGICO, null, null, null, null, Boolean.TRUE, "063049", 25.0));

        assertThat(result).extracting(RecipientView::name)
                .containsExactly("OPT Caritas Disponibile");
        assertThat(result.getFirst().distanceKm()).isCloseTo(14.44, offset(0.5));
    }

    @Test
    void searchRejectsNegativeRadiusUnknownMunicipalityOrRadiusWithoutReference() {
        assertThatThrownBy(() -> service.search(
                new ErogatoriFilter(null, null, null, null, null, null, "063049", -1.0)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> service.search(
                new ErogatoriFilter(null, null, null, null, null, null, null, 10.0)))
                .isInstanceOf(IllegalArgumentException.class);

        when(municipalities.findByIstatCode("999999")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.search(
                new ErogatoriFilter(null, null, null, null, null, null, "999999", 10.0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void searchComputesDistanceByCityNameFallbackWhenMunicipalityCodeIsMissing() {
        Recipient legacyAversa = new Recipient(UUID.randomUUID(), "OPT Legacy Aversa", RecipientType.OPT,
                "Aversa (CE)", null, "legacy@aversa.it", null, Set.of(PSICOLOGICO), true);
        Recipient unknownCity = new Recipient(UUID.randomUUID(), "OPT Località Ignota", RecipientType.OPT,
                "Località Sconosciuta", null, "ignota@opt.it", null, Set.of(PSICOLOGICO), true);

        when(repository.findAllActive()).thenReturn(List.of(unknownCity, legacyAversa));

        List<RecipientView> rows = service.search(
                new ErogatoriFilter(null, null, null, null, null, null, "061005", null));

        assertThat(rows).extracting(RecipientView::name)
                .containsExactly("OPT Legacy Aversa", "OPT Località Ignota");
        assertThat(rows.get(0).distanceKm()).isZero();
        assertThat(rows.get(1).distanceKm()).isNull();
    }

    @Test
    void findByUserIdReturnsTheRecipientWithTheSameId() {
        when(repository.findById(caritas.getId())).thenReturn(Optional.of(caritas));

        assertThat(service.findByUserId(caritas.getId()))
                .contains(new RecipientDto(caritas.getId(), "OPT Caritas Aversa", RecipientType.OPT));
    }

    @Test
    void findByUserIdIgnoresAnInactiveRecipient() {
        Recipient inactive = new Recipient(UUID.randomUUID(), "Chiusa", RecipientType.OPT,
                "Caserta (CE)", "chiusa@opt.it", null, Set.of(), false);
        when(repository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        assertThat(service.findByUserId(inactive.getId())).isEmpty();
    }

    @Test
    void findDistancesFromRequesterComputesDistancesByMunicipalityCodeAndCityFallback() {
        Recipient requester = new Recipient(UUID.randomUUID(), "OPT Richiedente Aversa", RecipientType.OPT,
                "Aversa (CE)", "061005", "req@aversa.it", null, Set.of(PSICOLOGICO), true);
        Recipient sameCityByFallback = new Recipient(UUID.randomUUID(), "OPT Aversa Legacy", RecipientType.OPT,
                "Aversa (CE)", null, "leg@aversa.it", null, Set.of(PSICOLOGICO), true);
        Recipient napoliOp = new Recipient(UUID.randomUUID(), "Op Napoli", RecipientType.OPERATORE,
                "Napoli (NA)", "063049", "op@napoli.it", null, Set.of(PSICOLOGICO), true);
        Recipient unknownCityOp = new Recipient(UUID.randomUUID(), "Op Ignoto", RecipientType.OPERATORE,
                "Località Sconosciuta", null, "op@ignoto.it", null, Set.of(PSICOLOGICO), true);

        when(repository.findById(requester.getId())).thenReturn(Optional.of(requester));
        when(repository.findById(sameCityByFallback.getId())).thenReturn(Optional.of(sameCityByFallback));
        when(repository.findById(napoliOp.getId())).thenReturn(Optional.of(napoliOp));
        when(repository.findById(unknownCityOp.getId())).thenReturn(Optional.of(unknownCityOp));

        Map<UUID, Double> distances = service.findDistancesFromRequester(
                requester.getId(),
                Set.of(sameCityByFallback.getId(), napoliOp.getId(), unknownCityOp.getId()));

        assertThat(distances).containsOnlyKeys(sameCityByFallback.getId(), napoliOp.getId());
        assertThat(distances.get(sameCityByFallback.getId())).isZero();
        assertThat(distances.get(napoliOp.getId())).isCloseTo(14.45, offset(0.2));
    }

    @Test
    void findDistancesFromRequesterReturnsEmptyWhenRequesterHasNoResolvableMunicipality() {
        Recipient unknownRequester = new Recipient(UUID.randomUUID(), "OPT Ignota", RecipientType.OPT,
                "Località Ignota", null, "req@ignota.it", null, Set.of(PSICOLOGICO), true);
        when(repository.findById(unknownRequester.getId())).thenReturn(Optional.of(unknownRequester));

        assertThat(service.findDistancesFromRequester(unknownRequester.getId(), Set.of(bianchi.getId())))
                .isEmpty();
    }

    @Test
    void findCoordinatesByIdsReturnsMunicipalityCentroidByCodeOrCityFallback() {
        Recipient byCode = new Recipient(UUID.randomUUID(), "Op Napoli", RecipientType.OPERATORE,
                "Napoli (NA)", "063049", "op@napoli.it", null, Set.of(PSICOLOGICO), true);
        Recipient byCity = new Recipient(UUID.randomUUID(), "OPT Aversa Legacy", RecipientType.OPT,
                "Aversa (CE)", null, "leg@aversa.it", null, Set.of(PSICOLOGICO), true);
        Recipient unknown = new Recipient(UUID.randomUUID(), "Op Ignoto", RecipientType.OPERATORE,
                "Località Sconosciuta", null, "op@ignoto.it", null, Set.of(PSICOLOGICO), true);
        when(repository.findById(byCode.getId())).thenReturn(Optional.of(byCode));
        when(repository.findById(byCity.getId())).thenReturn(Optional.of(byCity));
        when(repository.findById(unknown.getId())).thenReturn(Optional.of(unknown));

        Map<UUID, GeoPointDto> coordinates = service.findCoordinatesByIds(
                Set.of(byCode.getId(), byCity.getId(), unknown.getId()));

        assertThat(coordinates).containsOnly(
                Map.entry(byCode.getId(), new GeoPointDto(NAPOLI.latitude(), NAPOLI.longitude())),
                Map.entry(byCity.getId(), new GeoPointDto(AVERSA.latitude(), AVERSA.longitude())));
    }
}