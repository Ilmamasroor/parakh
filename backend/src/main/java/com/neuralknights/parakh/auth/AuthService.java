package com.neuralknights.parakh.auth;

import com.neuralknights.parakh.auth.AuthDtos.*;
import com.neuralknights.parakh.common.ApiException;
import java.time.ZoneId;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    /** Checked when the email is unknown, so a wrong email and a wrong password take the same time. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.emailExists(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists", "email");
        }
        String language = req.language() == null ? "en" : req.language();
        try {
            var user = users.insert(email, encoder.encode(req.password()), "PATIENT", null, language);
            return new AuthResponse(jwt.issue(user), JwtService.TTL_SECONDS, UserDto.of(user));
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists", "email");
        }
    }

    public AuthResponse login(LoginRequest req) {
        var user = users.findByEmail(req.email().trim()).orElse(null);
        boolean ok = encoder.matches(req.password(), user != null ? user.passwordHash() : dummyHash);
        if (user == null || !ok) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Email or password is incorrect");
        }
        return new AuthResponse(jwt.issue(user), JwtService.TTL_SECONDS, UserDto.of(user));
    }

    public MeResponse me(long userId) {
        var user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Account not found"));
        return new MeResponse(UserDto.of(user), profile(userId));
    }

    public ProfileResponse profile(long userId) {
        return users.findProfile(userId).map(p -> new ProfileResponse(p.ageBand(), p.homeCity(), p.hasPmjayCard(),
                p.conditionsNote(), p.consentAt() == null ? null : p.consentAt().toInstant().atZone(IST).toOffsetDateTime()))
                .orElse(null);
    }

    @Transactional
    public ProfileResponse saveProfile(long userId, ProfileRequest req) {
        if (req.consent() == null || !req.consent()) {
            throw new ApiException(HttpStatus.CONFLICT, "CONSENT_REQUIRED",
                    "Please agree to store your health profile before saving it", "consent");
        }
        users.upsertProfile(userId, req.ageBand(), blankToNull(req.homeCity()), req.hasPmjayCard(),
                blankToNull(req.conditionsNote()));
        return profile(userId);
    }

    public void deleteProfile(long userId) {
        users.deleteProfile(userId);
    }

    /** Deletes the user; estimates, plans, chats, bill checks and reviews go with it (ON DELETE CASCADE). */
    @Transactional
    public void deleteMe(long userId) {
        users.delete(userId);
    }

    private static String blankToNull(String v) { return v == null || v.isBlank() ? null : v.trim(); }
}
