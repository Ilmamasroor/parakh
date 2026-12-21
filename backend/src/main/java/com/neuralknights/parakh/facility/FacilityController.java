package com.neuralknights.parakh.facility;

import com.neuralknights.parakh.common.PageResponse;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityDetail;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityServiceDto;
import com.neuralknights.parakh.facility.FacilityDtos.FacilitySummary;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoints for Discover (/discover) and Facility Detail (/facility/:id). */
@RestController
@RequestMapping("/api/v1/facilities")
public class FacilityController {

    private final FacilityService service;

    public FacilityController(FacilityService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<FacilitySummary> search(
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(required = false) String specialty,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Boolean pmjay,
            @RequestParam(required = false) Boolean emergency,
            @RequestParam(required = false) String procedureCode,
            @RequestParam(required = false) Long maxCost,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return service.search(
                lat, lng, radiusKm, specialty, category, type,
                pmjay, emergency, procedureCode, maxCost, q, sort, page, size
        );
    }

    @GetMapping("/{id}")
    public FacilityDetail getById(
            @PathVariable long id,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng
    ) {
        return service.getById(id, lat, lng);
    }

    @GetMapping("/{id}/services")
    public List<FacilityServiceDto> getServices(
            @PathVariable long id,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return service.getServices(id, acceptLanguage);
    }
}
