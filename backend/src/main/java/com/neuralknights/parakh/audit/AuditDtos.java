package com.neuralknights.parakh.audit;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** DTOs matching the Parakh API contract for GET /api/v1/admin/audit. */
public final class AuditDtos {

    private AuditDtos() {}

    public record AuditItemDto(
            Long id,
            String action,
            String entity,
            Long entityId,
            String by,
            OffsetDateTime at,
            Map<String, Object> payload,
            String hash,
            String prevHash
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AuditResponse(
            Boolean chainValid,
            List<AuditItemDto> items
    ) {}

    /** Internal full audit row projection used for hash-chain verification. */
    public record AuditRow(
            Long id,
            Long userId,
            String userEmail,
            String action,
            String entity,
            Long entityId,
            String payloadJson,
            String prevHash,
            String hash,
            OffsetDateTime createdAt
    ) {}
}
