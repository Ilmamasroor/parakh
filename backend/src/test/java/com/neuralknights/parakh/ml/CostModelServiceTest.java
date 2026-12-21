package com.neuralknights.parakh.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CostModelServiceTest {

    private static Map<String, String> row(String code, String low, String mid, String high) {
        return Map.of("procedureCode", code, "hospitalCategory", "PRIVATE_STANDARD", "cityTier", "2",
                "roomCategory", "SEMI_PRIVATE", "low", low, "mid", mid, "high", high);
    }

    @Test
    void goodRowsLoadAndBrokenRowsAreDropped() {
        var t = CostModelService.parse(List.of(
                row("KNEE_REPLACEMENT", "160000", "200000", "240000"),
                row("ANGIOPLASTY", "300", "200", "400"),         // out of order
                row("CATARACT", "abc", "1", "2"),                // not a number
                row("C_SECTION", "0", "10", "20")));             // zero
        assertEquals(1, t.size());
        var svc = new CostModelService("/nonexistent", new com.fasterxml.jackson.databind.ObjectMapper());
        svc.setTable(t);
        var q = svc.predict("knee_replacement", "private_standard", 2, "semi_private").orElseThrow();
        assertEquals(200000, q.mid());
        assertTrue(svc.predict("KNEE_REPLACEMENT", "GOVT", 2, "SEMI_PRIVATE").isEmpty());
    }
}
