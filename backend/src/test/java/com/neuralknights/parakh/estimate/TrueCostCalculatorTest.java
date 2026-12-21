package com.neuralknights.parakh.estimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.neuralknights.parakh.estimate.TrueCostCalculator.Inputs;
import com.neuralknights.parakh.estimate.TrueCostCalculator.TravelMode;
import org.junit.jupiter.api.Test;

class TrueCostCalculatorTest {

    @Test
    void busTripWithOneAttendantAwayFromHome() {
        // 60 km by bus, 3 trips, 1 attendant, 5 days admitted, wage 450
        var r = TrueCostCalculator.compute(new Inputs(60, TravelMode.BUS, 3, 1, 5, 450, false), false);
        assertEquals(60L * 2 * 2 * 3 * 2, r.lines().get(0).amount());      // 1,440 travel
        assertEquals(1L * 5 * (600 + 300), r.lines().get(1).amount());     // 4,500 stay and food
        assertEquals(2L * (5 + 3) * 450, r.lines().get(2).amount());       // 7,200 lost wages
        assertEquals(1440 + 4500 + 7200, r.extraTotal());
        assertEquals("60 km × ₹2/km × 2 × 3 trips × 2 people", r.lines().get(0).formula());
    }

    @Test
    void carIsChargedPerVehicleAndHomeTownStayIsFoodOnly() {
        var r = TrueCostCalculator.compute(new Inputs(10, TravelMode.CAR, 2, 2, 3, null, true), false);
        assertEquals(10L * 12 * 2 * 2, r.lines().get(0).amount());
        assertEquals(2L * 3 * 300, r.lines().get(1).amount());
        assertEquals(3L * (3 + 2) * TrueCostCalculator.DEFAULT_DAILY_WAGE, r.lines().get(2).amount());
    }

    @Test
    void hindiLabelsAndEveryLineHasAFormula() {
        var r = TrueCostCalculator.compute(new Inputs(60, TravelMode.TRAIN, 1, 0, 0, 500, false), true);
        assertEquals("आना-जाना", r.lines().get(0).name());
        assertEquals(0, r.lines().get(1).amount());
        r.lines().forEach(l -> assertTrue(l.formula() != null && !l.formula().isBlank()));
    }
}
