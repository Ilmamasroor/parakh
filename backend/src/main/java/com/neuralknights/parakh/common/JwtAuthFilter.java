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
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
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

    private final SecretKey key;
    private final JdbcTemplate db;

    public JwtAuthFilter(@Value("${app.jwt-secret}") String secret, JdbcTemplate db) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.db = db;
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
