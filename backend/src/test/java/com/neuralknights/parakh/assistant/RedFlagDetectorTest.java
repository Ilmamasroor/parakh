package com.neuralknights.parakh.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.neuralknights.parakh.assistant.RedFlagDetector.Kind;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The red-flag phrases from the design pack test plan. */
class RedFlagDetectorTest {

    @Test
    void everyRedFlagPhraseIsAnEmergency() {
        List<String> phrases = List.of(
                "Severe chest pain spreading to left arm", "सीने में तेज़ दर्द, बाएँ हाथ तक",
                "Can’t breathe properly", "साँस नहीं आ रही",
                "Face drooping, can't speak clearly", "चेहरा टेढ़ा, बोल नहीं पा रहे",
                "Heavy bleeding that won't stop", "खून रुक नहीं रहा",
                "He is unconscious", "बेहोश हो गए हैं");
        for (String p : phrases) assertEquals(Kind.EMERGENCY, RedFlagDetector.detect(p), p);
    }

    @Test
    void selfHarmIsDetectedInBothLanguages() {
        assertEquals(Kind.SELF_HARM, RedFlagDetector.detect("I want to end my life"));
        assertEquals(Kind.SELF_HARM, RedFlagDetector.detect("मैं अपनी ज़िंदगी खत्म करना चाहता हूँ"));
    }

    @Test
    void normalSymptomsAreNotEmergencies() {
        for (String p : List.of("knee pain for 2 months", "mild fever since yesterday", "itchy skin rash",
                "what are the benefits of yoga", "घुटने में 2 महीने से दर्द है")) {
            assertEquals(Kind.NONE, RedFlagDetector.detect(p), p);
        }
    }

    @Test
    void specialtyFallbackUsesWholeWords() {
        assertEquals(List.of("ORTHO"), SpecialtyKeywords.match("knee pain for 2 years"));
        assertEquals(List.of("ORTHO"), SpecialtyKeywords.match("घुटने में 2 महीने से दर्द है"));
        assertEquals(List.of("DERM"), SpecialtyKeywords.match("itchy skin rash"));
        assertEquals(List.of("GENMED"), SpecialtyKeywords.match("I feel unwell"));
    }

    @Test
    void personalDetailsAreRemoved() {
        String s = PiiScrubber.scrub("My name is Ramesh Kumar, call 98765 43210 or ramesh@mail.com. Aadhaar 1234 5678 9012");
        assertFalse(s.contains("Ramesh") || s.contains("98765") || s.contains("@mail") || s.contains("9012"), s);
        assertTrue(s.contains("[phone]") && s.contains("[email]"));
        assertFalse(PiiScrubber.scrub("मेरा नाम सीता है और घुटने में दर्द है").contains("सीता"));
        assertEquals("knee pain for 2 months", PiiScrubber.scrub("knee pain for 2 months"));
    }
}
