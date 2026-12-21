package com.neuralknights.parakh.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Load-loop behaviour without a database: a Set plays the table, add() == false plays ON CONFLICT. */
class SeedLoaderTest {

    private static List<Map<String, String>> rows(String... codes) {
        return java.util.Arrays.stream(codes).map(c -> Map.of("code", c)).toList();
    }

    private static final SeedLoader.KeyOf KEY = r -> SeedLoader.code(r.get("code"));

    /** Fake table: rejects code "BAD", inserts others once (normalised, like the real seeder). */
    private static SeedLoader.RowInserter into(Set<String> table) {
        return r -> {
            String c = SeedLoader.code(r.get("code"));
            if (c.equals("BAD")) throw new IllegalArgumentException("unknown code BAD");
            return table.add(c) ? 1 : 0;
        };
    }

    @Test
    void partialFailureLoadsTheGoodRowsAndCountsTheBadOnes() {
        Set<String> table = new HashSet<>();
        var r = SeedLoader.load(rows("A", "BAD", "C"), new HashSet<>(table), KEY, into(table));
        assertEquals(2, r.inserted());
        assertEquals(1, r.failed());
        assertEquals(Set.of("A", "C"), table);
        assertEquals(List.of("line 3: unknown code BAD"), r.errorsShown());
    }

    @Test
    void restartAfterPartialLoadFillsOnlyTheMissingRows() {
        Set<String> table = new HashSet<>(Set.of("A"));
        var r = SeedLoader.load(rows("A", "B", "C"), new HashSet<>(table), KEY, into(table));
        assertEquals(2, r.inserted());
        assertEquals(1, r.alreadyPresent());
        assertEquals(Set.of("A", "B", "C"), table);
    }

    /** The reviewer's case: the table has as many rows as the CSV, but a different set, so one record is missing. */
    @Test
    void missingRecordIsInsertedEvenWhenRowCountsMatch() {
        Set<String> table = new HashSet<>(Set.of("A", "X"));          // 2 rows, but "B" is missing
        var r = SeedLoader.load(rows("A", "B"), new HashSet<>(table), KEY, into(table));
        assertEquals(1, r.inserted());
        assertEquals(1, r.alreadyPresent());
        assertEquals(Set.of("A", "B", "X"), table);
    }

    @Test
    void fullyLoadedTableInsertsNothing() {
        Set<String> table = new HashSet<>(Set.of("A", "B"));
        var r = SeedLoader.load(rows("A", "B"), new HashSet<>(table), KEY,
                row -> { throw new AssertionError("must not insert"); });
        assertEquals(0, r.inserted());
        assertEquals(2, r.alreadyPresent());
    }

    @Test
    void codesAreNormalisedForStorageAndLookup() {
        assertEquals("ORTHO", SeedLoader.code("  ortho "));
        assertEquals("SEMI_PRIVATE", SeedLoader.code("semi private"));
        Set<String> table = new HashSet<>(Set.of("ORTHO"));
        var r = SeedLoader.load(rows(" ortho", "Cardio"), new HashSet<>(table), KEY, into(table));
        assertEquals(1, r.alreadyPresent());                          // " ortho" matched the stored "ORTHO"
        assertEquals(Set.of("ORTHO", "CARDIO"), table);
    }

    @Test
    void notFoundValuesAreSkippedNotFailed() {
        SeedLoader.RowInserter inserter = r -> {
            if (SeedLoader.isNotAvailable(r.get("code"))) throw new SeedLoader.SkipRow("not available");
            return 1;
        };
        var r = SeedLoader.load(rows("A", "not found", "N/A", "B"), new HashSet<>(), row -> null, inserter);
        assertEquals(2, r.inserted());
        assertEquals(2, r.skipped());
        assertEquals(0, r.failed());
    }

    @Test
    void moreErrorsCountIsExact() {
        var r = SeedLoader.load(rows("BAD", "BAD", "BAD", "BAD", "BAD", "BAD", "BAD"), new HashSet<>(), row -> null,
                into(new HashSet<>()));
        assertEquals(7, r.failed());
        assertEquals(5, r.errorsShown().size());
        assertEquals(2, r.moreErrors());
        var five = SeedLoader.load(rows("BAD", "BAD", "BAD", "BAD", "BAD"), new HashSet<>(), row -> null,
                into(new HashSet<>()));
        assertEquals(0, five.moreErrors());
    }
}
