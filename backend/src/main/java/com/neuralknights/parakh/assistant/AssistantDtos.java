package com.neuralknights.parakh.assistant;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class AssistantDtos {
    private AssistantDtos() {}

    public record MessageRequest(
            Long sessionId,
            @NotBlank @Size(max = 1000, message = "must be at most 1000 characters") String message,
            @Pattern(regexp = "en|hi", message = "must be en or hi") String language,
            @DecimalMin("-90") @DecimalMax("90") Double lat,
            @DecimalMin("-180") @DecimalMax("180") Double lng) {}

    public record SpecialtyRef(String code, String name) {}

    public record NearbyEmergency(long id, String name, double distanceKm, double lat, double lng, String phone) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MessageResponse(long sessionId, boolean emergency, boolean fallback, String reply,
                                  List<SpecialtyRef> specialties, List<String> suggestedActions,
                                  String callNumber, String helpline, List<NearbyEmergency> nearestEmergency) {}

    /** Structured answer from the LLM. */
    public record LlmAnswer(boolean emergency, String reply, List<String> specialtyCodes) {}
}
