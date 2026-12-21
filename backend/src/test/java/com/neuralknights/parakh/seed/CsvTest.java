package com.neuralknights.parakh.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvTest {

    @TempDir Path dir;

    @Test
    void readsQuotedCommasBomCrlfAndHindi() throws Exception {
        Path f = dir.resolve("s.csv");
        Files.writeString(f, "\uFEFFcode,name_en,name_hi\r\nENT,\"Ear, nose and throat\",\"नाक, कान, गला\"\r\n", StandardCharsets.UTF_8);
        var rows = Csv.read(f);
        assertEquals(1, rows.size());
        assertEquals("Ear, nose and throat", rows.get(0).get("name_en"));
        assertEquals("नाक, कान, गला", rows.get(0).get("name_hi"));
        assertEquals("ENT", rows.get(0).get("code"));   // BOM stripped from the first header
    }

    @Test
    void headerOnlyAndMissingFilesGiveNoRows() throws Exception {
        Path f = dir.resolve("h.csv");
        Files.writeString(f, "a,b\n");
        assertTrue(Csv.read(f).isEmpty());
        assertTrue(Csv.read(dir.resolve("missing.csv")).isEmpty());
    }

    @Test
    void escapedQuotes() {
        assertEquals(List.of(List.of("a", "b \"q\"", "c")), Csv.parse("a,\"b \"\"q\"\"\",c\n"));
    }
}
