package com.neuralknights.parakh.common;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Validates Bearer JWT tokens signed with app.jwt-secret and resolves the live user record
 * (role and assigned facility_id) from the database.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final int MIN_SECRET_BYTES = 32;
    private static final int MIN_DISTINCT_CHARS = 8;
    private static final Set<String> KNOWN_PLACEHOLDERS = Set.of(
            "change-me-in-env-at-least-32-characters",
            "your-secret-key-change-me-at-least-32-chars",
            "replace-with-a-secure-random-secret-key",
            "your-jwt-secret-must-be-at-least-32-bytes",
            "super-secret-jwt-key-change-in-production",
            "default-jwt-secret-change-me-in-production"
    );
    private static final List<String> PLACEHOLDER_PREFIXES = List.of(
            "change-me",
            "changeme",
            "replace-me",
            "replace-with-",
            "placeholder",
            "your-secret",
            "your_secret",
            "your-jwt-secret",
            "set-in-env"
    );

    private final SecretKey key;
    private final JdbcTemplate db;

    public JwtAuthFilter(@Value("${app.jwt-secret}") String secret, JdbcTemplate db) {
        this.key = validateAndBuildKey(secret);
        this.db = db;
    }

    /**
     * Validates that the configured JWT signing secret is present, strong enough for HS256,
     * and not a known placeholder. Never includes the secret value in error messages.
     */
    public static SecretKey validateAndBuildKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "app.jwt-secret (JWT_SECRET) must be configured and non-blank");
        }
        String trimmed = secret.trim();
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (trimmed.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES
                || keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "app.jwt-secret (JWT_SECRET) must be at least 32 bytes for HS256");
        }
        String normalized = trimmed.toLowerCase(Locale.ROOT);
        boolean isPlaceholder = KNOWN_PLACEHOLDERS.contains(normalized)
                || PLACEHOLDER_PREFIXES.stream().anyMatch(normalized::startsWith);
        if (isPlaceholder) {
            throw new IllegalStateException(
                    "app.jwt-secret (JWT_SECRET) must not use a known placeholder value");
        }
        if (trimmed.codePoints().distinct().count() < MIN_DISTINCT_CHARS) {
            throw new IllegalStateException(
                    "app.jwt-secret (JWT_SECRET) is too weak (insufficient character variety)");
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            if (!token.isEmpty() && SecurityContextHolder.getContext().getAuthentication() == null) {
                try {
                    Claims claims = Jwts.parser()
                            .verifyWith(key)
                            .build()
                            .parseSignedClaims(token)
                            .getPayload();
                    AuthenticatedUser user = resolveUser(claims);
                    if (user != null) {
                        var auth = new UsernamePasswordAuthenticationToken(
                                user,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_" + user.role()))
                        );
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                } catch (JwtException | IllegalArgumentException e) {
                    SecurityContextHolder.clearContext();
                } catch (DataAccessException e) {
                    SecurityContextHolder.clearContext();
                    log.error("Database failure while validating bearer token ({})", e.getClass().getSimpleName());
                    response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                    response.setContentType("application/json");
                    response.getWriter().write(
                            "{\"error\":{\"code\":\"SERVICE_UNAVAILABLE\",\"message\":\"Authentication service temporarily unavailable\"}}"
                    );
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }

    private AuthenticatedUser resolveUser(Claims claims) {
        String subject = claims.getSubject();
        if (subject == null || subject.isBlank()) {
            return null;
        }
        List<AuthenticatedUser> rows;
        if (subject.contains("@")) {
            rows = db.query(
                    "SELECT id, email, role, facility_id FROM users WHERE LOWER(email) = LOWER(?)",
                    (rs, n) -> new AuthenticatedUser(
                            rs.getLong("id"),
                            rs.getString("email"),
                            rs.getString("role"),
                            rs.getObject("facility_id", Long.class)
                    ),
                    subject
            );
        } else {
            long userId;
            try {
                userId = Long.parseLong(subject);
            } catch (NumberFormatException e) {
                return null;
            }
            rows = db.query(
                    "SELECT id, email, role, facility_id FROM users WHERE id = ?",
                    (rs, n) -> new AuthenticatedUser(
                            rs.getLong("id"),
                            rs.getString("email"),
                            rs.getString("role"),
                            rs.getObject("facility_id", Long.class)
                    ),
                    userId
            );
        }
        return rows.isEmpty() ? null : rows.get(0);
    }
}
