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
 * - Idempotent and exact: before loading a table it reads that table's existing keys (one query),
 *   inserts only CSV rows whose key is missing, and counts the rest as already present. A single
 *   missing record is always filled in. Inserts also use ON CONFLICT DO NOTHING as a safety net.
 * - Codes (specialty, procedure, scheme, room, type, category) are normalised with SeedLoader.code()
 *   both when stored and when looked up.
 * - A missing or header-only CSV is skipped.
 * - Rows deliberately marked unavailable (e.g. rate "not found") are counted as skipped, not failed.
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

    private final JdbcTemplate db;
    private final Path dataDir;

    // Lookups cached in memory after each parent table loads: one query per table, not per row.
    private Map<String, Long> specialtyIds = Map.of();
    private Map<String, Long> procedureIds = Map.of();
    private java.util.Set<Long> facilityIds = java.util.Set.of();

    public DataSeeder(JdbcTemplate db, @Value("${app.data-dir}") String dataDir) {
        this.db = db;
        this.dataDir = Path.of(dataDir).toAbsolutePath().normalize();
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        log.info("Seeding from {}", dataDir);
        seed("specialties", "specialties.csv",
                "SELECT code AS k FROM specialties",
                r -> SeedLoader.code(r.get("code")), this::insertSpecialty);
        specialtyIds = codeMap("specialties");
        seed("procedures", "procedures.csv",
                "SELECT code AS k FROM procedures",
                r -> SeedLoader.code(r.get("code")), this::insertProcedure);
        procedureIds = codeMap("procedures");
        seed("facilities", "facilities.csv",
                "SELECT CAST(id AS TEXT) AS k FROM facilities",
                r -> trimOrNull(r.get("id")), this::insertFacility);
        resetSequence("facilities");
        facilityIds = new java.util.HashSet<>(db.queryForList("SELECT id FROM facilities", Long.class));
        linkFacilitySpecialties();
        seed("benchmark_rates", "benchmark_rates.csv",
                "SELECT p.code || '|' || b.scheme AS k FROM benchmark_rates b JOIN procedures p ON p.id = b.procedure_id",
                r -> SeedLoader.code(r.get("procedure_code")) + "|" + scheme(r.get("scheme")), this::insertBenchmark);
        seed("service_prices", "service_prices.csv",
                "SELECT CAST(s.facility_id AS TEXT) || '|' || p.code || '|' || s.room_category AS k "
                        + "FROM service_prices s JOIN procedures p ON p.id = s.procedure_id",
                r -> trimOrNull(r.get("facility_id")) + "|" + SeedLoader.code(r.get("procedure_code")) + "|"
                        + orDefault(SeedLoader.code(r.get("room_category")), "NA"),
                this::insertServicePrice);
        seed("doctors", "doctors.csv",
                "SELECT CAST(id AS TEXT) AS k FROM doctors",
                r -> trimOrNull(r.get("id")), this::insertDoctor);
        resetSequence("doctors");
        // seed_reviews.csv needs estimates first; it is loaded by the reviews module (Zuha), not here.
    }

    private void seed(String table, String file, String existingKeysSql,
                      SeedLoader.KeyOf keyOf, SeedLoader.RowInserter inserter) throws Exception {
        List<Map<String, String>> rows = Csv.read(dataDir.resolve(file));
        if (rows.isEmpty()) {
            log.info("  {}: {} empty or missing, skipped", table, file);
            return;
        }
        java.util.Set<String> existing = new java.util.HashSet<>(db.queryForList(existingKeysSql, String.class));
        SeedLoader.Result r = SeedLoader.load(rows, existing, keyOf, inserter);
        if (r.failed() == 0) {
            log.info("  {}: {} inserted, {} already present, {} skipped as unavailable (CSV {} rows)",
                    table, r.inserted(), r.alreadyPresent(), r.skipped(), r.csvRows());
        } else {
            log.warn("  {}: {} inserted, {} already present, {} skipped as unavailable, {} FAILED (CSV {} rows)",
                    table, r.inserted(), r.alreadyPresent(), r.skipped(), r.failed(), r.csvRows());
            r.errorsShown().forEach(err -> log.warn("    {} {}", file, err));
            if (r.moreErrors() > 0) log.warn("    {} more errors not shown", r.moreErrors());
        }
    }

    // ---- one method per table; column names = CSV headers in /data ----

    private int insertSpecialty(Map<String, String> r) {
        return db.update("INSERT INTO specialties (code, name_en, name_hi) VALUES (?, ?, ?) ON CONFLICT (code) DO NOTHING",
                SeedLoader.code(req(r, "code")), req(r, "name_en"), req(r, "name_hi"));
    }

    private int insertProcedure(Map<String, String> r) {
        long specialtyId = specialtyId(req(r, "specialty"));
        return db.update("""
                INSERT INTO procedures (code, name_en, name_hi, specialty_id, type, typical_stay_days)
                VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (code) DO NOTHING""",
                SeedLoader.code(req(r, "code")), req(r, "name_en"), req(r, "name_hi"), specialtyId,
                upper(req(r, "type")), intOr(r.get("typical_stay_days"), 0));
    }

    private int insertFacility(Map<String, String> r) {
        long id = Long.parseLong(req(r, "id"));
        int inserted = db.update("""
                INSERT INTO facilities (id, name, type, category, city, address, lat, lng,
                                        pmjay_empanelled, has_emergency, rating, source)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING""",
                id, req(r, "name"), upper(req(r, "type")), upper(req(r, "category")), req(r, "city"),
                blankToNull(r.get("address")), Double.parseDouble(req(r, "lat")), Double.parseDouble(req(r, "lng")),
                bool(r.get("pmjayEmpanelled")), bool(r.get("hasEmergency")),
                decimalOrNull(r.get("rating")), orDefault(r.get("source"), "OSM"));
        return inserted;
    }

    private int insertBenchmark(Map<String, String> r) {
        if (SeedLoader.isNotAvailable(r.get("rate_inr"))) {
            throw new SeedLoader.SkipRow("rate not available for " + r.get("procedure_code"));
        }
        return db.update("""
                INSERT INTO benchmark_rates (procedure_id, scheme, rate_inr, source_name, source_url, source_year)
                VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (procedure_id, scheme) DO NOTHING""",
                procedureId(req(r, "procedure_code")), scheme(req(r, "scheme")), Long.parseLong(req(r, "rate_inr")),
                req(r, "source_name"), blankToNull(r.get("source_url")), intOrNull(r.get("source_year")));
    }

    private int insertServicePrice(Map<String, String> r) {
        return db.update("""
                INSERT INTO service_prices (facility_id, procedure_id, room_category, price_low_inr, price_high_inr,
                                            available, synthetic)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (facility_id, procedure_id, room_category) DO NOTHING""",
                facilityId(req(r, "facility_id")), procedureId(req(r, "procedure_code")),
                upper(orDefault(r.get("room_category"), "NA")),
                Long.parseLong(req(r, "price_low_inr")), Long.parseLong(req(r, "price_high_inr")),
                boolOr(r.get("available"), true), boolOr(r.get("synthetic"), true));
    }

    private int insertDoctor(Map<String, String> r) {
        return db.update("""
                INSERT INTO doctors (id, facility_id, name, specialty_id, qualification, opd_days, opd_time,
                                     consult_fee_inr, languages, synthetic)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING""",
                Long.parseLong(req(r, "id")), facilityId(req(r, "facility_id")), req(r, "name"),
                specialtyId(req(r, "specialty")), blankToNull(r.get("qualification")), blankToNull(r.get("opd_days")),
                blankToNull(r.get("opd_time")), longOrNull(r.get("consult_fee_inr")),
                blankToNull(r.get("languages")), boolOr(r.get("synthetic"), true));
    }

    // ---- lookups: an unknown code fails the row with a clear message ----

    private long specialtyId(String code) {
        Long id = specialtyIds.get(SeedLoader.code(code));
        if (id == null) throw new IllegalArgumentException("unknown specialty code '" + code + "' (see specialties.csv)");
        return id;
    }

    private long procedureId(String code) {
        Long id = procedureIds.get(SeedLoader.code(code));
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
        if (!facilityIds.contains(id)) throw new IllegalArgumentException("unknown facility_id " + id);
        return id;
    }

    /** Normalised code -> id for specialties or procedures (table name is a constant, never CSV input). */
    private Map<String, Long> codeMap(String table) {
        Map<String, Long> m = new java.util.HashMap<>();
        db.queryForList("SELECT code, id FROM " + table).forEach(row ->
                m.put(SeedLoader.code(String.valueOf(row.get("code"))), ((Number) row.get("id")).longValue()));
        return m;
    }

    /**
     * Fills facility-specialty links for every facility in the CSV, including facilities that were
     * already in the database, so a missing link is always filled in. Inserts only the missing links.
     */
    private void linkFacilitySpecialties() throws Exception {
        List<Map<String, String>> rows = Csv.read(dataDir.resolve("facilities.csv"));
        if (rows.isEmpty()) return;
        java.util.Set<SeedLoader.Link> existing = new java.util.HashSet<>();
        db.queryForList("SELECT facility_id, specialty_id FROM facility_specialties").forEach(row ->
                existing.add(new SeedLoader.Link(((Number) row.get("facility_id")).longValue(),
                        ((Number) row.get("specialty_id")).longValue())));
        SeedLoader.LinkPlan plan = SeedLoader.planFacilityLinks(rows, facilityIds, specialtyIds, existing);
        int added = 0;
        for (SeedLoader.Link l : plan.toAdd()) {
            added += db.update("""
                    INSERT INTO facility_specialties (facility_id, specialty_id) VALUES (?, ?)
                    ON CONFLICT (facility_id, specialty_id) DO NOTHING""", l.facilityId(), l.specialtyId());
        }
        log.info("  facility_specialties: {} added, {} already present", added, existing.size());
        if (!plan.unknownCodes().isEmpty()) {
            log.warn("    unknown specialty codes in facilities.csv, not linked (code=rows): {}", plan.unknownCodes());
        }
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

    private static String upper(String v) { return SeedLoader.code(v); }
    /** PM-JAY, pmjay, PMJAY -> PMJAY (the DB check constraint), CGHS -> CGHS. */
    private static String scheme(String v) { String c = SeedLoader.code(v); return c == null ? null : c.replace("-", ""); }
    private static String trimOrNull(String v) { return v == null || v.isBlank() ? null : v.trim(); }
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
}
