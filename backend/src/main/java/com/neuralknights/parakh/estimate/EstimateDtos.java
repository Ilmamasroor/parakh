package com.neuralknights.parakh.estimate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class EstimateDtos {
    private EstimateDtos() {}

    public record EstimateRequest(
            @NotBlank @Size(max = 40) String procedureCode,
            @Size(max = 60) String city,
            Long facilityId,
            @Pattern(regexp = "GOVT|TRUST|PRIVATE_STANDARD|PRIVATE_PREMIUM",
                    message = "must be GOVT, TRUST, PRIVATE_STANDARD or PRIVATE_PREMIUM") String hospitalCategory,
            @Pattern(regexp = "NA|GENERAL|SEMI_PRIVATE|PRIVATE",
                    message = "must be NA, GENERAL, SEMI_PRIVATE or PRIVATE") String roomCategory,
            @Min(0) @Max(60) Integer stayDays) {}

    public record ProcedureRef(String code, String name) {}

    public record Source(String name, Integer year, String url) {}

    public record Cost(long low, long mid, long high, String confidence, String method, String label,
                       List<Source> sources) {}

    public record Item(String name, long low, long high) {}

    public record EstimateResponse(long id, ProcedureRef procedure, int cityTier, String hospitalCategory,
                                   String roomCategory, int stayDays, Cost cost, List<Item> items,
                                   List<String> notes, boolean fallback) {}

    public record TrueCostRequest(
            @Size(max = 60) String homeCity,
            @Min(0) @Max(3000) Integer distanceKm,
            @NotNull TrueCostCalculator.TravelMode travelMode,
            @Min(1) @Max(30) Integer trips,
            @Min(0) @Max(5) Integer attendants,
            @Min(0) @Max(60) Integer stayDays,
            @Min(0) @Max(100000) Integer dailyWage,
            Boolean hasPmjayCard) {}

    public record Pmjay(boolean eligible, Long coveredUpTo, Long outOfPocketLow, Long outOfPocketHigh, String note) {}

    public record TrueCostResponse(long estimateId, long treatmentMid, int distanceKm,
                                   List<TrueCostCalculator.Line> lines, long trueTotal, Pmjay pmjay) {}
}
