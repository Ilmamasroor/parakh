package com.neuralknights.parakh.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neuralknights.parakh.catalog.CatalogDtos.ProcedureDto;
import com.neuralknights.parakh.catalog.CatalogDtos.SpecialtyDto;
import com.neuralknights.parakh.common.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class CatalogServiceTest {

    @Test
    void listsSpecialtiesFromRepositoryAndHandlesEmptyList() {
        CatalogRepository repo = mock(CatalogRepository.class);
        CatalogService service = new CatalogService(repo);

        List<SpecialtyDto> rows = List.of(
                new SpecialtyDto("CARDIO", "Cardiology", "हृदय रोग"),
                new SpecialtyDto("ORTHO", "Orthopedics", "हड्डी रोग")
        );
        when(repo.findAllSpecialties()).thenReturn(rows);
        assertThat(service.listSpecialties()).hasSize(2);

        when(repo.findAllSpecialties()).thenReturn(List.of());
        assertThat(service.listSpecialties()).isEmpty();
    }

    @Test
    void normalizesProcedureFiltersAndRejectsOversizedInputs() {
        CatalogRepository repo = mock(CatalogRepository.class);
        CatalogService service = new CatalogService(repo);

        List<ProcedureDto> expected = List.of(
                new ProcedureDto("KNEE_REPLACEMENT", "Knee replacement", "घुटना प्रत्यारोपण",
                        "ORTHO", "PROCEDURE", 5)
        );
        when(repo.findProcedures("ORTHO", "knee")).thenReturn(expected);

        assertThat(service.listProcedures("  ortho ", "  knee  ")).isEqualTo(expected);

        when(repo.findProcedures(null, null)).thenReturn(expected);
        assertThat(service.listProcedures("  ", "")).hasSize(1);

        assertThatThrownBy(() -> service.listProcedures("A".repeat(41), null))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "specialty");

        assertThatThrownBy(() -> service.listProcedures(null, "q".repeat(101)))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "q");
    }

    @Test
    @SuppressWarnings("unchecked")
    void procedureRepositoryUsesParameterizedEscapedLikeQuery() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        when(db.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        CatalogRepository repo = new CatalogRepository(db);
        repo.findProcedures("ORTHO", "100%_test\\x");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(db).query(sqlCaptor.capture(), any(RowMapper.class), argsCaptor.capture());

        assertThat(sqlCaptor.getValue())
                .contains("UPPER(s.code) = ?")
                .contains("ESCAPE '\\'");
        assertThat(argsCaptor.getValue())
                .containsExactly("ORTHO", "%100\\%\\_test\\\\x%", "%100\\%\\_test\\\\x%", "%100\\%\\_test\\\\x%");
    }
}
