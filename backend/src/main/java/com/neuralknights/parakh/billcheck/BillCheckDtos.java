package com.neuralknights.parakh.billcheck;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class BillCheckDtos {
    private BillCheckDtos() {}

    public record LineIn(@NotBlank @Size(max = 300) String text, @NotNull @Min(1) @Max(100_000_000) Long amount) {}

    public record BillCheckRequest(
            Long facilityId,
            @Pattern(regexp = "GOVT|TRUST|PRIVATE_STANDARD|PRIVATE_PREMIUM",
                    message = "must be GOVT, TRUST, PRIVATE_STANDARD or PRIVATE_PREMIUM") String hospitalCategory,
            @NotEmpty @Size(max = 60, message = "must have 1 to 60 lines") List<@Valid LineIn> items) {}

    public record LineOut(String text, long amount, String matchedCode, String matchedName, Long benchmarkLow,
                          Long benchmarkHigh, String status, String question) {}

    public record Summary(int fair, int high, int veryHigh, int unknown, long possibleExtra) {}

    public record BillCheckResponse(long id, String hospitalCategory, long totalBilled, boolean fallback,
                                    List<LineOut> items, Summary summary, String note) {}

    /** What the LLM returns: for each line number, a catalog code or null. */
    public record LlmMapping(List<LlmLine> lines) {}

    public record LlmLine(int index, String code) {}
}
