package com.neuralknights.parakh.admin;

import com.neuralknights.parakh.admin.AdminDtos.ServicePriceRow;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityRow;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Repository for admin-scoped facility and service_prices management. */
@Repository
public class AdminRepository {

    private final JdbcTemplate db;

    public AdminRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<FacilityRow> findFacilityById(long id) {
        List<FacilityRow> rows = db.query("""
                SELECT id, name, type, category, city, address,
                       lat, lng, pmjay_empanelled, has_emergency, rating, source
                FROM facilities
                WHERE id = ?
                """, (rs, n) -> new FacilityRow(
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
        ), id);
        return rows.stream().findFirst();
    }

    public List<String> findFacilitySpecialties(long facilityId) {
        return db.query("""
                SELECT s.code
                FROM facility_specialties fs
                JOIN specialties s ON s.id = fs.specialty_id
                WHERE fs.facility_id = ?
                ORDER BY s.code ASC
                """, (rs, n) -> rs.getString("code"), facilityId);
    }

    public Map<String, Long> findSpecialtyIdsByCodes(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return Map.of();
        }
        String placeholders = codes.stream().map(c -> "?").collect(Collectors.joining(","));
        String sql = "SELECT id, UPPER(code) AS code FROM specialties WHERE UPPER(code) IN (%s)".formatted(placeholders);
        Map<String, Long> map = new HashMap<>();
        db.query(sql, rs -> {
            map.put(rs.getString("code"), rs.getLong("id"));
        }, codes.toArray());
        return map;
    }

    public long countServices(long facilityId) {
        Long count = db.queryForObject(
                "SELECT COUNT(*) FROM service_prices WHERE facility_id = ?", Long.class, facilityId);
        return count == null ? 0L : count;
    }

    public OffsetDateTime findLastPriceUpdate(long facilityId) {
        return db.query(
                "SELECT MAX(updated_at) AS last_updated FROM service_prices WHERE facility_id = ?",
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return toOffsetDateTime(rs, "last_updated");
                },
                facilityId
        );
    }

    public void updateFacility(
            long id,
            String name,
            String type,
            String category,
            String city,
            String address,
            double lat,
            double lng,
            boolean pmjayEmpanelled,
            boolean hasEmergency
    ) {
        db.update("""
                UPDATE facilities
                SET name = ?, type = ?, category = ?, city = ?, address = ?,
                    lat = ?, lng = ?, pmjay_empanelled = ?, has_emergency = ?
                WHERE id = ?
                """,
                name, type, category, city, address, lat, lng, pmjayEmpanelled, hasEmergency, id
        );
    }

    public void replaceFacilitySpecialties(long facilityId, Collection<Long> specialtyIds) {
        db.update("DELETE FROM facility_specialties WHERE facility_id = ?", facilityId);
        for (Long sid : specialtyIds) {
            db.update(
                    "INSERT INTO facility_specialties (facility_id, specialty_id) VALUES (?, ?)",
                    facilityId, sid
            );
        }
    }

    public List<ServicePriceRow> findServicesByFacilityId(long facilityId) {
        return db.query("""
                SELECT sp.id, sp.facility_id, sp.procedure_id, p.code AS procedure_code,
                       p.name_en, p.name_hi, sp.room_category,
                       sp.price_low_inr, sp.price_high_inr, sp.available, sp.synthetic, sp.updated_at
                FROM service_prices sp
                JOIN procedures p ON p.id = sp.procedure_id
                WHERE sp.facility_id = ?
                ORDER BY p.code ASC, sp.room_category ASC
                """, AdminRepository::mapServiceRow, facilityId);
    }

    public Optional<ServicePriceRow> findServiceById(long id) {
        List<ServicePriceRow> rows = db.query("""
                SELECT sp.id, sp.facility_id, sp.procedure_id, p.code AS procedure_code,
                       p.name_en, p.name_hi, sp.room_category,
                       sp.price_low_inr, sp.price_high_inr, sp.available, sp.synthetic, sp.updated_at
                FROM service_prices sp
                JOIN procedures p ON p.id = sp.procedure_id
                WHERE sp.id = ?
                """, AdminRepository::mapServiceRow, id);
        return rows.stream().findFirst();
    }

    public Optional<Long> findProcedureIdByCode(String code) {
        List<Long> ids = db.query(
                "SELECT id FROM procedures WHERE UPPER(code) = UPPER(?)",
                (rs, n) -> rs.getLong("id"),
                code
        );
        return ids.stream().findFirst();
    }

    public boolean existsServiceKey(long facilityId, long procedureId, String roomCategory, Long excludeId) {
        Integer count;
        if (excludeId == null) {
            count = db.queryForObject("""
                    SELECT COUNT(*) FROM service_prices
                    WHERE facility_id = ? AND procedure_id = ? AND room_category = ?
                    """, Integer.class, facilityId, procedureId, roomCategory);
        } else {
            count = db.queryForObject("""
                    SELECT COUNT(*) FROM service_prices
                    WHERE facility_id = ? AND procedure_id = ? AND room_category = ? AND id <> ?
                    """, Integer.class, facilityId, procedureId, roomCategory, excludeId);
        }
        return count != null && count > 0;
    }

    public long insertService(
            long facilityId,
            long procedureId,
            String roomCategory,
            long priceLow,
            long priceHigh,
            boolean available
    ) {
        Long id = db.queryForObject("""
                INSERT INTO service_prices
                    (facility_id, procedure_id, room_category, price_low_inr, price_high_inr, available, synthetic, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, FALSE, now())
                RETURNING id
                """,
                Long.class,
                facilityId, procedureId, roomCategory, priceLow, priceHigh, available
        );
        if (id == null) {
            throw new IllegalStateException("Failed to insert service_prices row");
        }
        return id;
    }

    public int updateService(
            long id,
            long facilityId,
            long procedureId,
            String roomCategory,
            long priceLow,
            long priceHigh,
            boolean available
    ) {
        return db.update("""
                UPDATE service_prices
                SET procedure_id = ?, room_category = ?, price_low_inr = ?, price_high_inr = ?,
                    available = ?, updated_at = now()
                WHERE id = ? AND facility_id = ?
                """,
                procedureId, roomCategory, priceLow, priceHigh, available, id, facilityId
        );
    }

    public int deleteService(long id, long facilityId) {
        return db.update("DELETE FROM service_prices WHERE id = ? AND facility_id = ?", id, facilityId);
    }

    private static ServicePriceRow mapServiceRow(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new ServicePriceRow(
                rs.getLong("id"),
                rs.getLong("facility_id"),
                rs.getLong("procedure_id"),
                rs.getString("procedure_code"),
                rs.getString("name_en"),
                rs.getString("name_hi"),
                rs.getString("room_category"),
                rs.getLong("price_low_inr"),
                rs.getLong("price_high_inr"),
                rs.getBoolean("available"),
                rs.getBoolean("synthetic"),
                toOffsetDateTime(rs, "updated_at")
        );
    }

    private static OffsetDateTime toOffsetDateTime(java.sql.ResultSet rs, String col) throws java.sql.SQLException {
        OffsetDateTime odt = rs.getObject(col, OffsetDateTime.class);
        if (odt != null) {
            return odt;
        }
        Timestamp ts = rs.getTimestamp(col);
        return ts == null ? null : ts.toInstant().atOffset(ZoneOffset.UTC);
    }
}
