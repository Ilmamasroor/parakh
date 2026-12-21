package com.neuralknights.parakh.compare;

import com.neuralknights.parakh.compare.CompareDtos.CompareRequest;
import com.neuralknights.parakh.compare.CompareDtos.CompareResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoint for Compare (/compare). */
@RestController
@RequestMapping("/api/v1/compare")
public class CompareController {

    private final CompareService service;

    public CompareController(CompareService service) {
        this.service = service;
    }

    @PostMapping
    public CompareResponse compare(
            @Valid @RequestBody CompareRequest request,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return service.compare(request, acceptLanguage);
    }
}
