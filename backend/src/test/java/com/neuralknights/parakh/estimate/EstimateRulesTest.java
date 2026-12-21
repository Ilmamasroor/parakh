package com.neuralknights.parakh.estimate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.neuralknights.parakh.estimate.EstimateDtos.Item;
import com.neuralknights.parakh.estimate.EstimateRepository.ProcedureRow;
import java.util.List;
import org.junit.jupiter.api.Test;

class EstimateRulesTest {

    @Test
    void confidenceFollowsRangeWidthAndDataGaps() {
        assertEquals("HIGH", EstimateService.modelConfidence(90, 100, 120, 2, "PRIVATE_STANDARD"));
        assertEquals("MEDIUM", EstimateService.modelConfidence(70, 100, 150, 2, "PRIVATE_STANDARD"));
        assertEquals("LOW", EstimateService.modelConfidence(20, 100, 200, 2, "GOVT"));
        assertEquals("MEDIUM", EstimateService.modelConfidence(90, 100, 120, 2, "PRIVATE_PREMIUM"));
        assertEquals("LOW", EstimateService.modelConfidence(90, 100, 120, 1, "PRIVATE_STANDARD"));
    }

    @Test
    void collapsedModelRangesAreNotUsed() {
        assertEquals(false, EstimateService.plausible(new com.neuralknights.parakh.ml.CostModelService.Quantiles(17_326, 115_194, 135_451)));
        assertEquals(true, EstimateService.plausible(new com.neuralknights.parakh.ml.CostModelService.Quantiles(90_000, 115_000, 135_000)));
    }

    @Test
    void roomIsNaOnlyWithoutAStay() {
        assertEquals("NA", EstimateService.roomFor(false, "PRIVATE"));
        assertEquals("GENERAL", EstimateService.roomFor(true, null));
        assertEquals("GENERAL", EstimateService.roomFor(true, "NA"));
        assertEquals("SEMI_PRIVATE", EstimateService.roomFor(true, "SEMI_PRIVATE"));
    }

    @Test
    void itemsAddUpToTheTotalRange() {
        var proc = new ProcedureRow(1, "KNEE_REPLACEMENT", "Knee replacement", "घुटना", "PROCEDURE", 5);
        var priced = new EstimateService.Priced(160_000, 200_000, 240_000, "MEDIUM", "ML", false);
        List<Item> items = EstimateService.items(proc, priced, 5, true,
                EstimateService.roomDayRate("PRIVATE_STANDARD", "SEMI_PRIVATE"), false);
        assertEquals(5, items.size());
        assertEquals(160_000, items.stream().mapToLong(Item::low).sum());
        assertEquals(240_000, items.stream().mapToLong(Item::high).sum());
        assertEquals("Room, 5 days", items.get(1).name());
    }

    @Test
    void placesKnowTiersAndHindiNames() {
        assertEquals(2, Places.tier("Bhopal"));
        assertEquals(3, Places.tier("विदिशा"));
        assertEquals(1, Places.tier("new delhi"));
        assertEquals(3, Places.tier("Some Village"));
    }
}
