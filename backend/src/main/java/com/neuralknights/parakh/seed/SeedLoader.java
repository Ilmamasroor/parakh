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
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            try {
                String key = keyOf.key(row);
                if (key != null && existingKeys.contains(key)) {
                    present++;
                    continue;
                }
                if (inserter.insert(row) > 0) {
                    inserted++;
                    if (key != null) existingKeys.add(key);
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
