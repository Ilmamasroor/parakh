package com.neuralknights.parakh.assistant;

import java.util.regex.Pattern;

/** Removes emails, phone numbers and "my name is …" before text is stored or sent to the LLM. */
public final class PiiScrubber {

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern PHONE = Pattern.compile("(\\+?91[\\s-]?)?(?<!\\d)[6-9]\\d{4}[\\s-]?\\d{5}(?!\\d)");
    private static final Pattern AADHAAR = Pattern.compile("(?<!\\d)\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}(?!\\d)");
    private static final Pattern NAME_EN = Pattern.compile("(?i)\\b(my name is|i am called|this is)\\s+[A-Za-z]+(\\s+[A-Za-z]+)?");
    private static final Pattern NAME_HI = Pattern.compile("(मेरा नाम)\\s+\\S+(\\s+\\S+)?\\s+(है|हैं)");

    private PiiScrubber() {}

    public static String scrub(String text) {
        if (text == null) return null;
        String t = EMAIL.matcher(text).replaceAll("[email]");
        t = AADHAAR.matcher(t).replaceAll("[id]");
        t = PHONE.matcher(t).replaceAll("[phone]");
        t = NAME_EN.matcher(t).replaceAll("$1 [name]");
        t = NAME_HI.matcher(t).replaceAll("$1 [नाम] $3");
        return t;
    }
}
