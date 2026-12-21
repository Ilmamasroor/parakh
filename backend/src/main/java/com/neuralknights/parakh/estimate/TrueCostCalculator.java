package com.neuralknights.parakh.estimate;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The costs around treatment that families forget: travel, the attendant's stay, and lost wages.
 * Pure arithmetic, so every number can be shown with its formula and unit-tested.
 */
public final class TrueCostCalculator {

    /** Fare per person per km for public transport; per vehicle per km for car and bike. */
    public static final int BUS_PER_KM = 2;
    public static final int TRAIN_PER_KM = 1;
    public static final int CAR_PER_KM = 12;
    public static final int BIKE_PER_KM = 3;
    /** Lodging + food per attendant per day when treatment is away from home; food only in the home town. */
    public static final int LODGING_PER_DAY = 600;
    public static final int FOOD_PER_DAY = 300;
    /** Used when the user doesn't give a daily wage: roughly MP unskilled minimum wage. */
    public static final int DEFAULT_DAILY_WAGE = 450;
    /** PM-JAY cover per family per year. */
    public static final long PMJAY_COVER = 500_000;

    public enum TravelMode { BUS, TRAIN, CAR, BIKE }

    public record Inputs(int distanceKm, TravelMode mode, int trips, int attendants, int stayDays,
                         Integer dailyWage, boolean sameTown) {}

    public record Line(String name, long amount, String formula) {}

    public record Result(List<Line> lines, long extraTotal) {}

    private TrueCostCalculator() {}

    public static Result compute(Inputs in, boolean hindi) {
        List<Line> lines = new ArrayList<>();
        int people = 1 + in.attendants();

        // Travel: there and back for each trip
        long travel;
        String travelFormula;
        if (in.mode() == TravelMode.CAR || in.mode() == TravelMode.BIKE) {
            int rate = in.mode() == TravelMode.CAR ? CAR_PER_KM : BIKE_PER_KM;
            travel = (long) in.distanceKm() * rate * 2 * in.trips();
            travelFormula = in.distanceKm() + " km × ₹" + rate + "/km × 2 × " + in.trips() + (hindi ? " यात्राएँ" : " trips");
        } else {
            int rate = in.mode() == TravelMode.TRAIN ? TRAIN_PER_KM : BUS_PER_KM;
            travel = (long) in.distanceKm() * rate * 2 * in.trips() * people;
            travelFormula = in.distanceKm() + " km × ₹" + rate + "/km × 2 × " + in.trips()
                    + (hindi ? " यात्राएँ × " + people + " लोग" : " trips × " + people + " people");
        }
        lines.add(new Line(hindi ? "आना-जाना" : "Travel", travel, travelFormula));

        // Attendant stay and food while the patient is admitted
        int perDay = in.sameTown() ? FOOD_PER_DAY : LODGING_PER_DAY + FOOD_PER_DAY;
        long stay = (long) in.attendants() * in.stayDays() * perDay;
        String stayFormula = in.attendants() + (hindi ? " साथी × " : " attendant(s) × ") + in.stayDays()
                + (hindi ? " दिन × ₹" : " days × ₹") + perDay + (in.sameTown() ? (hindi ? " (केवल खाना)" : " (food only)") : "");
        lines.add(new Line(hindi ? "साथी का रहना और खाना" : "Attendant stay and food", stay, stayFormula));

        // Lost wages: every person loses the hospital days plus one day per trip
        int wage = in.dailyWage() != null && in.dailyWage() > 0 ? in.dailyWage() : DEFAULT_DAILY_WAGE;
        int daysEach = in.stayDays() + in.trips();
        long wages = (long) people * daysEach * wage;
        String wageFormula = people + (hindi ? " लोग × " : " people × ") + "(" + in.stayDays() + " + " + in.trips() + ")"
                + (hindi ? " दिन × ₹" : " days × ₹") + inr(wage);
        lines.add(new Line(hindi ? "छूटी मज़दूरी" : "Lost wages", wages, wageFormula));

        return new Result(lines, travel + stay + wages);
    }

    static String inr(long v) {
        return NumberFormat.getIntegerInstance(Locale.of("en", "IN")).format(v);
    }
}
