package com.neuralknights.parakh.seed;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The load loop, kept free of Spring and the database so it can be unit-tested.
 *
 * Idempotent: every insert uses ON CONFLICT DO NOTHING on the table's unique key, so re-running
 * only adds rows that are missing. A table is skipped without touching the database only when it
 * already holds at least as many rows as the CSV wants to load.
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

    public record Result(int csvRows, int inserted, int alreadyPresent, int skipped, int failed,
                         boolean skippedTable, List<String> errorsShown) {
        public int moreErrors() { return failed - errorsShown.size(); }
    }

    public static Result load(List<Map<String, String>> rows, int existingRows, RowInserter inserter) {
        if (rows.isEmpty()) return new Result(0, 0, 0, 0, 0, true, List.of());
        if (existingRows >= rows.size()) {
            return new Result(rows.size(), 0, existingRows, 0, 0, true, List.of());
        }
        int inserted = 0, present = 0, skipped = 0, failed = 0;
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            try {
                if (inserter.insert(rows.get(i)) > 0) inserted++;
                else present++;
            } catch (SkipRow s) {
                skipped++;
            } catch (Exception e) {
                failed++;
                if (shown.size() < MAX_ERRORS_SHOWN) shown.add("line " + (i + 2) + ": " + rootMessage(e));
            }
        }
        return new Result(rows.size(), inserted, present, skipped, failed, false, shown);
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
