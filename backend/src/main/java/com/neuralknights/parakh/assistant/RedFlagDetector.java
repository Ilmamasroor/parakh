package com.neuralknights.parakh.assistant;

import java.util.List;
import java.util.Locale;

/**
 * Keyword check for emergencies, in English and Hindi. It runs before anything else, so an emergency
 * never waits for the LLM. The LLM check in AssistantService only adds catches; it can't remove one.
 */
public final class RedFlagDetector {

    public enum Kind { NONE, EMERGENCY, SELF_HARM }

    /** Each entry: all words must appear (in any order). */
    private static final List<String[]> EMERGENCY = List.of(
            new String[] {"chest pain"}, new String[] {"chest", "pain", "arm"}, new String[] {"heart attack"},
            new String[] {"can't breathe"}, new String[] {"cant breathe"}, new String[] {"cannot breathe"},
            new String[] {"not able to breathe"}, new String[] {"difficulty breathing"}, new String[] {"breathless"},
            new String[] {"short of breath"}, new String[] {"choking"},
            new String[] {"face", "droop"}, new String[] {"can't speak"}, new String[] {"cannot speak"},
            new String[] {"slurred speech"}, new String[] {"stroke"}, new String[] {"paralys"},
            new String[] {"bleeding", "won't stop"}, new String[] {"bleeding", "not stop"}, new String[] {"heavy bleeding"},
            new String[] {"unconscious"}, new String[] {"fainted"}, new String[] {"not waking"}, new String[] {"unresponsive"},
            new String[] {"seizure"}, new String[] {"fits"}, new String[] {"convulsion"},
            new String[] {"poison"}, new String[] {"snake bite"}, new String[] {"snakebite"}, new String[] {"overdose"},
            new String[] {"severe burn"}, new String[] {"accident"}, new String[] {"head injury"},
            new String[] {"सीने में", "दर्द"}, new String[] {"छाती में", "दर्द"}, new String[] {"दिल का दौरा"},
            new String[] {"साँस नहीं"}, new String[] {"सांस नहीं"}, new String[] {"साँस लेने में"}, new String[] {"सांस लेने में"},
            new String[] {"चेहरा टेढ़ा"}, new String[] {"बोल नहीं"}, new String[] {"लकवा"},
            new String[] {"खून रुक नहीं"}, new String[] {"खून नहीं रुक"}, new String[] {"बहुत खून"},
            new String[] {"बेहोश"}, new String[] {"दौरा पड़"}, new String[] {"मिर्गी"}, new String[] {"ज़हर"}, new String[] {"जहर"},
            new String[] {"साँप ने काट"}, new String[] {"सांप ने काट"}, new String[] {"दुर्घटना"}, new String[] {"एक्सीडेंट"});

    private static final List<String[]> SELF_HARM = List.of(
            new String[] {"end my life"}, new String[] {"kill myself"}, new String[] {"suicide"},
            new String[] {"want to die"}, new String[] {"don't want to live"}, new String[] {"hurt myself"},
            new String[] {"ज़िंदगी खत्म"}, new String[] {"जिंदगी खत्म"}, new String[] {"आत्महत्या"},
            new String[] {"मरना चाहता"}, new String[] {"मरना चाहती"}, new String[] {"जीना नहीं चाहता"}, new String[] {"जीना नहीं चाहती"});

    private RedFlagDetector() {}

    public static Kind detect(String message) {
        if (message == null || message.isBlank()) return Kind.NONE;
        String t = message.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (matches(t, SELF_HARM)) return Kind.SELF_HARM;
        if (matches(t, EMERGENCY)) return Kind.EMERGENCY;
        return Kind.NONE;
    }


    /** Latin words match at a word start ("ear" must not match "years"); Hindi matches anywhere. */
    static boolean has(String text, String word) {
        char c = word.charAt(0);
        if (c < 128 && Character.isLetter(c)) {
            return java.util.regex.Pattern.compile("\\b" + java.util.regex.Pattern.quote(word)).matcher(text).find();
        }
        return text.contains(word);
    }

    private static boolean matches(String t, List<String[]> rules) {
        for (String[] words : rules) {
            boolean all = true;
            for (String w : words) {
                if (!has(t, w)) {
                    all = false;
                    break;
                }
            }
            if (all) return true;
        }
        return false;
    }
}
