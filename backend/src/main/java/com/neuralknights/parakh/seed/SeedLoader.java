package com.neuralknights.parakh.seed;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The load loop, kept free of Spring and the database so it can be unit-tested.
 *
 * Idempotent and exact: the caller passes the set of keys already in the table (one query), so each
 * CSV row whose key is missing is inserted and every other row is counted as already present. No
 * row-count shortcut, so a single missing record is always filled in. Inserts also use
 * ON CONFLICT DO NOTHING as a second safety net.
 */
public final class SeedLoader {

    public static final int MAX_ERRORS_SHOWN = 5;

    private SeedLoader() {}

    /** Inserts one CSV row. Returns how many rows were inserted (0 when it already existed). */
    @FunctionalInterface
    public interface RowInserter {
        int insert(Map<String, String> row);
    }

    /** Throw from a RowInserter for a row that is deliberately not loaded (e.g. a rate marked "not found"). */
    public static final class SkipRow extends RuntimeException {
        public SkipRow(String reason) { super(reason); }
    }

    /** Builds a row's unique key, normalised the same way as the keys read from the database. */
    @FunctionalInterface
    public interface KeyOf {
        String key(Map<String, String> row);
    }

    public record Result(int csvRows, int inserted, int alreadyPresent, int skipped, int failed,
                         List<String> errorsShown) {
        public int moreErrors() { return failed - errorsShown.size(); }
    }

    public static Result load(List<Map<String, String>> rows, java.util.Set<String> existingKeys,
                              KeyOf keyOf, RowInserter inserter) {
        int inserted = 0, present = 0, skipped = 0, failed = 0;
        List<String> shown = new ArrayList<>();
        // Keys from the database may have been written by hand or by older code (e.g. "ortho"):
        // normalise them exactly like the CSV keys before comparing.
        java.util.Set<String> existing = new java.util.HashSet<>();
        for (String k : existingKeys) existing.add(normaliseKey(k));
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            try {
                String key = normaliseKey(keyOf.key(row));
                if (key != null && existing.contains(key)) {
                    present++;
                    continue;
                }
                if (inserter.insert(row) > 0) {
                    inserted++;
                    if (key != null) existing.add(key);
                } else {
                    present++;
                }
            } catch (SkipRow s) {
                skipped++;
            } catch (Exception e) {
                failed++;
                if (shown.size() < MAX_ERRORS_SHOWN) shown.add("line " + (i + 2) + ": " + rootMessage(e));
            }
        }
        return new Result(rows.size(), inserted, present, skipped, failed, shown);
    }

    /** One normalisation for every code, used both when storing and when looking up. */
    public static String code(String v) {
        if (v == null) return null;
        String s = v.trim().toUpperCase(java.util.Locale.ROOT).replace(' ', '_');
        return s.isEmpty() ? null : s;
    }

    /** Normalises each part of a key, so "12|mri_knee|na" and "12|MRI_KNEE|NA" are the same key. */
    public static String normaliseKey(String k) {
        if (k == null) return null;
        String[] parts = k.split("\\|", -1);
        for (int i = 0; i < parts.length; i++) {
            String c = code(parts[i]);
            parts[i] = c == null ? "" : c;
        }
        String joined = String.join("|", parts);
        return joined.replace("|", "").isEmpty() ? null : joined;
    }

    /** "ortho; GenMed|ORTHO" -> [ORTHO, GENMED]: split on ; or |, normalise, drop blanks and repeats. */
    public static List<String> splitCodes(String v) {
        if (v == null) return List.of();
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String part : v.split("[;|]")) {
            String c = code(part);
            if (c != null) out.add(c);
        }
        return List.copyOf(out);
    }

    public record Link(long facilityId, long specialtyId) {}

    public record LinkPlan(List<Link> toAdd, Map<String, Integer> unknownCodes) {}

    /**
     * Facility-specialty links missing from the database, for every facility in the CSV that exists in the
     * database, new or already present. specialtyIds must be keyed by normalised code. Unknown codes are
     * counted, never dropped silently.
     */
    public static LinkPlan planFacilityLinks(List<Map<String, String>> facilityRows, java.util.Set<Long> facilityIds,
                                             Map<String, Long> specialtyIds, java.util.Set<Link> existingLinks) {
        java.util.Set<Link> seen = new java.util.HashSet<>(existingLinks);
        List<Link> toAdd = new ArrayList<>();
        Map<String, Integer> unknown = new java.util.TreeMap<>();
        for (Map<String, String> r : facilityRows) {
            long facilityId;
            try {
                facilityId = Long.parseLong(r.get("id").trim());
            } catch (Exception e) {
                continue; // the facility row itself failed and was reported by load()
            }
            if (!facilityIds.contains(facilityId)) continue;
            for (String c : splitCodes(r.get("specialties"))) {
                Long specialtyId = specialtyIds.get(c);
                if (specialtyId == null) {
                    unknown.merge(c, 1, Integer::sum);
                    continue;
                }
                Link link = new Link(facilityId, specialtyId);
                if (seen.add(link)) toAdd.add(link);
            }
        }
        return new LinkPlan(toAdd, unknown);
    }

    /** "not found", "n/a", "-" or blank: a value the data owner marked as unavailable. */
    public static boolean isNotAvailable(String v) {
        if (v == null) return true;
        String s = v.trim().toLowerCase();
        return s.isEmpty() || s.equals("not found") || s.equals("n/a") || s.equals("na") || s.equals("-");
    }

    static String rootMessage(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m.lines().findFirst().orElse(m);
    }
}
