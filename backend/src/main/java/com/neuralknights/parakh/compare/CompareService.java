package com.neuralknights.parakh.compare;

import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.GeoUtils;
import com.neuralknights.parakh.common.LocalizedText;
import com.neuralknights.parakh.compare.CompareDtos.CompareRequest;
import com.neuralknights.parakh.compare.CompareDtos.CompareResponse;
import com.neuralknights.parakh.compare.CompareDtos.CompareResultItem;
import com.neuralknights.parakh.compare.CompareDtos.CompareWeights;
import com.neuralknights.parakh.compare.CompareDtos.CostDto;
import com.neuralknights.parakh.compare.CompareDtos.SourceDto;
import com.neuralknights.parakh.facility.FacilityDtos.BenchmarkRateRow;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityRow;
import com.neuralknights.parakh.facility.FacilityDtos.PriceRange;
import com.neuralknights.parakh.facility.FacilityDtos.ProcedureRow;
import com.neuralknights.parakh.facility.FacilityRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CompareService {

    private static final double WEIGHT_SUM_TOLERANCE = 0.01;
    private static final int MIN_FACILITIES = 2;
    private static final int MAX_FACILITIES = 3;

    private final FacilityRepository facilityRepo;

    public CompareService(FacilityRepository facilityRepo) {
        this.facilityRepo = facilityRepo;
    }

    public CompareResponse compare(CompareRequest req, String acceptLanguage) {
        if (req == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Request body is required");
        }
        List<Long> ids = validateFacilityIds(req.facilityIds());
        GeoUtils.validateCoordinates(req.lat(), req.lng());
        CompareWeights weights = validateWeights(req.weights());
        boolean hindi = LocalizedText.isHindi(acceptLanguage);

        String procCode = req.procedureCode() == null ? "" : req.procedureCode().trim().toUpperCase(Locale.ROOT);
        if (procCode.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "procedureCode is required", "procedureCode");
        }
        ProcedureRow procedure = facilityRepo.findProcedureByCode(procCode)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Unknown procedure code: " + procCode, "procedureCode"));

        List<FacilityRow> foundRows = facilityRepo.findByIds(ids);
        Map<Long, FacilityRow> byId = new HashMap<>();
        for (FacilityRow r : foundRows) {
            byId.put(r.id(), r);
        }
        for (Long id : ids) {
            if (!byId.containsKey(id)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Facility not found: " + id, "facilityIds");
            }
        }

        Map<Long, List<String>> specialtiesByFacility = facilityRepo.findSpecialtiesByFacilityIds(ids);
        Map<Long, PriceRange> priceRanges = facilityRepo.findPriceRanges(ids, procedure.id(), true);
        List<BenchmarkRateRow> benchmarks = facilityRepo.findBenchmarkRates(procedure.id());
        List<SourceDto> benchmarkSources = benchmarks.stream()
                .map(b -> new SourceDto(b.sourceName(), b.sourceYear(), b.sourceUrl()))
                .toList();
        String label = hindi ? "सांकेतिक अनुमान" : "Indicative estimate";

        boolean hasLocation = req.lat() != null;
        List<Candidate> candidates = new ArrayList<>();
        for (Long id : ids) {
            FacilityRow row = byId.get(id);
            Double dist = hasLocation ? GeoUtils.distanceKm(req.lat(), req.lng(), row.lat(), row.lng()) : null;
            List<String> specs = specialtiesByFacility.getOrDefault(id, List.of());
            String requiredSpecialty = normalizeCode(procedure.specialtyCode());
            boolean specialtyMatch = requiredSpecialty == null
                    || specs.stream().map(CompareService::normalizeCode).anyMatch(requiredSpecialty::equals);
            CostDto cost = buildCost(priceRanges.get(id), benchmarks, benchmarkSources, label);
            candidates.add(new Candidate(row, dist, specialtyMatch, cost));
        }

        // Compute normalization bounds
        long minMid = candidates.stream()
                .filter(c -> c.cost != null).mapToLong(c -> c.cost.mid()).min().orElse(0);
        long maxMid = candidates.stream()
                .filter(c -> c.cost != null).mapToLong(c -> c.cost.mid()).max().orElse(0);
        double minDist = candidates.stream()
                .filter(c -> c.distanceKm != null).mapToDouble(c -> c.distanceKm).min().orElse(0);
        double maxDist = candidates.stream()
                .filter(c -> c.distanceKm != null).mapToDouble(c -> c.distanceKm).max().orElse(0);
        BigDecimal maxRating = candidates.stream()
                .map(c -> c.row.rating())
                .filter(r -> r != null)
                .max(Comparator.naturalOrder())
                .orElse(null);

        List<Scored> scoredList = new ArrayList<>();
        for (Candidate c : candidates) {
            double costNorm = normalizeLowerBetter(c.cost == null ? null : (double) c.cost.mid(), minMid, maxMid, 0.0);
            double distNorm = hasLocation
                    ? normalizeLowerBetter(c.distanceKm, minDist, maxDist, 0.5)
                    : 0.5;
            double specNorm = c.specialtyMatch ? 1.0 : 0.0;
            double pmjayNorm = c.row.pmjayEmpanelled() ? 1.0 : 0.0;
            double ratingNorm = normalizeRating(c.row.rating());

            double costPart = weights.cost() * costNorm;
            double distPart = weights.distance() * distNorm;
            double specPart = weights.specialty() * specNorm;
            double pmjayPart = weights.pmjay() * pmjayNorm;
            double ratingPart = weights.rating() * ratingNorm;

            double rawScore = costPart + distPart + specPart + pmjayPart + ratingPart;
            double roundedScore = Math.round(rawScore * 100.0) / 100.0;

            boolean isLowestCost = c.cost != null && c.cost.mid() == minMid;
            boolean isClosest = hasLocation && c.distanceKm != null && c.distanceKm == minDist;
            boolean isHighestRating = maxRating != null && c.row.rating() != null
                    && c.row.rating().compareTo(maxRating) == 0;

            String reason = buildReason(
                    c, costPart, distPart, specPart, pmjayPart, ratingPart,
                    isLowestCost, isClosest, isHighestRating, hasLocation, hindi
            );
            scoredList.add(new Scored(c, roundedScore, rawScore, reason));
        }

        scoredList.sort(Comparator
                .comparingDouble((Scored s) -> s.rawScore).reversed()
                .thenComparing(s -> s.candidate.cost == null ? Long.MAX_VALUE : s.candidate.cost.mid())
                .thenComparing(s -> s.candidate.distanceKm == null ? Double.MAX_VALUE : s.candidate.distanceKm)
                .thenComparingLong(s -> s.candidate.row.id()));

        List<CompareResultItem> results = new ArrayList<>();
        for (int i = 0; i < scoredList.size(); i++) {
            Scored s = scoredList.get(i);
            FacilityRow r = s.candidate.row;
            results.add(new CompareResultItem(
                    i + 1,
                    r.id(),
                    r.name(),
                    s.roundedScore,
                    s.candidate.cost,
                    s.candidate.distanceKm,
                    r.pmjayEmpanelled(),
                    r.rating(),
                    s.reason
            ));
        }
        return new CompareResponse(results);
    }

    private List<Long> validateFacilityIds(List<Long> rawIds) {
        if (rawIds == null || rawIds.size() < MIN_FACILITIES || rawIds.size() > MAX_FACILITIES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "facilityIds must contain between 2 and 3 facility ids", "facilityIds");
        }
        Set<Long> unique = new LinkedHashSet<>();
        for (Long id : rawIds) {
            if (id == null || id <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "facilityIds must contain valid positive ids", "facilityIds");
            }
            if (!unique.add(id)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "facilityIds must be distinct", "facilityIds");
            }
        }
        return List.copyOf(unique);
    }

    private CompareWeights validateWeights(CompareWeights w) {
        if (w == null) {
            return CompareWeights.defaults();
        }
        double cost = requireWeight(w.cost(), "weights.cost");
        double distance = requireWeight(w.distance(), "weights.distance");
        double specialty = requireWeight(w.specialty(), "weights.specialty");
        double pmjay = requireWeight(w.pmjay(), "weights.pmjay");
        double rating = requireWeight(w.rating(), "weights.rating");

        double sum = cost + distance + specialty + pmjay + rating;
        if (Math.abs(sum - 1.0) > WEIGHT_SUM_TOLERANCE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "weights must add up to 1 (±0.01)", "weights");
        }
        return w;
    }

    private double requireWeight(Double value, String field) {
        if (value == null || Double.isNaN(value) || Double.isInfinite(value) || value < 0.0 || value > 1.0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    field + " must be between 0 and 1", "weights");
        }
        return value;
    }

    private CostDto buildCost(PriceRange priceRange,
                              List<BenchmarkRateRow> benchmarks,
                              List<SourceDto> benchmarkSources,
                              String label) {
        if (priceRange != null) {
            long low = priceRange.low();
            long high = priceRange.high();
            long mid = low + Math.round((high - low) / 2.0);
            List<SourceDto> sources = new ArrayList<>(benchmarkSources);
            sources.add(new SourceDto("Synthetic hospital prices", 2026, null));
            return new CostDto(low, mid, high, "MEDIUM", "STATISTICAL", label, sources);
        }
        if (!benchmarks.isEmpty()) {
            long median = medianRate(benchmarks);
            long low = Math.round(median * 0.75);
            long high = Math.round(median * 1.25);
            return new CostDto(low, median, high, "LOW", "STATISTICAL", label, benchmarkSources);
        }
        return null;
    }

    private long medianRate(List<BenchmarkRateRow> benchmarks) {
        List<Long> sorted = benchmarks.stream().map(BenchmarkRateRow::rateInr).sorted().toList();
        int n = sorted.size();
        if (n % 2 == 1) {
            return sorted.get(n / 2);
        }
        long left = sorted.get(n / 2 - 1);
        long right = sorted.get(n / 2);
        return left + Math.round((right - left) / 2.0);
    }

    private double normalizeLowerBetter(Double value, double min, double max, double missingFallback) {
        if (value == null) {
            return missingFallback;
        }
        if (Math.abs(max - min) < 1e-9) {
            return 1.0;
        }
        return clamp01((max - value) / (max - min));
    }

    private double normalizeRating(BigDecimal rating) {
        if (rating == null) {
            return 0.5;
        }
        return clamp01(rating.doubleValue() / 5.0);
    }

    private double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private String buildReason(
            Candidate c,
            double costPart,
            double distPart,
            double specPart,
            double pmjayPart,
            double ratingPart,
            boolean isLowestCost,
            boolean isClosest,
            boolean isHighestRating,
            boolean hasLocation,
            boolean hindi
    ) {
        List<Factor> factors = new ArrayList<>();
        if (c.cost != null) {
            factors.add(new Factor(costPart,
                    isLowestCost
                            ? (hindi ? "सबसे कम अनुमानित खर्च" : "Lowest cost")
                            : (hindi ? "प्रतिस्पर्धी अनुमानित खर्च" : "Competitive cost")));
        }
        if (hasLocation && c.distanceKm != null) {
            factors.add(new Factor(distPart,
                    isClosest
                            ? (hindi ? "सबसे नज़दीक" : "Closest option")
                            : (hindi ? "सुविधाजनक दूरी" : "Reasonable distance")));
        }
        if (c.specialtyMatch) {
            factors.add(new Factor(specPart,
                    hindi ? "संबंधित विभाग उपलब्ध" : "Has matching specialty"));
        }
        if (c.row.pmjayEmpanelled()) {
            factors.add(new Factor(pmjayPart,
                    hindi ? "PM-JAY स्वीकार करता है" : "accepts PM-JAY"));
        }
        if (c.row.rating() != null) {
            factors.add(new Factor(ratingPart,
                    isHighestRating
                            ? (hindi ? "उच्चतम रेटिंग" : "Highest rating")
                            : (hindi ? "अच्छी रेटिंग" : "Good rating")));
        }

        factors.sort(Comparator.comparingDouble(Factor::contribution).reversed());
        if (factors.isEmpty()) {
            return hindi ? "तुलना के लिए सीमित डेटा उपलब्ध" : "Limited data available for comparison";
        }

        String first = factors.get(0).label;
        if (factors.size() >= 2 && factors.get(1).contribution > 0) {
            String second = factors.get(1).label;
            String joiner = hindi ? " और " : " and ";
            if (!hindi && second.length() > 1 && Character.isUpperCase(second.charAt(0))) {
                second = Character.toLowerCase(second.charAt(0)) + second.substring(1);
            }
            return first + joiner + second;
        }
        if (!c.row.pmjayEmpanelled()) {
            return first + (hindi ? " लेकिन PM-JAY उपलब्ध नहीं" : " but no PM-JAY");
        }
        return first;
    }

    private static String normalizeCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private record Candidate(FacilityRow row, Double distanceKm, boolean specialtyMatch, CostDto cost) {}
    private record Scored(Candidate candidate, double roundedScore, double rawScore, String reason) {}
    private record Factor(double contribution, String label) {}
}
