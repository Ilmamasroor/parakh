package com.neuralknights.parakh.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    /** Fake table: rejects code "BAD", inserts others once. */
    private static SeedLoader.RowInserter into(Set<String> table) {
        return r -> {
            String c = r.get("code");
            if (c.equals("BAD")) throw new IllegalArgumentException("unknown code BAD");
            return table.add(c) ? 1 : 0;
        };
    }

    @Test
    void partialFailureLoadsTheGoodRowsAndCountsTheBadOnes() {
        Set<String> table = new HashSet<>();
        var r = SeedLoader.load(rows("A", "BAD", "C"), 0, into(table));
        assertEquals(2, r.inserted());
        assertEquals(1, r.failed());
        assertEquals(Set.of("A", "C"), table);
        assertEquals(List.of("line 3: unknown code BAD"), r.errorsShown());
    }

    @Test
    void restartAfterPartialLoadFillsOnlyTheMissingRows() {
        Set<String> table = new HashSet<>(Set.of("A"));           // first run stopped after A
        var r = SeedLoader.load(rows("A", "B", "C"), table.size(), into(table));
        assertFalse(r.skippedTable());
        assertEquals(2, r.inserted());
        assertEquals(1, r.alreadyPresent());
        assertEquals(Set.of("A", "B", "C"), table);
    }

    @Test
    void restartWithEverythingLoadedSkipsTheTable() {
        Set<String> table = new HashSet<>(Set.of("A", "B"));
        var r = SeedLoader.load(rows("A", "B"), table.size(), r2 -> { throw new AssertionError("must not insert"); });
        assertTrue(r.skippedTable());
    }

    @Test
    void notFoundValuesAreSkippedNotFailed() {
        SeedLoader.RowInserter inserter = r -> {
            if (SeedLoader.isNotAvailable(r.get("code"))) throw new SeedLoader.SkipRow("not available");
            return 1;
        };
        var r = SeedLoader.load(rows("A", "not found", "N/A", "B"), 0, inserter);
        assertEquals(2, r.inserted());
        assertEquals(2, r.skipped());
        assertEquals(0, r.failed());
    }

    @Test
    void moreErrorsCountIsExact() {
        var many = rows("BAD", "BAD", "BAD", "BAD", "BAD", "BAD", "BAD");
        var r = SeedLoader.load(many, 0, into(new HashSet<>()));
        assertEquals(7, r.failed());
        assertEquals(5, r.errorsShown().size());
        assertEquals(2, r.moreErrors());
        var five = SeedLoader.load(rows("BAD", "BAD", "BAD", "BAD", "BAD"), 0, into(new HashSet<>()));
        assertEquals(0, five.moreErrors());
    }
}
