package com.neuralknights.parakh.common;

/** Authenticated user placed in SecurityContext by JwtAuthFilter. */
public record AuthenticatedUser(
        Long id,
        String email,
        String role,
        Long facilityId
) {}
