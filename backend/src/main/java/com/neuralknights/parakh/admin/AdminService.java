package com.neuralknights.parakh.admin;

import com.neuralknights.parakh.admin.AdminDtos.AdminFacilityResponse;
import com.neuralknights.parakh.admin.AdminDtos.AdminFacilityUpdateRequest;
import com.neuralknights.parakh.admin.AdminDtos.AdminServiceRequest;
import com.neuralknights.parakh.admin.AdminDtos.AdminServiceResponse;
import com.neuralknights.parakh.admin.AdminDtos.ServicePriceRow;
import com.neuralknights.parakh.audit.AuditService;
import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.common.GeoUtils;
import com.neuralknights.parakh.common.LocalizedText;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityRow;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service implementing admin dashboard data (/admin), facility management (/admin/facility),
 * and service price CRUD (/admin/services) with strict own-facility authorization, validation,
 * hash-chained audit logging, and estimate cache eviction.
 */
@Service
public class AdminService {

    private static final Set<String> VALID_TYPES = Set.of("HOSPITAL", "CLINIC", "DIAGNOSTIC");
    private static final Set<String> VALID_CATEGORIES = Set.of("GOVT", "TRUST", "PRIVATE_STANDARD", "PRIVATE_PREMIUM");
    private static final Set<String> VALID_ROOMS = Set.of("NA", "GENERAL", "SEMI_PRIVATE", "PRIVATE");
    private static final String ESTIMATES_CACHE = "estimates";

    private final AdminRepository repo;
    private final AuditService auditService;
    private final CacheManager cacheManager;

    public AdminService(AdminRepository repo, AuditService auditService, CacheManager cacheManager) {
        this.repo = repo;
        this.auditService = auditService;
        this.cacheManager = cacheManager;
    }

    public AdminFacilityResponse getMyFacility(AuthenticatedUser admin) {
        long facilityId = requireFacilityId(admin);
        return loadFacilityResponse(facilityId);
    }

    @Transactional
    public AdminFacilityResponse updateMyFacility(AuthenticatedUser admin, AdminFacilityUpdateRequest req) {
        long facilityId = requireFacilityId(admin);
        FacilityRow before = repo.findFacilityById(facilityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Assigned facility not found: " + facilityId));

        String type = validateEnum(req.type(), VALID_TYPES, "type");
        String category = validateEnum(req.category(), VALID_CATEGORIES, "category");
        GeoUtils.validateCoordinates(req.lat(), req.lng());

        String name = req.name().trim();
        String city = req.city().trim();
        String address = (req.address() == null || req.address().isBlank()) ? null : req.address().trim();
        List<String> oldSpecialties = repo.findFacilitySpecialties(facilityId);

        List<String> requestedCodes = normalizeSpecialtyCodes(req.specialties());
        Map<String, Long> specialtyIdsByCode = null;
        if (requestedCodes != null) {
            specialtyIdsByCode = repo.findSpecialtyIdsByCodes(requestedCodes);
            for (String code : requestedCodes) {
                if (!specialtyIdsByCode.containsKey(code)) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                            "Unknown specialty code: " + code, "specialties");
                }
            }
        }

        repo.updateFacility(
                facilityId,
                name,
                type,
                category,
                city,
                address,
                req.lat(),
                req.lng(),
                req.pmjayEmpanelled(),
                req.hasEmergency()
        );
        if (specialtyIdsByCode != null) {
            List<Long> orderedIds = requestedCodes.stream().map(specialtyIdsByCode::get).toList();
            repo.replaceFacilitySpecialties(facilityId, orderedIds);
        }

        AdminFacilityResponse after = loadFacilityResponse(facilityId);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("facilityId", facilityId);
        payload.put("before", facilitySnapshot(before, oldSpecialties));
        payload.put("after", facilitySnapshot(after));
        auditService.record(admin.id(), "UPDATE", "facility", facilityId, payload);

        evictEstimatesCache();
        return after;
    }

    public List<AdminServiceResponse> listServices(AuthenticatedUser admin, String acceptLanguage) {
        long facilityId = requireFacilityId(admin);
        boolean hindi = LocalizedText.isHindi(acceptLanguage);
        return repo.findServicesByFacilityId(facilityId).stream()
                .map(row -> toServiceResponse(row, hindi))
                .toList();
    }

    @Transactional
    public AdminServiceResponse createService(AuthenticatedUser admin, AdminServiceRequest req, String acceptLanguage) {
        long facilityId = requireFacilityId(admin);
        String procCode = req.procedureCode().trim().toUpperCase(Locale.ROOT);
        String roomCategory = normalizeRoom(req.roomCategory());
        validatePrices(req.priceLow(), req.priceHigh());
        boolean available = req.available() == null || req.available();

        long procedureId = repo.findProcedureIdByCode(procCode)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Unknown procedure code: " + procCode, "procedureCode"));

        if (repo.existsServiceKey(facilityId, procedureId, roomCategory, null)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Service already exists for " + procCode + " (" + roomCategory + "). Use PUT to update.",
                    "procedureCode");
        }

        long id;
        try {
            id = repo.insertService(facilityId, procedureId, roomCategory, req.priceLow(), req.priceHigh(), available);
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Service already exists for " + procCode + " (" + roomCategory + "). Use PUT to update.",
                    "procedureCode");
        }
        ServicePriceRow saved = repo.findServiceById(id)
                .orElseThrow(() -> new IllegalStateException("Saved service not found: " + id));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("facilityId", facilityId);
        payload.put("after", serviceSnapshot(saved));
        auditService.record(admin.id(), "CREATE", "service_price", id, payload);

        evictEstimatesCache();
        return toServiceResponse(saved, LocalizedText.isHindi(acceptLanguage));
    }

    @Transactional
    public AdminServiceResponse updateService(
            AuthenticatedUser admin,
            long id,
            AdminServiceRequest req,
            String acceptLanguage
    ) {
        long facilityId = requireFacilityId(admin);
        validateServiceId(id);

        ServicePriceRow before = repo.findServiceById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Service not found: " + id, "id"));
        if (!before.facilityId().equals(facilityId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "You can only manage services for your own facility");
        }

        String procCode = req.procedureCode().trim().toUpperCase(Locale.ROOT);
        String roomCategory = normalizeRoom(req.roomCategory());
        validatePrices(req.priceLow(), req.priceHigh());
        boolean available = req.available() == null ? before.available() : req.available();

        long procedureId = repo.findProcedureIdByCode(procCode)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Unknown procedure code: " + procCode, "procedureCode"));

        if (repo.existsServiceKey(facilityId, procedureId, roomCategory, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Another service row already exists for " + procCode + " (" + roomCategory + ")",
                    "procedureCode");
        }

        try {
            int updated = repo.updateService(id, facilityId, procedureId, roomCategory, req.priceLow(), req.priceHigh(), available);
            if (updated == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Service not found: " + id, "id");
            }
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Another service row already exists for " + procCode + " (" + roomCategory + ")",
                    "procedureCode");
        }
        ServicePriceRow after = repo.findServiceById(id)
                .orElseThrow(() -> new IllegalStateException("Updated service not found: " + id));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("facilityId", facilityId);
        payload.put("before", serviceSnapshot(before));
        payload.put("after", serviceSnapshot(after));
        auditService.record(admin.id(), "UPDATE", "service_price", id, payload);

        evictEstimatesCache();
        return toServiceResponse(after, LocalizedText.isHindi(acceptLanguage));
    }

    @Transactional
    public void deleteService(AuthenticatedUser admin, long id) {
        long facilityId = requireFacilityId(admin);
        validateServiceId(id);

        ServicePriceRow before = repo.findServiceById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Service not found: " + id, "id"));
        if (!before.facilityId().equals(facilityId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "You can only manage services for your own facility");
        }

        int deleted = repo.deleteService(id, facilityId);
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                    "Service not found: " + id, "id");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("facilityId", facilityId);
        payload.put("before", serviceSnapshot(before));
        auditService.record(admin.id(), "DELETE", "service_price", id, payload);

        evictEstimatesCache();
    }

    private AdminFacilityResponse loadFacilityResponse(long facilityId) {
        FacilityRow row = repo.findFacilityById(facilityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Assigned facility not found: " + facilityId));
        List<String> specialties = repo.findFacilitySpecialties(facilityId);
        long serviceCount = repo.countServices(facilityId);
        OffsetDateTime lastUpdate = repo.findLastPriceUpdate(facilityId);

        return new AdminFacilityResponse(
                row.id(),
                row.name(),
                row.type(),
                row.category(),
                row.city(),
                row.address(),
                row.lat(),
                row.lng(),
                row.pmjayEmpanelled(),
                true, // synthetic per schema V1__schema.sql
                row.hasEmergency(),
                row.rating(),
                row.source(),
                specialties,
                serviceCount,
                lastUpdate
        );
    }

    private long requireFacilityId(AuthenticatedUser admin) {
        if (admin == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
        }
        if (admin.facilityId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "No facility is assigned to this admin account");
        }
        return admin.facilityId();
    }

    private void validateServiceId(long id) {
        if (id <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "id must be a positive number", "id");
        }
    }

    private String validateEnum(String raw, Set<String> allowed, String field) {
        String norm = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(norm)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    field + " must be one of " + allowed, field);
        }
        return norm;
    }

    private String normalizeRoom(String raw) {
        if (raw == null || raw.isBlank()) {
            return "NA";
        }
        return validateEnum(raw, VALID_ROOMS, "roomCategory");
    }

    private void validatePrices(long priceLow, long priceHigh) {
        if (priceLow < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "priceLow must be 0 or more", "priceLow");
        }
        if (priceHigh < priceLow) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "priceHigh must be greater than or equal to priceLow", "priceHigh");
        }
    }

    private List<String> normalizeSpecialtyCodes(List<String> rawCodes) {
        if (rawCodes == null) {
            return null;
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String code : rawCodes) {
            if (code == null || code.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "specialty codes must not be blank", "specialties");
            }
            unique.add(code.trim().toUpperCase(Locale.ROOT));
        }
        return List.copyOf(unique);
    }

    private AdminServiceResponse toServiceResponse(ServicePriceRow row, boolean hindi) {
        String name = (hindi && row.nameHi() != null && !row.nameHi().isBlank()) ? row.nameHi() : row.nameEn();
        return new AdminServiceResponse(
                row.id(),
                row.procedureCode(),
                name,
                row.roomCategory(),
                row.priceLow(),
                row.priceHigh(),
                row.available(),
                row.synthetic(),
                row.updatedAt()
        );
    }

    private Map<String, Object> serviceSnapshot(ServicePriceRow row) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("procedureCode", row.procedureCode());
        m.put("roomCategory", row.roomCategory());
        m.put("priceLow", row.priceLow());
        m.put("priceHigh", row.priceHigh());
        m.put("available", row.available());
        return m;
    }

    private Map<String, Object> facilitySnapshot(FacilityRow row, List<String> specialties) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", row.name());
        m.put("type", row.type());
        m.put("category", row.category());
        m.put("city", row.city());
        m.put("address", row.address());
        m.put("lat", row.lat());
        m.put("lng", row.lng());
        m.put("pmjayEmpanelled", row.pmjayEmpanelled());
        m.put("hasEmergency", row.hasEmergency());
        m.put("specialties", specialties);
        return m;
    }

    private Map<String, Object> facilitySnapshot(AdminFacilityResponse row) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", row.name());
        m.put("type", row.type());
        m.put("category", row.category());
        m.put("city", row.city());
        m.put("address", row.address());
        m.put("lat", row.lat());
        m.put("lng", row.lng());
        m.put("pmjayEmpanelled", row.pmjayEmpanelled());
        m.put("hasEmergency", row.hasEmergency());
        m.put("specialties", row.specialties());
        return m;
    }

    private void evictEstimatesCache() {
        Cache cache = cacheManager.getCache(ESTIMATES_CACHE);
        if (cache != null) {
            cache.clear();
        }
    }
}
