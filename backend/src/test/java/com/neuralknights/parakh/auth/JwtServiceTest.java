package com.neuralknights.parakh.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.neuralknights.parakh.common.JwtAuthFilter;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

/** Tokens we issue must be exactly what Mubashshira's JwtAuthFilter accepts. */
class JwtServiceTest {

    private static final String SECRET = "Q7mX2pL9vR4tN8wK3zB6cF1hJ5dG0sYa";

    @Test
    void tokenParsesWithTheFilterKeyAndCarriesTheAgreedClaims() {
        var jwt = new JwtService(SECRET);
        String token = jwt.issue(new UserRepository.UserRow(12L, "ramesh@example.com", "x", "ADMIN", 41L, "hi"));
        var claims = Jwts.parser().verifyWith(JwtAuthFilter.validateAndBuildKey(SECRET)).build()
                .parseSignedClaims(token).getPayload();
        assertEquals("12", claims.getSubject());
        assertEquals("ADMIN", claims.get("role", String.class));
        assertEquals("ramesh@example.com", claims.get("email", String.class));
        assertEquals(41L, claims.get("facilityId", Number.class).longValue());
        long ttl = (claims.getExpiration().getTime() - claims.getIssuedAt().getTime()) / 1000;
        assertEquals(JwtService.TTL_SECONDS, ttl);
    }

    @Test
    void weakSecretIsRejectedLikeTheFilterDoes() {
        assertThrows(IllegalStateException.class, () -> new JwtService("change-me-in-env-at-least-32-characters"));
    }
}
