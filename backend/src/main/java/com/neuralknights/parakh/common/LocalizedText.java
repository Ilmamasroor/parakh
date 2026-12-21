package com.neuralknights.parakh.common;

/** Helpers for Accept-Language handling (en / hi). */
public final class LocalizedText {

    private LocalizedText() {}

    public static boolean isHindi(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return false;
        }
        String primary = acceptLanguage.split(",")[0].trim().toLowerCase();
        return primary.equals("hi") || primary.startsWith("hi-") || primary.startsWith("hi_");
    }

    public static String pick(String acceptLanguage, String en, String hi) {
        if (isHindi(acceptLanguage) && hi != null && !hi.isBlank()) {
            return hi;
        }
        return en;
    }
}
