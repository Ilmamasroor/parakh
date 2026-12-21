package com.neuralknights.parakh.admin;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** DTOs for /api/v1/admin/facility and /api/v1/admin/services. */
public final class AdminDtos {

    private AdminDtos() {}

    public record AdminFacilityResponse(
            Long id,
            String name,
            String type,
            String category,
            String city,
            String address,
            double lat,
            double lng,
            boolean pmjayEmpanelled,
            boolean pmjaySynthetic,
            boolean hasEmergency,
            BigDecimal rating,
            String source,
            List<String> specialties,
            long serviceCount,
            OffsetDateTime lastPriceUpdate
    ) {}

    public record AdminFacilityUpdateRequest(
            @NotBlank(message = "is required") @Size(max = 200) String name,
            @NotBlank(message = "is required") String type,
            @NotBlank(message = "is required") String category,
            @NotBlank(message = "is required") @Size(max = 60) String city,
            @Size(max = 500) String address,
            @NotNull(message = "is required") Double lat,
            @NotNull(message = "is required") Double lng,
            @NotNull(message = "is required") Boolean pmjayEmpanelled,
            @NotNull(message = "is required") Boolean hasEmergency,
            List<String> specialties
    ) {}

    public record AdminServiceResponse(
            Long id,
            String procedureCode,
            String procedureName,
            String roomCategory,
            long priceLow,
            long priceHigh,
            boolean available,
            boolean synthetic,
            OffsetDateTime updatedAt
    ) {}

    public record AdminServiceRequest(
            @NotBlank(message = "is required") String procedureCode,
            String roomCategory,
            @NotNull(message = "is required") @Min(value = 0, message = "must be 0 or more") Long priceLow,
            @NotNull(message = "is required") @Min(value = 0, message = "must be 0 or more") Long priceHigh,
            Boolean available
    ) {}

    /** Internal row projection for service_prices ownership & audit snapshots. */
    public record ServicePriceRow(
            Long id,
            Long facilityId,
            Long procedureId,
            String procedureCode,
            String nameEn,
            String nameHi,
            String roomCategory,
            long priceLow,
            long priceHigh,
            boolean available,
            boolean synthetic,
            OffsetDateTime updatedAt
    ) {}
}
