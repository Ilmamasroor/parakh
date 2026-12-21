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

    // ---- regression: codes already in the database in another case ----

    @Test
    void existingLowercaseCodesInTheDatabaseCountAsPresent() {
        Set<String> table = new HashSet<>(Set.of("ORTHO"));
        var r = SeedLoader.load(rows("ORTHO", "CARDIO"), new HashSet<>(Set.of("ortho")), KEY, into(table));
        assertEquals(1, r.inserted());          // only CARDIO
        assertEquals(1, r.alreadyPresent());    // "ortho" in the DB matches "ORTHO" in the CSV
        assertEquals(0, r.failed());
    }

    @Test
    void compositeKeysAreNormalisedPartByPart() {
        assertEquals("12|MRI_KNEE|NA", SeedLoader.normaliseKey(" 12 | mri knee|na"));
        assertEquals("KNEE_REPLACEMENT|PMJAY", SeedLoader.normaliseKey("knee_replacement|pmjay"));
        assertEquals(null, SeedLoader.normaliseKey(" | "));
    }

    @Test
    void splitCodesNormalisesAndDropsRepeats() {
        assertEquals(List.of("ORTHO", "GEN_MED"), SeedLoader.splitCodes("ortho; gen med|ORTHO;;"));
        assertEquals(List.of(), SeedLoader.splitCodes(null));
    }

    // ---- regression: facility-specialty links for facilities already in the database ----

    private static Map<String, String> facility(String id, String specialties) {
        return Map.of("id", id, "specialties", specialties);
    }

    @Test
    void missingLinksAreFilledForAnExistingFacility() {
        var specialties = Map.of("ORTHO", 1L, "CARDIO", 2L);
        // facility 7 is already in the DB with only ORTHO linked; the CSV lists ORTHO and CARDIO
        var plan = SeedLoader.planFacilityLinks(
                List.of(facility("7", "ortho;CARDIO")), Set.of(7L), specialties,
                Set.of(new SeedLoader.Link(7, 1)));
        assertEquals(List.of(new SeedLoader.Link(7, 2)), plan.toAdd());
        assertEquals(Map.of(), plan.unknownCodes());
    }

    @Test
    void linksAlreadyPresentAreNotAddedAgainAndUnknownCodesAreReported() {
        var plan = SeedLoader.planFacilityLinks(
                List.of(facility("7", "ORTHO;XYZ"), facility("8", "XYZ"), facility("99", "ORTHO"), facility("bad", "ORTHO")),
                Set.of(7L, 8L), Map.of("ORTHO", 1L), Set.of(new SeedLoader.Link(7, 1)));
        assertEquals(List.of(), plan.toAdd());              // 7-ORTHO exists; 99 and "bad" are not in the DB
        assertEquals(Map.of("XYZ", 2), plan.unknownCodes());
    }
}
