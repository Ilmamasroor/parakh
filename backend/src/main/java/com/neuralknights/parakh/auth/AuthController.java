package com.neuralknights.parakh.auth;

import com.neuralknights.parakh.auth.AuthDtos.*;
import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/auth/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @GetMapping({"/me", "/auth/me"})
    public MeResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return auth.me(require(user).id());
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteMe(@AuthenticationPrincipal AuthenticatedUser user) {
        auth.deleteMe(require(user).id());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/profile")
    public ResponseEntity<ProfileResponse> getProfile(@AuthenticationPrincipal AuthenticatedUser user) {
        var p = auth.profile(require(user).id());
        return p == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(p);
    }

    @PutMapping("/me/profile")
    public ProfileResponse putProfile(@AuthenticationPrincipal AuthenticatedUser user,
                                      @Valid @RequestBody ProfileRequest req) {
        return auth.saveProfile(require(user).id(), req);
    }

    @DeleteMapping("/me/profile")
    public ResponseEntity<Void> deleteProfile(@AuthenticationPrincipal AuthenticatedUser user) {
        auth.deleteProfile(require(user).id());
        return ResponseEntity.noContent().build();
    }

    static AuthenticatedUser require(AuthenticatedUser user) {
        if (user == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
        return user;
    }
}
