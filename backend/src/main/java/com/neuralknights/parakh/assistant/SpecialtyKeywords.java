package com.neuralknights.parakh.assistant;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Symptom words to specialty codes: the answer when Groq is down, and a sanity check on its codes. */
public final class SpecialtyKeywords {

    private static final Map<String, List<String>> MAP = new LinkedHashMap<>();

    static {
        MAP.put("ORTHO", List.of("knee", "joint", "back pain", "fracture", "bone", "shoulder", "hip", "sprain",
                "घुटन", "जोड़", "कमर", "हड्डी", "कंधे"));
        MAP.put("CARDIO", List.of("palpitation", "heart", "blood pressure", "bp ", "धड़कन", "दिल", "बीपी"));
        MAP.put("OBGYN", List.of("pregnan", "period", "menstrua", "pcos", "delivery", "गर्भ", "पीरियड", "माहवारी", "प्रसव"));
        MAP.put("PEDS", List.of("my child", "my baby", "my son", "my daughter", "infant", "बच्च", "शिशु"));
        MAP.put("ENT", List.of("ear", "throat", "tonsil", "sinus", "nose", "hearing", "कान", "गला", "गले", "नाक"));
        MAP.put("OPHTH", List.of("eye", "vision", "cataract", "blurr", "आँख", "आंख", "नज़र", "मोतियाबिंद"));
        MAP.put("DERM", List.of("skin", "rash", "itch", "acne", "pimple", "eczema", "त्वचा", "खुजली", "दाने", "चकत्ते"));
        MAP.put("NEURO", List.of("headache", "migraine", "numb", "tingling", "dizz", "सिरदर्द", "सिर दर्द", "चक्कर", "सुन्न"));
        MAP.put("NEPHRO", List.of("kidney", "urine", "dialysis", "swelling feet", "गुर्दे", "किडनी", "पेशाब"));
        MAP.put("GENSURG", List.of("hernia", "appendix", "gallbladder", "gall stone", "lump", "हर्निया", "अपेंडिक्स", "पथरी", "गांठ"));
        MAP.put("PSYCH", List.of("anxiety", "depress", "stress", "can't sleep", "insomnia", "panic", "घबराहट", "तनाव", "नींद नहीं", "उदास"));
        MAP.put("GENMED", List.of("fever", "cough", "cold", "weakness", "diabetes", "sugar", "vomit", "diarrh",
                "बुखार", "खांसी", "खाँसी", "सर्दी", "कमज़ोरी", "शुगर", "उल्टी", "दस्त"));
    }

    private SpecialtyKeywords() {}

    /** Up to two specialties, most specific first; GENMED when nothing matches. */
    public static List<String> match(String message) {
        String t = " " + (message == null ? "" : message.toLowerCase(Locale.ROOT)) + " ";
        List<String> out = new ArrayList<>();
        for (var e : MAP.entrySet()) {
            for (String w : e.getValue()) {
                if (RedFlagDetector.has(t, w)) {
                    out.add(e.getKey());
                    break;
                }
            }
            if (out.size() == 2) break;
        }
        if (out.isEmpty()) out.add("GENMED");
        return out;
    }
}
