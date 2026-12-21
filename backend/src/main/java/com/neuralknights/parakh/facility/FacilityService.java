package com.neuralknights.parakh.facility;

import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.GeoUtils;
import com.neuralknights.parakh.common.LocalizedText;
import com.neuralknights.parakh.common.PageResponse;
import com.neuralknights.parakh.facility.FacilityDtos.DoctorDto;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityDetail;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityRow;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityServiceDto;
import com.neuralknights.parakh.facility.FacilityDtos.FacilitySummary;
import com.neuralknights.parakh.facility.FacilityDtos.PriceRange;
import com.neuralknights.parakh.facility.FacilityDtos.ProcedureRow;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class FacilityService {

    private static final Set<String> VALID_CATEGORIES = Set.of("GOVT", "TRUST", "PRIVATE_STANDARD", "PRIVATE_PREMIUM");
    private static final Set<String> VALID_TYPES = Set.of("HOSPITAL", "CLINIC", "DIAGNOSTIC");
    private static final Set<String> VALID_SORTS = Set.of("distance", "rating", "name", "price");
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_QUERY_LENGTH = 100;
    private static final int MAX_CODE_LENGTH = 40;

    private final FacilityRepository repo;

    public FacilityService(FacilityRepository repo) {
        this.repo = repo;
    }

    public PageResponse<FacilitySummary> search(
            Double lat,
            Double lng,
            Double radiusKm,
            String specialty,
            String category,
            String type,
            Boolean pmjay,
            Boolean emergency,
            String procedureCode,
            Long maxCost,
            String q,
            String sort,
            int page,
            int size
    ) {
        GeoUtils.validateCoordinates(lat, lng);
        boolean hasLocation = lat != null;

        if (radiusKm != null) {
            if (!hasLocation) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "lat and lng are required when radiusKm is specified", "radiusKm");
            }
            if (Double.isNaN(radiusKm) || Double.isInfinite(radiusKm) || radiusKm <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "radiusKm must be greater than 0", "radiusKm");
            }
        }
        if (page < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "page must be 0 or more", "page");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "size must be between 1 and " + MAX_PAGE_SIZE, "size");
        }

        String normSpecialty = validateMaxLength(normalizeUpper(specialty), MAX_CODE_LENGTH, "specialty");
        String normCategory = validateEnum(category, VALID_CATEGORIES, "category");
        String normType = validateEnum(type, VALID_TYPES, "type");
        String normProc = validateMaxLength(normalizeUpper(procedureCode), MAX_CODE_LENGTH, "procedureCode");
        String normQuery = validateMaxLength((q == null || q.isBlank()) ? null : q.trim(), MAX_QUERY_LENGTH, "q");

        if (maxCost != null) {
            if (maxCost < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "maxCost must be 0 or more", "maxCost");
            }
            if (normProc == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "procedureCode is required when maxCost is specified", "procedureCode");
            }
        }

        String effectiveSort = normalizeSort(sort, hasLocation, normProc != null);

        Long procedureId = null;
        if (normProc != null) {
            ProcedureRow proc = repo.findProcedureByCode(normProc)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Unknown procedure code: " + normProc, "procedureCode"));
            procedureId = proc.id();
        }

        List<FacilityRow> rows = repo.findFiltered(
                normSpecialty, normCategory, normType, pmjay, emergency, procedureId, normQuery
        );
        if (rows.isEmpty()) {
            return new PageResponse<>(List.of(), page, size, 0);
        }

        List<Long> facilityIds = rows.stream().map(FacilityRow::id).toList();
        Map<Long, List<String>> specialtiesByFacility = repo.findSpecialtiesByFacilityIds(facilityIds);
        Map<Long, PriceRange> pricesByFacility = procedureId == null
                ? Map.of()
                : repo.findPriceRanges(facilityIds, procedureId, true);

        List<FacilitySummary> summaries = rows.stream()
                .map(row -> {
                    Double dist = hasLocation ? GeoUtils.distanceKm(lat, lng, row.lat(), row.lng()) : null;
                    PriceRange price = pricesByFacility.get(row.id());
                    return new FacilitySummary(
                            row.id(),
                            row.name(),
                            row.type(),
                            row.category(),
                            row.city(),
                            row.lat(),
                            row.lng(),
                            dist,
                            specialtiesByFacility.getOrDefault(row.id(), List.of()),
                            row.pmjayEmpanelled(),
                            true, // synthetic per schema V1__schema.sql
                            row.hasEmergency(),
                            row.rating(),
                            row.source(),
                            price != null ? price.low() : null,
                            price != null ? price.high() : null
                    );
                })
                .filter(item -> radiusKm == null || (item.distanceKm() != null && item.distanceKm() <= radiusKm))
                .filter(item -> maxCost == null || (item.priceLow() != null && item.priceLow() <= maxCost))
                .sorted(buildComparator(effectiveSort))
                .toList();

        long total = summaries.size();
        long fromLong = (long) page * size;
        if (fromLong >= total) {
            return new PageResponse<>(List.of(), page, size, total);
        }
        int from = (int) fromLong;
        int to = (int) Math.min((long) from + size, total);
        return new PageResponse<>(summaries.subList(from, to), page, size, total);
    }

    public FacilityDetail getById(long id, Double lat, Double lng) {
        validateFacilityId(id);
        GeoUtils.validateCoordinates(lat, lng);

        FacilityRow row = repo.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Facility not found: " + id, "id"));

        Double distanceKm = lat != null ? GeoUtils.distanceKm(lat, lng, row.lat(), row.lng()) : null;
        List<String> specialties = repo.findSpecialtiesByFacilityIds(List.of(id)).getOrDefault(id, List.of());
        List<DoctorDto> doctors = repo.findDoctorsByFacilityId(id, row.name(), distanceKm);

        return new FacilityDetail(
                row.id(),
                row.name(),
                row.type(),
                row.category(),
                row.city(),
                row.lat(),
                row.lng(),
                distanceKm,
                specialties,
                row.pmjayEmpanelled(),
                true, // synthetic per schema V1__schema.sql
                row.hasEmergency(),
                row.rating(),
                row.source(),
                row.address(),
                null, // phone column is not present in V1__schema.sql
                doctors
        );
    }

    public List<FacilityServiceDto> getServices(long id, String acceptLanguage) {
        validateFacilityId(id);
        if (!repo.existsById(id)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                    "Facility not found: " + id, "id");
        }
        return repo.findServicesByFacilityId(id, LocalizedText.isHindi(acceptLanguage));
    }

    private void validateFacilityId(long id) {
        if (id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "id must be a positive number", "id");
        }
    }

    private String normalizeUpper(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private String validateMaxLength(String value, int maxLength, String field) {
        if (value != null && value.length() > maxLength) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    field + " must be at most " + maxLength + " characters", field);
        }
        return value;
    }

    private String validateEnum(String value, Set<String> allowed, String field) {
        String norm = normalizeUpper(value);
        if (norm == null) {
            return null;
        }
        if (!allowed.contains(norm)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    field + " must be one of " + allowed, field);
        }
        return norm;
    }

    private String normalizeSort(String sort, boolean hasLocation, boolean hasProcedure) {
        if (sort == null || sort.isBlank()) {
            return hasLocation ? "distance" : "name";
        }
        String norm = sort.trim().toLowerCase(Locale.ROOT);
        if (!VALID_SORTS.contains(norm)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "sort must be one of " + VALID_SORTS, "sort");
        }
        if (norm.equals("distance") && !hasLocation) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "lat and lng are required when sorting by distance", "sort");
        }
        if (norm.equals("price") && !hasProcedure) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "procedureCode is required when sorting by price", "sort");
        }
        return norm;
    }

    private Comparator<FacilitySummary> buildComparator(String sort) {
        return switch (sort) {
            case "distance" -> Comparator
                    .comparing(FacilitySummary::distanceKm, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(FacilitySummary::name, String.CASE_INSENSITIVE_ORDER);
            case "rating" -> Comparator
                    .comparing(FacilitySummary::rating, Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()))
                    .thenComparing(FacilitySummary::name, String.CASE_INSENSITIVE_ORDER);
            case "price" -> Comparator
                    .comparing(FacilitySummary::priceLow, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(FacilitySummary::distanceKm, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(FacilitySummary::name, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(FacilitySummary::name, String.CASE_INSENSITIVE_ORDER);
        };
    }
}
