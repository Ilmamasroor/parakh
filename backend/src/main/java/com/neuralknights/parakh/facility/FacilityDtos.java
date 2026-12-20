package com.neuralknights.parakh.facility;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

/** DTOs matching the Parakh API contract for /facilities and /facilities/{id}. */
public final class FacilityDtos {

    private FacilityDtos() {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FacilitySummary(
            Long id,
            String name,
            String type,
            String category,
            String city,
            double lat,
            double lng,
            Double distanceKm,
            List<String> specialties,
            boolean pmjayEmpanelled,
            boolean pmjaySynthetic,
            boolean hasEmergency,
            BigDecimal rating,
            String source,
            Long priceLow,
            Long priceHigh
    ) {}

    public record DoctorDto(
            Long id,
            String name,
            String specialty,
            String qualification,
            Long facilityId,
            String facilityName,
            @JsonInclude(JsonInclude.Include.NON_NULL) Double distanceKm,
            String opdDays,
            String opdTime,
            Long consultFee,
            String languages,
            boolean synthetic
    ) {}

    public record FacilityDetail(
            Long id,
            String name,
            String type,
            String category,
            String city,
            double lat,
            double lng,
            @JsonInclude(JsonInclude.Include.NON_NULL) Double distanceKm,
            List<String> specialties,
            boolean pmjayEmpanelled,
            boolean pmjaySynthetic,
            boolean hasEmergency,
            BigDecimal rating,
            String source,
            String address,
            String phone,
            List<DoctorDto> doctors
    ) {}

    public record FacilityServiceDto(
            String procedureCode,
            String name,
            String roomCategory,
            long priceLow,
            long priceHigh,
            boolean available,
            boolean synthetic
    ) {}

    /** Internal row projection from facilities table. */
    public record FacilityRow(
            Long id,
            String name,
            String type,
            String category,
            String city,
            String address,
            double lat,
            double lng,
            boolean pmjayEmpanelled,
            boolean hasEmergency,
            BigDecimal rating,
            String source
    ) {}

    /** Internal procedure metadata projection used by facility & compare modules. */
    public record ProcedureRow(
            Long id,
            String code,
            String nameEn,
            String nameHi,
            Long specialtyId,
            String specialtyCode,
            String type,
            int typicalStayDays
    ) {}

    /** Aggregated price range for a facility + procedure across room categories. */
    public record PriceRange(long low, long high, boolean hasAvailable) {}

    /** Benchmark rate row for a procedure. */
    public record BenchmarkRateRow(
            String scheme,
            long rateInr,
            String sourceName,
            String sourceUrl,
            Integer sourceYear
    ) {}
}
