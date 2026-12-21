package com.neuralknights.parakh.doctor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neuralknights.parakh.common.GeoUtils;
import java.sql.ResultSet;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

class DoctorRepositoryTest {

    @Test
    @SuppressWarnings("unchecked")
    void normalizesSpecialtyUsingLocaleRootAndBindsFacilityId() {
        Locale previous = Locale.getDefault();
        try {
            // Turkish locale catches missing Locale.ROOT on 'i' -> 'İ'
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
            when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(RowMapper.class)))
                    .thenReturn(List.of());

            DoctorRepository repo = new DoctorRepository(jdbc);
            repo.findDoctors("  diag  ", 41L, null, null);

            ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<MapSqlParameterSource> paramsCaptor = ArgumentCaptor.forClass(MapSqlParameterSource.class);
            verify(jdbc).query(sqlCaptor.capture(), paramsCaptor.capture(), any(RowMapper.class));

            assertThat(sqlCaptor.getValue())
                    .contains("UPPER(s.code) = UPPER(:specialty)")
                    .contains("d.facility_id = :facilityId");
            assertThat(paramsCaptor.getValue().getValue("specialty")).isEqualTo("DIAG");
            assertThat(paramsCaptor.getValue().getValue("facilityId")).isEqualTo(41L);
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void computesDistancesViaGeoUtilsAndSortsNearestFirst() throws Exception {
        NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);

        ResultSet rsFar = mockDoctorRow(10L, "Dr. Far", "ORTHO", 57L, "Bhopal Ortho", 23.2599, 77.4126);
        ResultSet rsNear = mockDoctorRow(20L, "Dr. Near", "ORTHO", 41L, "Vidisha DH", 23.525, 77.808);

        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(RowMapper.class)))
                .thenAnswer(inv -> {
                    RowMapper<DoctorResponse> mapper = inv.getArgument(2);
                    return new java.util.ArrayList<>(List.of(
                            mapper.mapRow(rsFar, 0),
                            mapper.mapRow(rsNear, 1)
                    ));
                });

        DoctorRepository repo = new DoctorRepository(jdbc);
        List<DoctorResponse> results = repo.findDoctors("ORTHO", null, 23.52, 77.81);

        assertThat(results).extracting(DoctorResponse::id).containsExactly(20L, 10L);
        assertThat(results.get(0).distanceKm())
                .isEqualTo(GeoUtils.distanceKm(23.52, 77.81, 23.525, 77.808));
        assertThat(results.get(1).distanceKm())
                .isEqualTo(GeoUtils.distanceKm(23.52, 77.81, 23.2599, 77.4126));
    }

    @Test
    @SuppressWarnings("unchecked")
    void omitsDistanceWhenCoordinatesNotProvided() throws Exception {
        NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
        ResultSet rs = mockDoctorRow(20L, "Dr. Near", "ORTHO", 41L, "Vidisha DH", 23.525, 77.808);

        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(RowMapper.class)))
                .thenAnswer(inv -> {
                    RowMapper<DoctorResponse> mapper = inv.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });

        DoctorRepository repo = new DoctorRepository(jdbc);
        List<DoctorResponse> results = repo.findDoctors(null, null, null, null);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).distanceKm()).isNull();
    }

    private static ResultSet mockDoctorRow(
            long id, String name, String specialty, long facilityId, String facilityName, double lat, double lng)
            throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id")).thenReturn(id);
        when(rs.getString("name")).thenReturn(name);
        when(rs.getString("specialty")).thenReturn(specialty);
        when(rs.getString("qualification")).thenReturn("MS Ortho");
        when(rs.getLong("facility_id")).thenReturn(facilityId);
        when(rs.getString("facility_name")).thenReturn(facilityName);
        when(rs.getDouble("facility_lat")).thenReturn(lat);
        when(rs.getDouble("facility_lng")).thenReturn(lng);
        when(rs.getString("opd_days")).thenReturn("Mon,Wed,Fri");
        when(rs.getString("opd_time")).thenReturn("10:00-14:00");
        when(rs.getObject("consult_fee_inr", Long.class)).thenReturn(300L);
        when(rs.getString("languages")).thenReturn("Hindi,English");
        when(rs.getBoolean("synthetic")).thenReturn(true);
        return rs;
    }
}
