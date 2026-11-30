package com.ccm.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ccm.shared.error.UnauthorizedException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for token issuance and validation (no Spring context).
 */
class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-with-32-bytes-min!!";

    private JwtService jwtService() {
        return new JwtService(new JwtProperties(SECRET, 30, 7, "ccm"));
    }

    private static final long USER_ID = 42L;
    private static final long ORG_ID = 7L;
    private static final List<String> ROLES = List.of("ADMIN", "VIEWER");

    @Test
    void accessTokenRoundTripKeepsAllClaims() {
        JwtService service = jwtService();
        String token = service.createAccessToken(USER_ID, "admin", ORG_ID, ROLES);

        JwtService.ParsedToken parsed = service.parse(token, JwtService.TYPE_ACCESS);

        assertThat(parsed.userId()).isEqualTo(USER_ID);
        assertThat(parsed.username()).isEqualTo("admin");
        assertThat(parsed.organizationId()).isEqualTo(ORG_ID);
        assertThat(parsed.roles()).containsExactlyInAnyOrderElementsOf(ROLES);
        assertThat(parsed.type()).isEqualTo(JwtService.TYPE_ACCESS);
    }

    @Test
    void refreshTokenHasRefreshTypeAndNoRoles() {
        JwtService service = jwtService();
        String token = service.createRefreshToken(USER_ID, "admin");

        JwtService.ParsedToken parsed = service.parse(token, JwtService.TYPE_REFRESH);

        assertThat(parsed.userId()).isEqualTo(USER_ID);
        assertThat(parsed.roles()).isEmpty();
        assertThat(parsed.type()).isEqualTo(JwtService.TYPE_REFRESH);
    }

    @Test
    void refreshTokenIsRejectedWhenAnAccessTokenIsExpected() {
        JwtService service = jwtService();
        String token = service.createRefreshToken(USER_ID, "admin");

        assertThatThrownBy(() -> service.parse(token, JwtService.TYPE_ACCESS))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService service = jwtService();
        String token = service.createAccessToken(USER_ID, "admin", ORG_ID, ROLES);
        String tampered = token.substring(0, token.length() - 4) + "AAAA";

        assertThatThrownBy(() -> service.parse(tampered, JwtService.TYPE_ACCESS))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void expiredTokenIsRejectedWithTokenExpiredCode() throws Exception {
        JwtService service = jwtService();
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("admin")
                .issuer("ccm")
                .claim(JwtService.CLAIM_USER_ID, USER_ID)
                .claim(JwtService.CLAIM_TYPE, JwtService.TYPE_ACCESS)
                .expirationTime(Date.from(now.minusSeconds(60)))
                .build();
        SignedJWT expired = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).build(), claims);
        expired.sign(new MACSigner(SECRET.getBytes()));

        assertThatThrownBy(() -> service.parse(expired.serialize(), JwtService.TYPE_ACCESS))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("TOKEN_EXPIRED"));
    }

    @Test
    void wrongIssuerIsRejected() throws Exception {
        JwtService service = jwtService();
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("admin")
                .issuer("someone-else")
                .claim(JwtService.CLAIM_USER_ID, USER_ID)
                .claim(JwtService.CLAIM_TYPE, JwtService.TYPE_ACCESS)
                .expirationTime(Date.from(now.plusSeconds(60)))
                .build();
        SignedJWT forged = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).build(), claims);
        forged.sign(new MACSigner(SECRET.getBytes()));

        assertThatThrownBy(() -> service.parse(forged.serialize(), JwtService.TYPE_ACCESS))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void tooShortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtProperties("short", 30, 7, "ccm"))
                .isInstanceOf(IllegalStateException.class);
    }
}
