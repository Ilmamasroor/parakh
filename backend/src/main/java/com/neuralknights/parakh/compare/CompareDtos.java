package com.neuralknights.parakh.compare;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

/** DTOs matching the Parakh API contract for POST /api/v1/compare. */
public final class CompareDtos {

    private CompareDtos() {}

    public record CompareWeights(
            Double cost,
            Double distance,
            Double specialty,
            Double pmjay,
            Double rating
    ) {
        public static CompareWeights defaults() {
            return new CompareWeights(0.4, 0.2, 0.15, 0.15, 0.1);
        }
    }

    public record CompareRequest(
            @NotNull(message = "is required") List<Long> facilityIds,
            @NotBlank(message = "is required") String procedureCode,
            Double lat,
            Double lng,
            CompareWeights weights
    ) {}

    public record SourceDto(String name, Integer year, String url) {}

    public record CostDto(
            long low,
            long mid,
            long high,
            String confidence,
            String method,
            String label,
            List<SourceDto> sources
    ) {}

    public record CompareResultItem(
            int rank,
            Long facilityId,
            String name,
            double score,
            CostDto cost,
            @JsonInclude(JsonInclude.Include.NON_NULL) Double distanceKm,
            boolean pmjayEmpanelled,
            BigDecimal rating,
            String reason
    ) {}

    public record CompareResponse(List<CompareResultItem> results) {}
}
