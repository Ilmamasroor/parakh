package com.neuralknights.parakh.facility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.PageResponse;
import com.neuralknights.parakh.facility.FacilityDtos.DoctorDto;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityDetail;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityRow;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityServiceDto;
import com.neuralknights.parakh.facility.FacilityDtos.FacilitySummary;
import com.neuralknights.parakh.facility.FacilityDtos.PriceRange;
import com.neuralknights.parakh.facility.FacilityDtos.ProcedureRow;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class FacilityServiceTest {

    private FacilityRepository repo;
    private FacilityService service;

    private FacilityRow vidisha;
    private FacilityRow bhopalStd;
    private FacilityRow bhopalPrem;

    @BeforeEach
    void setUp() {
        repo = mock(FacilityRepository.class);
        service = new FacilityService(repo);
        vidisha = new FacilityRow(41L, "District Hospital Vidisha", "HOSPITAL", "GOVT", "Vidisha",
                "Station Road", 23.525, 77.808, true, true, new BigDecimal("3.6"), "OSM");
        bhopalStd = new FacilityRow(57L, "Sample Ortho Care", "HOSPITAL", "PRIVATE_STANDARD", "Bhopal",
                "MP Nagar", 23.2599, 77.4126, false, true, new BigDecimal("4.1"), "OSM");
        bhopalPrem = new FacilityRow(63L, "Lake City Hospital", "HOSPITAL", "PRIVATE_PREMIUM", "Bhopal",
                "Arera Colony", 23.24, 77.43, true, true, new BigDecimal("4.4"), "OSM");
    }

    @Test
    void searchFiltersByRadiusAndSortsByDistance() {
        when(repo.findFiltered(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(bhopalStd, bhopalPrem, vidisha));
        when(repo.findSpecialtiesByFacilityIds(any()))
                .thenReturn(Map.of(41L, List.of("ORTHO"), 57L, List.of("ORTHO"), 63L, List.of("ORTHO")));

        PageResponse<FacilitySummary> res = service.search(
                23.52, 77.81, 10.0, "ortho", null, null, null, null, null, null, null, null, 0, 20);

        assertThat(res.total()).isEqualTo(1);
        assertThat(res.items().get(0).id()).isEqualTo(41L);
        assertThat(res.items().get(0).distanceKm()).isLessThan(2.0);
        assertThat(res.items().get(0).pmjaySynthetic()).isTrue();
    }

    @Test
    void searchFiltersByProcedureMaxCostAndSortsByPrice() {
        ProcedureRow knee = new ProcedureRow(1L, "KNEE_REPLACEMENT", "Knee replacement", "घुटना प्रत्यारोपण",
                2L, "ORTHO", "PROCEDURE", 5);
        when(repo.findProcedureByCode("KNEE_REPLACEMENT")).thenReturn(Optional.of(knee));
        when(repo.findFiltered(any(), any(), any(), any(), any(), anyLong(), any()))
                .thenReturn(List.of(vidisha, bhopalStd, bhopalPrem));
        when(repo.findSpecialtiesByFacilityIds(any()))
                .thenReturn(Map.of(41L, List.of("ORTHO"), 57L, List.of("ORTHO"), 63L, List.of("ORTHO")));
        when(repo.findPriceRanges(any(), anyLong(), anyBoolean()))
                .thenReturn(Map.of(
                        41L, new PriceRange(60000, 90000, true),
                        57L, new PriceRange(150000, 190000, true),
                        63L, new PriceRange(220000, 260000, true)
                ));

        PageResponse<FacilitySummary> res = service.search(
                null, null, null, null, null, null, null, null, "knee_replacement", 180000L, null, "price", 0, 20);

        assertThat(res.total()).isEqualTo(2);
        assertThat(res.items()).extracting(FacilitySummary::id).containsExactly(41L, 57L);
        assertThat(res.items().get(0).priceLow()).isEqualTo(60000L);
        assertThat(res.items().get(0).priceHigh()).isEqualTo(90000L);
    }

    @Test
    void searchSortsByRatingDescendingAndPaginates() {
        when(repo.findFiltered(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(vidisha, bhopalStd, bhopalPrem));
        when(repo.findSpecialtiesByFacilityIds(any())).thenReturn(Map.of());

        PageResponse<FacilitySummary> res = service.search(
                null, null, null, null, null, null, null, null, null, null, null, "rating", 0, 2);

        assertThat(res.total()).isEqualTo(3);
        assertThat(res.items()).extracting(FacilitySummary::id).containsExactly(63L, 57L);
    }

    @Test
    void searchRejectsInvalidParameters() {
        assertThatThrownBy(() -> service.search(23.5, null, null, null, null, null, null, null, null, null, null, null, 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "lng");

        assertThatThrownBy(() -> service.search(null, null, 20.0, null, null, null, null, null, null, null, null, null, 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "radiusKm");

        assertThatThrownBy(() -> service.search(null, null, null, null, "INVALID", null, null, null, null, null, null, null, 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "category");

        assertThatThrownBy(() -> service.search(null, null, null, null, null, null, null, null, null, 50000L, null, null, 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "procedureCode");

        assertThatThrownBy(() -> service.search(null, null, null, null, null, null, null, null, null, null, null, "distance", 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "sort");

        assertThatThrownBy(() -> service.search(null, null, null, null, null, null, null, null, null, null, null, null, 0, 500))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "size");

        assertThatThrownBy(() -> service.search(null, null, null, null, null, null, null, null, null, null, null, null, -1, 20))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "page");

        assertThatThrownBy(() -> service.search(null, null, null, null, null, null, null, null, null, null, null, null, 0, 0))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "size");

        assertThatThrownBy(() -> service.search(null, null, null, null, null, null, null, null, null, null, "x".repeat(101), null, 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "q");

        assertThatThrownBy(() -> service.search(null, null, null, "S".repeat(41), null, null, null, null, null, null, null, null, 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "specialty");
    }

    @Test
    void searchHandlesEmptyResultsAndLargePageNumbersWithoutIntegerOverflow() {
        when(repo.findFiltered(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());
        PageResponse<FacilitySummary> empty = service.search(
                null, null, null, null, null, null, null, null, null, null, null, "name", 0, 20);
        assertThat(empty.items()).isEmpty();
        assertThat(empty.total()).isZero();

        when(repo.findFiltered(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(vidisha, bhopalStd, bhopalPrem));
        when(repo.findSpecialtiesByFacilityIds(any())).thenReturn(Map.of());

        PageResponse<FacilitySummary> overflowCase = service.search(
                null, null, null, null, null, null, null, null, null, null, null, "name", 21474837, 100);
        assertThat(overflowCase.items()).isEmpty();
        assertThat(overflowCase.total()).isEqualTo(3);

        PageResponse<FacilitySummary> maxPageCase = service.search(
                null, null, null, null, null, null, null, null, null, null, null, "name", Integer.MAX_VALUE, 100);
        assertThat(maxPageCase.items()).isEmpty();
        assertThat(maxPageCase.total()).isEqualTo(3);
    }

    @Test
    @SuppressWarnings("unchecked")
    void repositoryEscapesLikeWildcardsInFacilitySearch() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        when(db.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        FacilityRepository realRepo = new FacilityRepository(db);
        realRepo.findFiltered(null, null, null, null, null, null, "100%_care\\test");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(db).query(sqlCaptor.capture(), any(RowMapper.class), argsCaptor.capture());

        assertThat(sqlCaptor.getValue()).contains("ESCAPE '\\'");
        assertThat(argsCaptor.getValue())
                .containsExactly("%100\\%\\_care\\\\test%", "%100\\%\\_care\\\\test%", "%100\\%\\_care\\\\test%");
    }

    @Test
    void getByIdReturnsDetailWithDoctorsAndNullPhone() {
        when(repo.findById(41L)).thenReturn(Optional.of(vidisha));
        when(repo.findSpecialtiesByFacilityIds(List.of(41L))).thenReturn(Map.of(41L, List.of("ORTHO", "GENMED")));
        when(repo.findDoctorsByFacilityId(anyLong(), any(), any())).thenReturn(List.of(
                new DoctorDto(5L, "Dr. A. Sharma", "ORTHO", "MS Ortho", 41L,
                        "District Hospital Vidisha", 1.2, "Mon,Wed,Fri", "10:00-14:00", 300L, "Hindi, English", true)
        ));

        FacilityDetail detail = service.getById(41L, 23.52, 77.81);
        assertThat(detail.id()).isEqualTo(41L);
        assertThat(detail.phone()).isNull();
        assertThat(detail.address()).isEqualTo("Station Road");
        assertThat(detail.doctors()).hasSize(1);
    }

    @Test
    void getByIdAndServicesHandleMissingOrInvalidIds() {
        assertThatThrownBy(() -> service.getById(0L, null, null))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        when(repo.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getById(999L, null, null))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.NOT_FOUND);

        when(repo.existsById(999L)).thenReturn(false);
        assertThatThrownBy(() -> service.getServices(999L, "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.NOT_FOUND);

        when(repo.existsById(41L)).thenReturn(true);
        when(repo.findServicesByFacilityId(41L, true)).thenReturn(List.of(
                new FacilityServiceDto("MRI_KNEE", "घुटने का एमआरआई", "NA", 6500, 8000, true, true)
        ));
        assertThat(service.getServices(41L, "hi")).hasSize(1);
    }
}
