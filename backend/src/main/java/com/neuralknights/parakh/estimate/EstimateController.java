package com.neuralknights.parakh.estimate;

import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.common.LocalizedText;
import com.neuralknights.parakh.estimate.EstimateDtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Public; when a token is sent the estimate is saved to that user's history. */
@RestController
@RequestMapping("/api/v1/estimates")
public class EstimateController {

    private final EstimateService estimates;

    public EstimateController(EstimateService estimates) {
        this.estimates = estimates;
    }

    @PostMapping
    public EstimateResponse estimate(@Valid @RequestBody EstimateRequest req,
                                     @AuthenticationPrincipal AuthenticatedUser user,
                                     @RequestHeader(value = "Accept-Language", required = false) String lang) {
        return estimates.estimate(req, user, LocalizedText.isHindi(lang));
    }

    @PostMapping("/{id}/true-cost")
    public TrueCostResponse trueCost(@PathVariable long id, @Valid @RequestBody TrueCostRequest req,
                                     @AuthenticationPrincipal AuthenticatedUser user,
                                     @RequestHeader(value = "Accept-Language", required = false) String lang) {
        return estimates.trueCost(id, req, user, LocalizedText.isHindi(lang));
    }
}
