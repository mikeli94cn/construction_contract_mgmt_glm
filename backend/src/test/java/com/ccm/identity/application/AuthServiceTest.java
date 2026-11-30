package com.ccm.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.ccm.identity.api.dto.AuthDtos.LoginRequest;
import com.ccm.identity.api.dto.AuthDtos.MeResponse;
import com.ccm.identity.api.dto.AuthDtos.RefreshRequest;
import com.ccm.identity.api.dto.AuthDtos.TokenResponse;
import com.ccm.identity.domain.Organization;
import com.ccm.identity.domain.Role;
import com.ccm.identity.domain.User;
import com.ccm.identity.domain.UserRepository;
import com.ccm.identity.domain.UserStatus;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.UnauthorizedException;
import com.ccm.shared.security.CurrentUser;
import com.ccm.shared.security.JwtProperties;
import com.ccm.shared.security.JwtService;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Unit tests of the login/refresh/me use cases with mocked persistence.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    private static final String SECRET = "unit-test-secret-key-with-32-bytes-min!!";

    @Mock
    private UserRepository users;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private User adminUser;

    @Mock
    private Organization organization;

    @Mock
    private Role adminRole;

    private AuthService authService;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(new JwtProperties(SECRET, 30, 7, "ccm"));
        authService = new AuthService(users, passwordEncoder, jwtService);
        when(adminUser.getId()).thenReturn(42L);
        when(adminUser.getUsername()).thenReturn("admin");
        when(adminUser.getOrganization()).thenReturn(organization);
        when(organization.getId()).thenReturn(7L);
        when(adminRole.getCode()).thenReturn("ADMIN");
    }

    @Test
    void loginWithValidCredentialsIssuesTokens() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(adminUser));
        when(adminUser.isActive()).thenReturn(true);
        when(adminUser.getPasswordHash()).thenReturn("$hash$");
        when(adminUser.getRoles()).thenReturn(Set.of(adminRole));
        when(passwordEncoder.matches("secret-pw", "$hash$")).thenReturn(true);

        TokenResponse response = authService.login(new LoginRequest("admin", "secret-pw"));

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(30 * 60L);
    }

    @Test
    void loginWithUnknownUserIsInvalidCredentials() {
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("ghost", "x")))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.INVALID_CREDENTIALS));
    }

    @Test
    void loginWithWrongPasswordIsInvalidCredentials() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(adminUser));
        when(adminUser.isActive()).thenReturn(true);
        when(adminUser.getPasswordHash()).thenReturn("$hash$");
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("admin", "wrong")))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.INVALID_CREDENTIALS));
    }

    @Test
    void loginWithInactiveAccountIsInvalidCredentials() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(adminUser));
        when(adminUser.isActive()).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("admin", "x")))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.INVALID_CREDENTIALS));
    }

    @Test
    void refreshWithValidRefreshTokenIssuesNewAccessToken() {
        String refresh = jwtService.createRefreshToken(42L, "admin");
        when(users.findById(42L)).thenReturn(Optional.of(adminUser));
        when(adminUser.isActive()).thenReturn(true);
        when(adminUser.getRoles()).thenReturn(Set.of(adminRole));

        TokenResponse response = authService.refresh(new RefreshRequest(refresh));

        assertThat(response.accessToken()).isNotBlank();
        assertThat(jwtService.parse(response.accessToken(), JwtService.TYPE_ACCESS).userId())
                .isEqualTo(42L);
    }

    @Test
    void refreshWithAccessTokenIsRejected() {
        String access = jwtService.createAccessToken(42L, "admin", 7L, java.util.List.of("ADMIN"));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(access)))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void meReturnsProfileWithRoles() {
        when(users.findById(42L)).thenReturn(Optional.of(adminUser));
        when(adminUser.getFullName()).thenReturn("System Administrator");
        when(adminUser.getEmail()).thenReturn("admin@example.com");
        when(adminUser.getPhone()).thenReturn(null);
        when(adminUser.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(organization.getName()).thenReturn("Headquarters");
        when(adminUser.getRoles()).thenReturn(Set.of(adminRole));

        MeResponse me = authService.me(new CurrentUser(42L, "admin", 7L, java.util.List.of("ADMIN")));

        assertThat(me.username()).isEqualTo("admin");
        assertThat(me.organizationName()).isEqualTo("Headquarters");
        assertThat(me.roles()).containsExactly("ADMIN");
    }
}
