package com.ccm.identity.application;

import com.ccm.identity.api.dto.AuthDtos.LoginRequest;
import com.ccm.identity.api.dto.AuthDtos.MeResponse;
import com.ccm.identity.api.dto.AuthDtos.RefreshRequest;
import com.ccm.identity.api.dto.AuthDtos.TokenResponse;
import com.ccm.identity.domain.User;
import com.ccm.identity.domain.UserRepository;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.NotFoundException;
import com.ccm.shared.error.UnauthorizedException;
import com.ccm.shared.security.JwtService;
import com.ccm.shared.security.JwtService.ParsedToken;
import com.ccm.shared.security.CurrentUser;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authentication use cases (decision A6): username/password login issuing an access +
 * refresh JWT, refresh, and current-profile lookup. Credential failures always return
 * the same stable {@code INVALID_CREDENTIALS} error to avoid username probing.
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        User user = users.findByUsername(request.username().trim())
                .orElseThrow(this::invalidCredentials);
        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        return issueTokens(user);
    }

    @Transactional(readOnly = true)
    public TokenResponse refresh(RefreshRequest request) {
        ParsedToken parsed = jwtService.parse(request.refreshToken(), JwtService.TYPE_REFRESH);
        User user = users.findById(parsed.userId()).orElseThrow(this::invalidCredentials);
        if (!user.isActive()) {
            throw new UnauthorizedException(ErrorCodes.INVALID_CREDENTIALS, "Account is not active");
        }
        return issueTokens(user);
    }

    @Transactional(readOnly = true)
    public MeResponse me(CurrentUser current) {
        User user = users.findById(current.userId())
                .orElseThrow(() -> new NotFoundException("User", current.userId()));
        return toMe(user);
    }

    private TokenResponse issueTokens(User user) {
        List<String> roles = user.getRoles().stream().map(r -> r.getCode()).sorted().toList();
        String access = jwtService.createAccessToken(user.getId(), user.getUsername(),
                user.getOrganization().getId(), roles);
        String refresh = jwtService.createRefreshToken(user.getId(), user.getUsername());
        return new TokenResponse(access, refresh, "Bearer", jwtService.accessTokenTtl().toSeconds());
    }

    private static MeResponse toMe(User user) {
        List<String> roles = user.getRoles().stream().map(r -> r.getCode()).sorted().toList();
        return new MeResponse(user.getId(), user.getUsername(), user.getFullName(), user.getEmail(),
                user.getPhone(), user.getStatus().name(), user.getOrganization().getId(),
                user.getOrganization().getName(), roles);
    }

    private UnauthorizedException invalidCredentials() {
        return new UnauthorizedException(ErrorCodes.INVALID_CREDENTIALS, "Invalid username or password");
    }
}
