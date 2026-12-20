package com.neuralknights.parakh.seed;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Fills the catalog tables from /data CSVs at startup.
 * - A table that already has rows is skipped (safe to restart).
 * - A missing or header-only CSV is skipped (works before Zuha's files are in).
 * - A bad row is logged and skipped; it never stops the app.
 * - Unknown codes (specialty, procedure, facility) fail that row with a clear message instead of
 *   inserting NULL or silently dropping a link.
 * To reload a table, see data/README.md ("Reloading a table"). Never use TRUNCATE ... CASCADE:
 * it also empties every table that references this one (users, estimates, plans, ...).
 */
@Component
@Order(1)
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    private static final int MAX_ERRORS_SHOWN = 5;

    private final JdbcTemplate db;
    private final Path dataDir;

    public DataSeeder(JdbcTemplate db, @Value("${app.data-dir}") String dataDir) {
        this.db = db;
        this.dataDir = Path.of(dataDir).toAbsolutePath().normalize();
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        log.info("Seeding from {}", dataDir);
        seed("specialties", "specialties.csv", this::insertSpecialty);
        seed("procedures", "procedures.csv", this::insertProcedure);
        seed("facilities", "facilities.csv", this::insertFacility);
        resetSequence("facilities");
        seed("benchmark_rates", "benchmark_rates.csv", this::insertBenchmark);
        seed("service_prices", "service_prices.csv", this::insertServicePrice);
        seed("doctors", "doctors.csv", this::insertDoctor);
        resetSequence("doctors");
        // seed_reviews.csv needs estimates first; it is loaded by the reviews module (Zuha), not here.
    }

    @FunctionalInterface
    interface RowInserter { void insert(Map<String, String> row); }

    private void seed(String table, String file, RowInserter inserter) throws Exception {
        Integer existing = db.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        if (existing != null && existing > 0) {
            log.info("  {}: {} rows already, skipped", table, existing);
            return;
        }
        List<Map<String, String>> rows = Csv.read(dataDir.resolve(file));
        if (rows.isEmpty()) {
            log.info("  {}: {} empty or missing, skipped", table, file);
            return;
        }
        int ok = 0;
        int failed = 0;
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            try {
                inserter.insert(rows.get(i));
                ok++;
            } catch (Exception e) {
                failed++;
                if (shown.size() < MAX_ERRORS_SHOWN) shown.add("line " + (i + 2) + ": " + rootMessage(e));
            }
        }
        if (failed == 0) {
            log.info("  {}: loaded {} of {} rows from {}", table, ok, rows.size(), file);
        } else {
            log.warn("  {}: loaded {} of {} rows from {} ({} failed)", table, ok, rows.size(), file, failed);
            shown.forEach(err -> log.warn("    {} {}", file, err));
            if (failed > shown.size()) log.warn("    {} more errors not shown", failed - shown.size());
        }
    }

    // ---- one method per table; column names = CSV headers in /data ----

    private void insertSpecialty(Map<String, String> r) {
        db.update("INSERT INTO specialties (code, name_en, name_hi) VALUES (?, ?, ?)",
                req(r, "code"), req(r, "name_en"), req(r, "name_hi"));
    }

    private void insertProcedure(Map<String, String> r) {
        long specialtyId = specialtyId(req(r, "specialty"));
        db.update("""
                INSERT INTO procedures (code, name_en, name_hi, specialty_id, type, typical_stay_days)
                VALUES (?, ?, ?, ?, ?, ?)""",
                req(r, "code"), req(r, "name_en"), req(r, "name_hi"), specialtyId,
                upper(req(r, "type")), intOr(r.get("typical_stay_days"), 0));
    }

    private void insertFacility(Map<String, String> r) {
        long id = Long.parseLong(req(r, "id"));
        db.update("""
                INSERT INTO facilities (id, name, type, category, city, address, lat, lng,
                                        pmjay_empanelled, has_emergency, rating, source)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                id, req(r, "name"), upper(req(r, "type")), upper(req(r, "category")), req(r, "city"),
                blankToNull(r.get("address")), Double.parseDouble(req(r, "lat")), Double.parseDouble(req(r, "lng")),
                bool(r.get("pmjayEmpanelled")), bool(r.get("hasEmergency")),
                decimalOrNull(r.get("rating")), orDefault(r.get("source"), "OSM"));
        // specialties column: codes separated by ; or |   e.g. "ORTHO;GENMED"
        // Unknown codes are reported (never dropped silently); the facility itself is still loaded.
        String specs = r.getOrDefault("specialties", "");
        List<String> unknown = new ArrayList<>();
        for (String raw : specs.split("[;|]")) {
            String code = raw.trim().toUpperCase();
            if (code.isEmpty()) continue;
            Long specialtyId = findId("specialties", "code", code);
            if (specialtyId == null) {
                unknown.add(code);
                continue;
            }
            int inserted = db.update("""
                    INSERT INTO facility_specialties (facility_id, specialty_id) VALUES (?, ?)
                    ON CONFLICT (facility_id, specialty_id) DO NOTHING""", id, specialtyId);
            if (inserted == 0) log.debug("    facility {}: specialty {} listed twice", id, code);
        }
        if (!unknown.isEmpty()) {
            log.warn("    facility {}: unknown specialty code(s) {} not linked; use codes from specialties.csv", id, unknown);
        }
    }

    private void insertBenchmark(Map<String, String> r) {
        db.update("""
                INSERT INTO benchmark_rates (procedure_id, scheme, rate_inr, source_name, source_url, source_year)
                VALUES (?, ?, ?, ?, ?, ?)""",
                procedureId(req(r, "procedure_code")), upper(req(r, "scheme")), Long.parseLong(req(r, "rate_inr")),
                req(r, "source_name"), blankToNull(r.get("source_url")), intOrNull(r.get("source_year")));
    }

    private void insertServicePrice(Map<String, String> r) {
        db.update("""
                INSERT INTO service_prices (facility_id, procedure_id, room_category, price_low_inr, price_high_inr,
                                            available, synthetic)
                VALUES (?, ?, ?, ?, ?, ?, ?)""",
                facilityId(req(r, "facility_id")), procedureId(req(r, "procedure_code")),
                upper(orDefault(r.get("room_category"), "NA")),
                Long.parseLong(req(r, "price_low_inr")), Long.parseLong(req(r, "price_high_inr")),
                boolOr(r.get("available"), true), boolOr(r.get("synthetic"), true));
    }

    private void insertDoctor(Map<String, String> r) {
        db.update("""
                INSERT INTO doctors (id, facility_id, name, specialty_id, qualification, opd_days, opd_time,
                                     consult_fee_inr, languages, synthetic)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                Long.parseLong(req(r, "id")), facilityId(req(r, "facility_id")), req(r, "name"),
                specialtyId(req(r, "specialty")), blankToNull(r.get("qualification")), blankToNull(r.get("opd_days")),
                blankToNull(r.get("opd_time")), longOrNull(r.get("consult_fee_inr")),
                blankToNull(r.get("languages")), boolOr(r.get("synthetic"), true));
    }

    // ---- lookups: an unknown code fails the row with a clear message ----

    private long specialtyId(String code) {
        Long id = findId("specialties", "code", code.trim().toUpperCase());
        if (id == null) throw new IllegalArgumentException("unknown specialty code '" + code + "' (see specialties.csv)");
        return id;
    }

    private long procedureId(String code) {
        Long id = findId("procedures", "code", code.trim().toUpperCase());
        if (id == null) throw new IllegalArgumentException("unknown procedure code '" + code + "' (see procedures.csv)");
        return id;
    }

    private long facilityId(String raw) {
        long id;
        try {
            id = Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("facility_id '" + raw + "' is not a number");
        }
        if (findId("facilities", "id", id) == null) throw new IllegalArgumentException("unknown facility_id " + id);
        return id;
    }

    /** Table and column names are constants from this class, never from CSV input. */
    private Long findId(String table, String column, Object value) {
        List<Long> ids = db.queryForList("SELECT id FROM " + table + " WHERE " + column + " = ?", Long.class, value);
        return ids.isEmpty() ? null : ids.get(0);
    }

    // ---- helpers ----

    /** Tables loaded with explicit ids need their id sequence moved past the max id. */
    private void resetSequence(String table) {
        db.queryForObject("SELECT setval(pg_get_serial_sequence(?, 'id'), COALESCE((SELECT MAX(id) FROM "
                + table + "), 0) + 1, false)", Long.class, table);
    }

    private static String req(Map<String, String> r, String col) {
        String v = r.get(col);
        if (v == null || v.isBlank()) throw new IllegalArgumentException("missing " + col);
        return v;
    }

    private static String upper(String v) { return v.trim().toUpperCase().replace(' ', '_'); }
    private static String blankToNull(String v) { return v == null || v.isBlank() ? null : v; }
    private static String orDefault(String v, String d) { return v == null || v.isBlank() ? d : v; }
    private static int intOr(String v, int d) { return v == null || v.isBlank() ? d : Integer.parseInt(v.trim()); }
    private static Integer intOrNull(String v) { return v == null || v.isBlank() ? null : Integer.valueOf(v.trim()); }
    private static Long longOrNull(String v) { return v == null || v.isBlank() ? null : Long.valueOf(v.trim()); }
    private static java.math.BigDecimal decimalOrNull(String v) {
        return v == null || v.isBlank() ? null : new java.math.BigDecimal(v.trim());
    }
    private static boolean bool(String v) { return boolOr(v, false); }
    private static boolean boolOr(String v, boolean d) {
        if (v == null || v.isBlank()) return d;
        String s = v.trim().toLowerCase();
        return s.equals("true") || s.equals("1") || s.equals("yes") || s.equals("y");
    }
    private static String rootMessage(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m.lines().findFirst().orElse(m);
    }
}
