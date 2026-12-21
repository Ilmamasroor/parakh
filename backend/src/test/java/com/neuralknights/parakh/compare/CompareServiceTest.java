package com.neuralknights.parakh.compare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.compare.CompareDtos.CompareRequest;
import com.neuralknights.parakh.compare.CompareDtos.CompareResponse;
import com.neuralknights.parakh.compare.CompareDtos.CompareWeights;
import com.neuralknights.parakh.facility.FacilityDtos.BenchmarkRateRow;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityRow;
import com.neuralknights.parakh.facility.FacilityDtos.PriceRange;
import com.neuralknights.parakh.facility.FacilityDtos.ProcedureRow;
import com.neuralknights.parakh.facility.FacilityRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CompareServiceTest {

    private FacilityRepository facilityRepo;
    private CompareService service;

    private FacilityRow f41;
    private FacilityRow f57;
    private FacilityRow f63;
    private ProcedureRow knee;

    @BeforeEach
    void setUp() {
        facilityRepo = mock(FacilityRepository.class);
        service = new CompareService(facilityRepo);
        f41 = new FacilityRow(41L, "District Hospital Vidisha", "HOSPITAL", "GOVT", "Vidisha",
                null, 23.525, 77.808, true, true, new BigDecimal("3.6"), "OSM");
        f57 = new FacilityRow(57L, "Sample Ortho Care", "HOSPITAL", "PRIVATE_STANDARD", "Bhopal",
                null, 23.2599, 77.4126, false, true, new BigDecimal("4.1"), "OSM");
        f63 = new FacilityRow(63L, "Lake City Hospital", "HOSPITAL", "PRIVATE_PREMIUM", "Bhopal",
                null, 23.24, 77.43, true, true, new BigDecimal("4.4"), "OSM");
        knee = new ProcedureRow(10L, "KNEE_REPLACEMENT", "Knee replacement", "घुटना प्रत्यारोपण",
                2L, "ORTHO", "PROCEDURE", 5);
    }

    @Test
    void comparesAndRanksThreeFacilitiesWithWeightsAndReasons() {
        when(facilityRepo.findProcedureByCode("KNEE_REPLACEMENT")).thenReturn(Optional.of(knee));
        when(facilityRepo.findByIds(List.of(41L, 57L, 63L))).thenReturn(List.of(f41, f57, f63));
        when(facilityRepo.findSpecialtiesByFacilityIds(List.of(41L, 57L, 63L))).thenReturn(Map.of(
                41L, List.of("ORTHO"), 57L, List.of("ORTHO"), 63L, List.of("ORTHO")
        ));
        when(facilityRepo.findPriceRanges(List.of(41L, 57L, 63L), 10L, true)).thenReturn(Map.of(
                41L, new PriceRange(60000, 90000, true),
                57L, new PriceRange(150000, 230000, true),
                63L, new PriceRange(180000, 260000, true)
        ));
        when(facilityRepo.findBenchmarkRates(10L)).thenReturn(List.of(
                new BenchmarkRateRow("PMJAY", 80000, "PM-JAY HBP", null, 2024)
        ));

        CompareRequest req = new CompareRequest(
                List.of(41L, 57L, 63L),
                "KNEE_REPLACEMENT",
                23.52,
                77.81,
                new CompareWeights(0.4, 0.2, 0.15, 0.15, 0.1)
        );
        CompareResponse resp = service.compare(req, "en");

        assertThat(resp.results()).hasSize(3);
        assertThat(resp.results().get(0).rank()).isEqualTo(1);
        assertThat(resp.results().get(0).facilityId()).isEqualTo(41L);
        assertThat(resp.results().get(0).cost().label()).isEqualTo("Indicative estimate");
        assertThat(resp.results().get(0).cost().method()).isEqualTo("STATISTICAL");
        assertThat(resp.results().get(0).reason()).contains("Lowest cost");
    }

    @Test
    void fallsBackToBenchmarkRatesWithLowConfidenceWhenServicePriceMissing() {
        when(facilityRepo.findProcedureByCode("KNEE_REPLACEMENT")).thenReturn(Optional.of(knee));
        when(facilityRepo.findByIds(List.of(41L, 57L))).thenReturn(List.of(f41, f57));
        when(facilityRepo.findSpecialtiesByFacilityIds(any())).thenReturn(Map.of());
        when(facilityRepo.findPriceRanges(any(), anyLong(), anyBoolean())).thenReturn(Map.of());
        when(facilityRepo.findBenchmarkRates(10L)).thenReturn(List.of(
                new BenchmarkRateRow("CGHS", 100000, "CGHS", null, 2024)
        ));

        CompareResponse resp = service.compare(
                new CompareRequest(List.of(41L, 57L), "KNEE_REPLACEMENT", null, null, null), "hi");

        assertThat(resp.results().get(0).cost().confidence()).isEqualTo("LOW");
        assertThat(resp.results().get(0).cost().low()).isEqualTo(75000L);
        assertThat(resp.results().get(0).cost().mid()).isEqualTo(100000L);
        assertThat(resp.results().get(0).cost().high()).isEqualTo(125000L);
        assertThat(resp.results().get(0).cost().label()).isEqualTo("सांकेतिक अनुमान");
    }

    @Test
    void rejectsInvalidFacilityCountDuplicatesAndBadWeights() {
        assertThatThrownBy(() -> service.compare(
                new CompareRequest(List.of(41L), "KNEE_REPLACEMENT", null, null, null), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "facilityIds");

        assertThatThrownBy(() -> service.compare(
                new CompareRequest(List.of(41L, 57L, 63L, 99L), "KNEE_REPLACEMENT", null, null, null), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "facilityIds");

        assertThatThrownBy(() -> service.compare(
                new CompareRequest(List.of(41L, 41L), "KNEE_REPLACEMENT", null, null, null), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "facilityIds");

        assertThatThrownBy(() -> service.compare(
                new CompareRequest(List.of(41L, 57L), "KNEE_REPLACEMENT", null, null,
                        new CompareWeights(0.5, 0.5, 0.5, 0.0, 0.0)), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "weights");
    }

    @Test
    void returnsNotFoundForMissingFacilityOrProcedure() {
        when(facilityRepo.findProcedureByCode("NOPE")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.compare(
                new CompareRequest(List.of(41L, 57L), "NOPE", null, null, null), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.NOT_FOUND);

        when(facilityRepo.findProcedureByCode("KNEE_REPLACEMENT")).thenReturn(Optional.of(knee));
        when(facilityRepo.findByIds(List.of(41L, 999L))).thenReturn(List.of(f41));
        assertThatThrownBy(() -> service.compare(
                new CompareRequest(List.of(41L, 999L), "KNEE_REPLACEMENT", null, null, null), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void matchesMixedCaseSpecialtyCodesConsistently() {
        ProcedureRow mixedProc = new ProcedureRow(10L, "knee_replacement", "Knee replacement", "घुटना प्रत्यारोपण",
                2L, "Ortho", "PROCEDURE", 5);
        when(facilityRepo.findProcedureByCode("KNEE_REPLACEMENT")).thenReturn(Optional.of(mixedProc));
        when(facilityRepo.findByIds(List.of(41L, 57L))).thenReturn(List.of(f41, f57));
        when(facilityRepo.findSpecialtiesByFacilityIds(List.of(41L, 57L))).thenReturn(Map.of(
                41L, List.of("ortho", "genmed"),
                57L, List.of("CARDIO")
        ));
        when(facilityRepo.findPriceRanges(List.of(41L, 57L), 10L, true)).thenReturn(Map.of(
                41L, new PriceRange(100000, 120000, true),
                57L, new PriceRange(100000, 120000, true)
        ));
        when(facilityRepo.findBenchmarkRates(10L)).thenReturn(List.of());

        CompareResponse resp = service.compare(
                new CompareRequest(List.of(41L, 57L), "  knee_replacement  ", null, null,
                        new CompareWeights(0.0, 0.0, 1.0, 0.0, 0.0)), "en");

        assertThat(resp.results().get(0).facilityId()).isEqualTo(41L);
        assertThat(resp.results().get(0).score()).isEqualTo(1.0);
        assertThat(resp.results().get(1).facilityId()).isEqualTo(57L);
        assertThat(resp.results().get(1).score()).isEqualTo(0.0);
    }

    @Test
    void computesMidpointAndMedianWithoutLongOverflow() {
        long highBase = Long.MAX_VALUE - 10;
        when(facilityRepo.findProcedureByCode("KNEE_REPLACEMENT")).thenReturn(Optional.of(knee));
        when(facilityRepo.findByIds(List.of(41L, 57L))).thenReturn(List.of(f41, f57));
        when(facilityRepo.findSpecialtiesByFacilityIds(any())).thenReturn(Map.of());
        when(facilityRepo.findPriceRanges(any(), anyLong(), anyBoolean())).thenReturn(Map.of(
                41L, new PriceRange(highBase, Long.MAX_VALUE, true)
        ));
        when(facilityRepo.findBenchmarkRates(10L)).thenReturn(List.of(
                new BenchmarkRateRow("CGHS", highBase, "CGHS", null, 2024),
                new BenchmarkRateRow("PMJAY", Long.MAX_VALUE, "PM-JAY", null, 2024)
        ));

        CompareResponse resp = service.compare(
                new CompareRequest(List.of(41L, 57L), "KNEE_REPLACEMENT", null, null, null), "en");

        assertThat(resp.results()).allSatisfy(item -> {
            assertThat(item.cost().mid()).isPositive();
            assertThat(item.cost().mid()).isBetween(highBase, Long.MAX_VALUE);
        });
    }

    @Test
    void handlesMissingPricesAndBenchmarksGracefully() {
        when(facilityRepo.findProcedureByCode("KNEE_REPLACEMENT")).thenReturn(Optional.of(knee));
        when(facilityRepo.findByIds(List.of(41L, 57L))).thenReturn(List.of(f41, f57));
        when(facilityRepo.findSpecialtiesByFacilityIds(any())).thenReturn(Map.of());
        when(facilityRepo.findPriceRanges(any(), anyLong(), anyBoolean())).thenReturn(Map.of());
        when(facilityRepo.findBenchmarkRates(10L)).thenReturn(List.of());

        CompareResponse resp = service.compare(
                new CompareRequest(List.of(41L, 57L), "KNEE_REPLACEMENT", null, null, null), "en");

        assertThat(resp.results()).hasSize(2);
        assertThat(resp.results()).allSatisfy(item -> assertThat(item.cost()).isNull());
    }
}
