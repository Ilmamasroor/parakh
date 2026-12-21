package com.neuralknights.parakh.audit;

import com.neuralknights.parakh.audit.AuditDtos.AuditResponse;
import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin endpoint for the tamper-evident audit trail (/admin/audit). */
@RestController
@RequestMapping("/api/v1/admin/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public AuditResponse getAudit(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @RequestParam(defaultValue = "true") boolean verify
    ) {
        if (admin == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
        }
        if (admin.facilityId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "No facility is assigned to this admin account");
        }
        return auditService.listForAdmin(admin.facilityId(), admin.id(), verify);
    }
}
