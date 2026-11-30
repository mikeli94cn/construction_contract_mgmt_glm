package com.ccm.identity.api;

import com.ccm.identity.api.dto.AuthDtos.LoginRequest;
import com.ccm.identity.api.dto.AuthDtos.MeResponse;
import com.ccm.identity.api.dto.AuthDtos.RefreshRequest;
import com.ccm.identity.api.dto.AuthDtos.TokenResponse;
import com.ccm.identity.application.AuthService;
import com.ccm.shared.security.CurrentUser;
import com.ccm.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Authentication endpoints (public login/refresh, authenticated profile). */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Login with username and password", operationId = "login")
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @Operation(summary = "Exchange a refresh token for new tokens", operationId = "refreshToken")
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    @Operation(summary = "Current user profile and roles", operationId = "me")
    @GetMapping("/me")
    public ResponseEntity<MeResponse> me(Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return ResponseEntity.ok(authService.me(current));
    }
}
