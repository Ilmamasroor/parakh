package com.neuralknights.parakh.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class LlmServiceTest {

    @Test
    void jsonIsFoundInsideFencesAndText() {
        assertEquals("{\"a\":1}", LlmService.extractJson("```json\n{\"a\":1}\n```"));
        assertEquals("{\"a\":{\"b\":2}}", LlmService.extractJson("Here you go: {\"a\":{\"b\":2}} thanks"));
        assertThrows(IllegalArgumentException.class, () -> LlmService.extractJson("no json here"));
        assertThrows(IllegalArgumentException.class, () -> LlmService.extractJson(null));
    }
}
