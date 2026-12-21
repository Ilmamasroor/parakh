package com.neuralknights.parakh.billcheck;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Status rules and wording. Never says "fraud" or "overcharge": higher than usual, ask the hospital. */
public final class BillRules {

    private BillRules() {}

    public static String status(long amount, Long benchmarkHigh) {
        if (benchmarkHigh == null || benchmarkHigh <= 0) return "UNKNOWN";
        if (amount <= benchmarkHigh) return "FAIR";
        if (amount <= Math.round(benchmarkHigh * 1.5)) return "HIGH";
        return "VERY_HIGH";
    }

    public static String question(String status, String name, long amount, Long benchmarkHigh, boolean hindi) {
        String n = name == null ? (hindi ? "यह मद" : "this item") : name;
        return switch (status) {
            case "FAIR" -> hindi ? "यह सामान्य सीमा के अंदर है।" : "This is within the usual range.";
            case "HIGH", "VERY_HIGH" -> {
                String diff = inr(amount - benchmarkHigh);
                yield hindi ? n + " सामान्य सीमा से ₹" + diff + " ज़्यादा है। अस्पताल से पूछें कि इसमें क्या शामिल है।"
                        : "Why is " + n + " ₹" + diff + " above the usual range? Ask the hospital what it includes.";
            }
            default -> hindi ? "अस्पताल से इस मद का विस्तृत (आइटम-वार) बिल माँगें।"
                    : "Ask the hospital for an itemised bill for this line.";
        };
    }

    /** Simple keyword match used when the LLM is unavailable, and as a check on its answer. */
    public static String keywordMatch(String text, Map<String, List<String>> keywordsByCode) {
        if (text == null) return null;
        String t = " " + text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ") + " ";
        String best = null;
        int bestLen = 0;
        for (var e : keywordsByCode.entrySet()) {
            for (String kw : e.getValue()) {
                String k = " " + kw.toLowerCase(Locale.ROOT) + " ";
                if (t.contains(k) && kw.length() > bestLen) {
                    best = e.getKey();
                    bestLen = kw.length();
                }
            }
        }
        return best;
    }

    static String inr(long v) {
        return NumberFormat.getIntegerInstance(Locale.of("en", "IN")).format(v);
    }
}
