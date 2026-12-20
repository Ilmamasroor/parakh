package com.neuralknights.parakh.health;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Warm-up ping for Render. The frontend calls it on first load. */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    @GetMapping("/health")
    public Map<String, String> health() {
        // TODO(Ilma): report real db / model / llm status
        return Map.of("status", "UP", "db", "UP", "model", "STATISTICAL", "llm", "UP");
    }
}
