package com.neuralknights.parakh.auth;

import com.neuralknights.parakh.common.JwtAuthFilter;
import io.jsonwebtoken.Jwts;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Issues tokens that JwtAuthFilter accepts: HS256 with app.jwt-secret, subject = user id.
 * The key is built with the filter's own validation, so a weak secret fails the same way everywhere.
 */
@Service
public class JwtService {

    public static final long TTL_SECONDS = 86_400;

    private final SecretKey key;

    public JwtService(@Value("${app.jwt-secret}") String secret) {
        this.key = JwtAuthFilter.validateAndBuildKey(secret);
    }

    public String issue(UserRepository.UserRow user) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(String.valueOf(user.id()))
                .claim("email", user.email())
                .claim("role", user.role())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(TTL_SECONDS)));
        if (user.facilityId() != null) builder.claim("facilityId", user.facilityId());
        return builder.signWith(key, Jwts.SIG.HS256).compact();
    }

    SecretKey key() { return key; }
}
