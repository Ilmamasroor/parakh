package com.neuralknights.parakh.ml;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.neuralknights.parakh.seed.Csv;
import jakarta.annotation.PostConstruct;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Fatima's cost model, served as a lookup table: data/cost_quantiles.csv is loaded once at startup.
 * If the file or a row is missing, callers fall back to statistics over service_prices.
 */
@Service
public class CostModelService {

    private static final Logger log = LoggerFactory.getLogger(CostModelService.class);

    public record Quantiles(long low, long mid, long high) {}

    private final Path dataDir;
    private final ObjectMapper json;
    private volatile Map<String, Quantiles> table = Map.of();
    private volatile Map<String, Object> metrics = Map.of();

    public CostModelService(@Value("${app.data-dir:../data}") String dataDir, ObjectMapper json) {
        this.dataDir = Path.of(dataDir);
        this.json = json;
    }

    @PostConstruct
    void load() {
        try {
            Path csv = dataDir.resolve("cost_quantiles.csv");
            table = Files.exists(csv) ? parse(Csv.read(csv)) : Map.of();
            log.info("Cost model: {} predictions loaded from {}", table.size(), csv);
        } catch (Exception e) {
            table = Map.of();
            log.warn("Cost model not loaded ({}); estimates use price statistics", e.getMessage());
        }
        try {
            Path m = dataDir.resolve("metrics.json");
            if (Files.exists(m)) {
                @SuppressWarnings("unchecked")
                Map<String, Object> read = json.readValue(m.toFile(), LinkedHashMap.class);
                metrics = read;
            }
        } catch (Exception e) {
            log.warn("metrics.json not readable: {}", e.getMessage());
        }
    }

    /** Rows with a bad number or low > mid > high order are dropped, so a broken row can never reach a user. */
    static Map<String, Quantiles> parse(List<Map<String, String>> rows) {
        Map<String, Quantiles> out = new HashMap<>();
        for (Map<String, String> r : rows) {
            try {
                long low = Math.round(Double.parseDouble(r.get("low").trim()));
                long mid = Math.round(Double.parseDouble(r.get("mid").trim()));
                long high = Math.round(Double.parseDouble(r.get("high").trim()));
                if (low <= 0 || low > mid || mid > high) continue;
                out.put(key(r.get("procedureCode"), r.get("hospitalCategory"),
                        Integer.parseInt(r.get("cityTier").trim()), r.get("roomCategory")), new Quantiles(low, mid, high));
            } catch (Exception ignored) {
                // skipped: counted by size() in the startup log
            }
        }
        return out;
    }

    static String key(String procedure, String category, int tier, String room) {
        return norm(procedure) + "|" + norm(category) + "|" + tier + "|" + norm(room);
    }

    private static String norm(String v) {
        return v == null ? "" : v.trim().toUpperCase(Locale.ROOT);
    }

    public Optional<Quantiles> predict(String procedure, String category, int tier, String room) {
        return Optional.ofNullable(table.get(key(procedure, category, tier, room)));
    }

    public boolean isLoaded() {
        return !table.isEmpty();
    }

    public Map<String, Object> metrics() {
        if (!metrics.isEmpty()) return metrics;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("modelVersion", null);
        m.put("method", "STATISTICAL");
        m.put("note", "Model file not loaded; estimates use statistics over hospital price rows.");
        return m;
    }

    /** For tests. */
    void setTable(Map<String, Quantiles> t) {
        table = t;
    }
}
