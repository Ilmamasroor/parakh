package com.neuralknights.parakh.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 160) String email,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String password,
            @Pattern(regexp = "en|hi", message = "must be en or hi") String language) {}

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

    public record UserDto(Long id, String email, String role, String language, Long facilityId) {
        static UserDto of(UserRepository.UserRow u) {
            return new UserDto(u.id(), u.email(), u.role(), u.language(), u.facilityId());
        }
    }

    public record AuthResponse(String token, long expiresIn, UserDto user) {}

    public record ProfileRequest(
            Boolean consent,
            @Pattern(regexp = "0-17|18-39|40-59|60\\+", message = "must be 0-17, 18-39, 40-59 or 60+") String ageBand,
            @Size(max = 60) String homeCity,
            Boolean hasPmjayCard,
            @Size(max = 500) String conditionsNote) {}

    public record ProfileResponse(String ageBand, String homeCity, Boolean hasPmjayCard, String conditionsNote,
                                  OffsetDateTime consentAt) {}

    public record MeResponse(UserDto user, ProfileResponse profile) {}
}
