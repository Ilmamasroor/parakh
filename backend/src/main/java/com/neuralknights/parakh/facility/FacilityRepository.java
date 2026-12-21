package com.neuralknights.parakh.facility;

import com.neuralknights.parakh.facility.FacilityDtos.BenchmarkRateRow;
import com.neuralknights.parakh.facility.FacilityDtos.DoctorDto;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityRow;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityServiceDto;
import com.neuralknights.parakh.facility.FacilityDtos.PriceRange;
import com.neuralknights.parakh.facility.FacilityDtos.ProcedureRow;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Read-only repository for facilities, specialties, services, doctors, and benchmark rates. */
@Repository
public class FacilityRepository {

    private static final int IN_CLAUSE_BATCH_SIZE = 500;

    private final JdbcTemplate db;

    public FacilityRepository(JdbcTemplate db) {
        this.db = db;
    }

    public List<FacilityRow> findFiltered(
            String specialty,
            String category,
            String type,
            Boolean pmjay,
            Boolean emergency,
            Long procedureId,
            String query
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT f.id, f.name, f.type, f.category, f.city, f.address,
                       f.lat, f.lng, f.pmjay_empanelled, f.has_emergency, f.rating, f.source
                FROM facilities f
                WHERE 1=1
                """);
        List<Object> args = new ArrayList<>();

        if (specialty != null) {
            sql.append("""
                     AND EXISTS (
                       SELECT 1 FROM facility_specialties fs
                       JOIN specialties s ON s.id = fs.specialty_id
                       WHERE fs.facility_id = f.id AND UPPER(s.code) = ?
                     )
                    """);
            args.add(specialty);
        }
        if (category != null) {
            sql.append(" AND f.category = ?");
            args.add(category);
        }
        if (type != null) {
            sql.append(" AND f.type = ?");
            args.add(type);
        }
        if (pmjay != null) {
            sql.append(" AND f.pmjay_empanelled = ?");
            args.add(pmjay);
        }
        if (emergency != null) {
            sql.append(" AND f.has_emergency = ?");
            args.add(emergency);
        }
        if (procedureId != null) {
            sql.append("""
                     AND EXISTS (
                       SELECT 1 FROM service_prices sp
                       WHERE sp.facility_id = f.id AND sp.procedure_id = ? AND sp.available = TRUE
                     )
                    """);
            args.add(procedureId);
        }
        if (query != null) {
            String like = "%" + escapeLike(query.toLowerCase(Locale.ROOT)) + "%";
            sql.append("""
                     AND (LOWER(f.name) LIKE ? ESCAPE '\\'
                          OR LOWER(f.city) LIKE ? ESCAPE '\\'
                          OR LOWER(COALESCE(f.address, '')) LIKE ? ESCAPE '\\')
                    """);
            args.add(like);
            args.add(like);
            args.add(like);
        }

        sql.append(" ORDER BY f.id ASC");
        return db.query(sql.toString(), FacilityRepository::mapFacilityRow, args.toArray());
    }

    public Optional<FacilityRow> findById(long id) {
        List<FacilityRow> rows = db.query("""
                SELECT id, name, type, category, city, address,
                       lat, lng, pmjay_empanelled, has_emergency, rating, source
                FROM facilities
                WHERE id = ?
                """, FacilityRepository::mapFacilityRow, id);
        return rows.stream().findFirst();
    }

    public List<FacilityRow> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        String placeholders = ids.stream().map(i -> "?").collect(Collectors.joining(","));
        String sql = """
                SELECT id, name, type, category, city, address,
                       lat, lng, pmjay_empanelled, has_emergency, rating, source
                FROM facilities
                WHERE id IN (%s)
                """.formatted(placeholders);
        return db.query(sql, FacilityRepository::mapFacilityRow, ids.toArray());
    }

    public boolean existsById(long id) {
        Integer count = db.queryForObject("SELECT COUNT(*) FROM facilities WHERE id = ?", Integer.class, id);
        return count != null && count > 0;
    }

    public Map<Long, List<String>> findSpecialtiesByFacilityIds(Collection<Long> facilityIds) {
        if (facilityIds == null || facilityIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, List<String>> map = new HashMap<>();
        List<Long> idList = new ArrayList<>(facilityIds);
        for (int i = 0; i < idList.size(); i += IN_CLAUSE_BATCH_SIZE) {
            List<Long> batch = idList.subList(i, Math.min(i + IN_CLAUSE_BATCH_SIZE, idList.size()));
            String placeholders = batch.stream().map(id -> "?").collect(Collectors.joining(","));
            String sql = """
                    SELECT fs.facility_id, s.code
                    FROM facility_specialties fs
                    JOIN specialties s ON s.id = fs.specialty_id
                    WHERE fs.facility_id IN (%s)
                    ORDER BY s.code ASC
                    """.formatted(placeholders);
            db.query(sql, rs -> {
                long fid = rs.getLong("facility_id");
                map.computeIfAbsent(fid, k -> new ArrayList<>()).add(rs.getString("code"));
            }, batch.toArray());
        }
        return map;
    }

    public List<DoctorDto> findDoctorsByFacilityId(long facilityId, String facilityName, Double distanceKm) {
        return db.query("""
                SELECT d.id, d.name, s.code AS specialty, d.qualification,
                       d.facility_id, d.opd_days, d.opd_time, d.consult_fee_inr,
                       d.languages, d.synthetic
                FROM doctors d
                JOIN specialties s ON s.id = d.specialty_id
                WHERE d.facility_id = ?
                ORDER BY s.code ASC, d.name ASC, d.id ASC
                """, (rs, n) -> new DoctorDto(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("specialty"),
                rs.getString("qualification"),
                rs.getLong("facility_id"),
                facilityName,
                distanceKm,
                rs.getString("opd_days"),
                rs.getString("opd_time"),
                rs.getObject("consult_fee_inr", Long.class),
                rs.getString("languages"),
                rs.getBoolean("synthetic")
        ), facilityId);
    }

    public List<FacilityServiceDto> findServicesByFacilityId(long facilityId, boolean hindi) {
        return db.query("""
                SELECT p.code, p.name_en, p.name_hi, sp.room_category,
                       sp.price_low_inr, sp.price_high_inr, sp.available, sp.synthetic
                FROM service_prices sp
                JOIN procedures p ON p.id = sp.procedure_id
                WHERE sp.facility_id = ?
                ORDER BY p.name_en ASC, sp.room_category ASC
                """, (rs, n) -> {
            String nameEn = rs.getString("name_en");
            String nameHi = rs.getString("name_hi");
            String name = (hindi && nameHi != null && !nameHi.isBlank()) ? nameHi : nameEn;
            return new FacilityServiceDto(
                    rs.getString("code"),
                    name,
                    rs.getString("room_category"),
                    rs.getLong("price_low_inr"),
                    rs.getLong("price_high_inr"),
                    rs.getBoolean("available"),
                    rs.getBoolean("synthetic")
            );
        }, facilityId);
    }

    public Optional<ProcedureRow> findProcedureByCode(String code) {
        List<ProcedureRow> rows = db.query("""
                SELECT p.id, p.code, p.name_en, p.name_hi, p.specialty_id, s.code AS specialty_code,
                       p.type, p.typical_stay_days
                FROM procedures p
                LEFT JOIN specialties s ON s.id = p.specialty_id
                WHERE UPPER(p.code) = UPPER(?)
                """, (rs, n) -> new ProcedureRow(
                rs.getLong("id"),
                rs.getString("code"),
                rs.getString("name_en"),
                rs.getString("name_hi"),
                rs.getObject("specialty_id", Long.class),
                rs.getString("specialty_code"),
                rs.getString("type"),
                rs.getInt("typical_stay_days")
        ), code);
        return rows.stream().findFirst();
    }

    /**
     * Aggregated min(price_low_inr) and max(price_high_inr) per facility for the given procedure.
     * When availableOnly is true, considers only rows where available = TRUE.
     */
    public Map<Long, PriceRange> findPriceRanges(Collection<Long> facilityIds, long procedureId, boolean availableOnly) {
        if (facilityIds == null || facilityIds.isEmpty()) {
            return Collections.emptyMap();
        }
        String availClause = availableOnly ? " AND sp.available = TRUE" : "";
        Map<Long, PriceRange> map = new HashMap<>();
        List<Long> idList = new ArrayList<>(facilityIds);
        for (int i = 0; i < idList.size(); i += IN_CLAUSE_BATCH_SIZE) {
            List<Long> batch = idList.subList(i, Math.min(i + IN_CLAUSE_BATCH_SIZE, idList.size()));
            String placeholders = batch.stream().map(id -> "?").collect(Collectors.joining(","));
            String sql = """
                    SELECT sp.facility_id,
                           MIN(sp.price_low_inr) AS price_low,
                           MAX(sp.price_high_inr) AS price_high,
                           BOOL_OR(sp.available) AS has_available
                    FROM service_prices sp
                    WHERE sp.procedure_id = ? AND sp.facility_id IN (%s)%s
                    GROUP BY sp.facility_id
                    """.formatted(placeholders, availClause);

            List<Object> args = new ArrayList<>();
            args.add(procedureId);
            args.addAll(batch);

            db.query(sql, rs -> {
                map.put(
                        rs.getLong("facility_id"),
                        new PriceRange(rs.getLong("price_low"), rs.getLong("price_high"), rs.getBoolean("has_available"))
                );
            }, args.toArray());
        }
        return map;
    }

    public List<BenchmarkRateRow> findBenchmarkRates(long procedureId) {
        return db.query("""
                SELECT scheme, rate_inr, source_name, source_url, source_year
                FROM benchmark_rates
                WHERE procedure_id = ?
                ORDER BY scheme ASC
                """, (rs, n) -> new BenchmarkRateRow(
                rs.getString("scheme"),
                rs.getLong("rate_inr"),
                rs.getString("source_name"),
                rs.getString("source_url"),
                rs.getObject("source_year", Integer.class)
        ), procedureId);
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static FacilityRow mapFacilityRow(ResultSet rs, int n) throws SQLException {
        return new FacilityRow(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("type"),
                rs.getString("category"),
                rs.getString("city"),
                rs.getString("address"),
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                rs.getBoolean("pmjay_empanelled"),
                rs.getBoolean("has_emergency"),
                rs.getBigDecimal("rating"),
                rs.getString("source")
        );
    }
}
