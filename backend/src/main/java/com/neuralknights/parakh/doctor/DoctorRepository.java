package com.neuralknights.parakh.doctor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DoctorRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public DoctorRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<DoctorResponse> findDoctors(
            String specialty, Long facilityId, Double lat, Double lng) {

        StringBuilder sql = new StringBuilder("""
            SELECT d.id, d.name, s.code AS specialty,
                   d.qualification, d.facility_id, f.name AS facility_name,
                   f.lat AS facility_lat, f.lng AS facility_lng,
                   d.opd_days, d.opd_time, d.consult_fee_inr,
                   d.languages, d.synthetic
            FROM doctors d
            JOIN facilities f ON f.id = d.facility_id
            JOIN specialties s ON s.id = d.specialty_id
            WHERE 1 = 1
            """);

        MapSqlParameterSource params = new MapSqlParameterSource();

        if (specialty != null && !specialty.isBlank()) {
            sql.append(" AND UPPER(s.code) = UPPER(:specialty)");
            params.addValue("specialty", specialty.trim());
        }

        if (facilityId != null) {
            sql.append(" AND d.facility_id = :facilityId");
            params.addValue("facilityId", facilityId);
        }

        sql.append(" ORDER BY d.id");

        List<DoctorResponse> doctors = jdbc.query(
            sql.toString(),
            params,
            (rs, rowNum) -> {
                Double distance = null;

                if (lat != null && lng != null) {
                    distance = calculateDistance(
                        lat, lng,
                        rs.getDouble("facility_lat"),
                        rs.getDouble("facility_lng")
                    );
                }

                return new DoctorResponse(
                    rs.getLong("id"),
                    rs.getString("name"),
                    rs.getString("specialty"),
                    rs.getString("qualification"),
                    rs.getLong("facility_id"),
                    rs.getString("facility_name"),
                    distance,
                    rs.getString("opd_days"),
                    rs.getString("opd_time"),
                    rs.getObject("consult_fee_inr", Long.class),
                    rs.getString("languages"),
                    rs.getBoolean("synthetic")
                );
            }
        );

        if (lat != null && lng != null) {
            doctors.sort(Comparator.comparing(DoctorResponse::distanceKm));
        }

        return doctors;
    }

    private double calculateDistance(
            double lat1, double lng1, double lat2, double lng2) {

        double earthRadius = 6371.0;

        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);

        double distance = 2 * earthRadius
                * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

        return Math.round(distance * 10.0) / 10.0;
    }
}
