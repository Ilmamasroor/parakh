package com.neuralknights.parakh.health;

import com.neuralknights.parakh.ml.CostModelService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Warm-up ping for Render. The frontend calls it on first load. Never calls the LLM. */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final JdbcTemplate db;
    private final CostModelService model;
    private final String groqKey;

    public HealthController(JdbcTemplate db, CostModelService model,
                            @Value("${spring.ai.openai.api-key:missing}") String groqKey) {
        this.db = db;
        this.model = model;
        this.groqKey = groqKey;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        String dbStatus;
        try {
            db.queryForObject("SELECT 1", Integer.class);
            dbStatus = "UP";
        } catch (Exception e) {
            dbStatus = "DOWN";
        }
        Map<String, String> out = new LinkedHashMap<>();
        out.put("status", "UP".equals(dbStatus) ? "UP" : "DEGRADED");
        out.put("db", dbStatus);
        out.put("model", model.isLoaded() ? "ML" : "STATISTICAL");
        out.put("llm", groqKey == null || groqKey.isBlank() || "missing".equals(groqKey) ? "FALLBACK" : "CONFIGURED");
        return out;
    }
}
