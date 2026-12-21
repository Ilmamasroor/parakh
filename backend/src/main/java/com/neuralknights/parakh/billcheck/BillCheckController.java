package com.neuralknights.parakh.billcheck;

import com.neuralknights.parakh.billcheck.BillCheckDtos.*;
import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.common.LocalizedText;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/bill-checks")
public class BillCheckController {

    private final BillCheckService service;

    public BillCheckController(BillCheckService service) {
        this.service = service;
    }

    /** Public; saved to the user's history when a token is sent. */
    @PostMapping
    public BillCheckResponse check(@Valid @RequestBody BillCheckRequest req,
                                   @AuthenticationPrincipal AuthenticatedUser user,
                                   @RequestHeader(value = "Accept-Language", required = false) String lang) {
        return service.check(req, user, LocalizedText.isHindi(lang));
    }

    /** Own bill checks only; anyone else's id returns 404. */
    @GetMapping("/{id}")
    public BillCheckResponse get(@PathVariable long id, @AuthenticationPrincipal AuthenticatedUser user,
                                 @RequestHeader(value = "Accept-Language", required = false) String lang) {
        return service.get(id, user, LocalizedText.isHindi(lang));
    }
}
