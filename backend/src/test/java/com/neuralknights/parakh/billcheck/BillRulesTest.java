package com.neuralknights.parakh.billcheck;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BillRulesTest {

    @Test
    void oneLineOfEachStatus() {
        assertEquals("FAIR", BillRules.status(7500, 7500L));
        assertEquals("HIGH", BillRules.status(9500, 7500L));
        assertEquals("HIGH", BillRules.status(11250, 7500L));       // exactly 1.5 × high
        assertEquals("VERY_HIGH", BillRules.status(11251, 7500L));
        assertEquals("UNKNOWN", BillRules.status(3200, null));
    }

    @Test
    void wordingNeverAccuses() {
        for (String s : List.of("FAIR", "HIGH", "VERY_HIGH", "UNKNOWN")) {
            for (boolean hi : new boolean[] {false, true}) {
                String q = BillRules.question(s, "MRI knee", 9500, "UNKNOWN".equals(s) ? null : 7500L, hi)
                        .toLowerCase(Locale.ROOT);
                assertFalse(q.contains("fraud") || q.contains("overcharg") || q.contains("cheat"), q);
            }
        }
        assertEquals("Why is MRI knee ₹2,000 above the usual range? Ask the hospital what it includes.",
                BillRules.question("HIGH", "MRI knee", 9500, 7500L, false));
    }

    @Test
    void keywordMatchPrefersTheLongestPhrase() {
        Map<String, List<String>> kw = Map.of(
                "MRI_KNEE", List.of("mri knee", "knee mri"),
                "XRAY_KNEE", List.of("knee x ray"),
                "CBC", List.of("cbc"));
        assertEquals("MRI_KNEE", BillRules.keywordMatch("MRI Knee (left) - 1", kw));
        assertEquals("XRAY_KNEE", BillRules.keywordMatch("Knee X-Ray AP/Lat", kw));
        assertEquals("CBC", BillRules.keywordMatch("CBC", kw));
        assertNull(BillRules.keywordMatch("Pharmacy", kw));
    }
}
