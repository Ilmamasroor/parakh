package com.neuralknights.parakh.estimate;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class EstimateRepository {

    public record ProcedureRow(long id, String code, String nameEn, String nameHi, String type, int typicalStayDays) {}

    public record FacilityRow(long id, String name, String category, String city, double lat, double lng, boolean pmjay) {}

    public record Range(long low, long mid, long high, int rows) {}

    public record BenchmarkRow(String scheme, long rate, String sourceName, String sourceUrl, Integer sourceYear) {}

    public record EstimateRow(long id, Long userId, long procedureId, Long facilityId, int cityTier, String category,
                              String room, int stayDays, long low, long mid, long high, String confidence,
                              String method, String inputsJson) {}

    private final JdbcTemplate db;

    public EstimateRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<ProcedureRow> procedure(String code) {
        return db.query("SELECT id, code, name_en, name_hi, type, typical_stay_days FROM procedures WHERE code = ?",
                (rs, n) -> new ProcedureRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getInt(6)), code).stream().findFirst();
    }

    public Optional<ProcedureRow> procedure(long id) {
        return db.query("SELECT id, code, name_en, name_hi, type, typical_stay_days FROM procedures WHERE id = ?",
                (rs, n) -> new ProcedureRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getInt(6)), id).stream().findFirst();
    }

    public Optional<FacilityRow> facility(long id) {
        return db.query("SELECT id, name, category, city, lat, lng, pmjay_empanelled FROM facilities WHERE id = ?",
                (rs, n) -> new FacilityRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getDouble(5), rs.getDouble(6), rs.getBoolean(7)), id).stream().findFirst();
    }

    /** This facility's own price for the procedure: the asked room first, then any room. */
    public Optional<Range> facilityPrice(long facilityId, long procedureId, String room) {
        List<Range> rows = db.query("""
                SELECT price_low_inr, price_high_inr FROM service_prices
                WHERE facility_id = ? AND procedure_id = ? AND available
                ORDER BY CASE WHEN room_category = ? THEN 0 WHEN room_category = 'NA' THEN 1 ELSE 2 END
                LIMIT 1""",
                (rs, n) -> {
                    long lo = rs.getLong(1), hi = rs.getLong(2);
                    return new Range(lo, (lo + hi) / 2, hi, 1);
                }, facilityId, procedureId, room);
        return rows.stream().findFirst();
    }

    /** 10th / 50th / 90th percentile across hospitals; category or room may be null for "any". */
    public Optional<Range> marketRange(long procedureId, String category, String room) {
        Range r = db.queryForObject("""
                SELECT percentile_cont(0.1) WITHIN GROUP (ORDER BY s.price_low_inr),
                       percentile_cont(0.5) WITHIN GROUP (ORDER BY (s.price_low_inr + s.price_high_inr) / 2.0),
                       percentile_cont(0.9) WITHIN GROUP (ORDER BY s.price_high_inr),
                       COUNT(*)
                FROM service_prices s JOIN facilities f ON f.id = s.facility_id
                WHERE s.procedure_id = ? AND s.available
                  AND (CAST(? AS VARCHAR) IS NULL OR f.category = ?)
                  AND (CAST(? AS VARCHAR) IS NULL OR s.room_category = ?)""",
                (rs, n) -> new Range(Math.round(rs.getDouble(1)), Math.round(rs.getDouble(2)),
                        Math.round(rs.getDouble(3)), rs.getInt(4)),
                procedureId, category, category, room, room);
        return r == null || r.rows() == 0 ? Optional.empty() : Optional.of(r);
    }

    public List<BenchmarkRow> benchmarks(long procedureId) {
        return db.query("""
                SELECT scheme, rate_inr, source_name, source_url, source_year FROM benchmark_rates
                WHERE procedure_id = ? ORDER BY scheme""",
                (rs, n) -> new BenchmarkRow(rs.getString(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                        rs.getObject(5, Integer.class)), procedureId);
    }

    public long insert(Long userId, long procedureId, Long facilityId, int tier, String category, String room,
                       int stayDays, long low, long mid, long high, String confidence, String method, String inputsJson) {
        var keys = new GeneratedKeyHolder();
        db.update(con -> {
            var ps = con.prepareStatement("""
                    INSERT INTO estimates (user_id, procedure_id, facility_id, city_tier, hospital_category, room_category,
                                           stay_days, low_inr, mid_inr, high_inr, confidence, method, true_cost_inputs)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSONB))""", new String[] {"id"});
            ps.setObject(1, userId);
            ps.setLong(2, procedureId);
            ps.setObject(3, facilityId);
            ps.setInt(4, tier);
            ps.setString(5, category);
            ps.setString(6, room);
            ps.setInt(7, stayDays);
            ps.setLong(8, low);
            ps.setLong(9, mid);
            ps.setLong(10, high);
            ps.setString(11, confidence);
            ps.setString(12, method);
            ps.setString(13, inputsJson);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    public Optional<EstimateRow> find(long id) {
        return db.query("""
                SELECT id, user_id, procedure_id, facility_id, city_tier, hospital_category, room_category, stay_days,
                       low_inr, mid_inr, high_inr, confidence, method, CAST(true_cost_inputs AS TEXT)
                FROM estimates WHERE id = ?""",
                (rs, n) -> new EstimateRow(rs.getLong(1), rs.getObject(2, Long.class), rs.getLong(3),
                        rs.getObject(4, Long.class), rs.getInt(5), rs.getString(6), rs.getString(7), rs.getInt(8),
                        rs.getLong(9), rs.getLong(10), rs.getLong(11), rs.getString(12), rs.getString(13),
                        rs.getString(14)), id).stream().findFirst();
    }

    public void saveTrueCost(long id, long total, String inputsJson) {
        db.update("UPDATE estimates SET true_cost_inr = ?, true_cost_inputs = CAST(? AS JSONB) WHERE id = ?",
                total, inputsJson, id);
    }
}
