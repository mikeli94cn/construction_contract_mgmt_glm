package com.ccm.shared.security;

import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.UnauthorizedException;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.stereotype.Service;

/**
 * Issues and validates HMAC-signed JWTs (decision A6): short-lived access tokens,
 * long-lived refresh tokens. Refresh tokens carry {@code typ=refresh} and are
 * refused at protected endpoints; access tokens carry user id, organization and roles.
 */
@Service
public class JwtService {

    public static final String CLAIM_USER_ID = "uid";
    public static final String CLAIM_ORG_ID = "org";
    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_TYPE = "typ";
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final SecretKey key;
    private final JwtProperties props;

    public JwtService(JwtProperties props) {
        this.props = props;
        this.key = new SecretKeySpec(props.secret().getBytes(), "HmacSHA256");
    }

    /** Claims extracted from a validated token. */
    public record ParsedToken(long userId, String username, Long organizationId, List<String> roles, String type) {
    }

    public String createAccessToken(long userId, String username, Long organizationId, List<String> roles) {
        return sign(userId, username, organizationId, roles, TYPE_ACCESS,
                props.accessTokenTtlMinutes() * 60L);
    }

    public String createRefreshToken(long userId, String username) {
        return sign(userId, username, null, List.of(), TYPE_REFRESH, props.refreshTokenTtlDays() * 86_400L);
    }

    /**
     * Verifies signature, expiry and issuer; returns the parsed claims.
     * Throws {@link UnauthorizedException} with a stable code on any failure.
     */
    public ParsedToken parse(String token, String expectedType) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!jwt.verify(new MACVerifier(key))) {
                throw new UnauthorizedException(ErrorCodes.UNAUTHORIZED, "Invalid token");
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date exp = claims.getExpirationTime();
            if (exp == null || exp.toInstant().isBefore(Instant.now())) {
                throw new UnauthorizedException(ErrorCodes.TOKEN_EXPIRED, "Token expired");
            }
            if (!props.issuer().equals(claims.getIssuer())) {
                throw new UnauthorizedException(ErrorCodes.UNAUTHORIZED, "Invalid token issuer");
            }
            String type = claims.getStringClaim(CLAIM_TYPE);
            if (!expectedType.equals(type)) {
                throw new UnauthorizedException(ErrorCodes.UNAUTHORIZED, "Unexpected token type");
            }
            Long orgId = claims.getLongClaim(CLAIM_ORG_ID);
            List<String> roles = claims.getStringListClaim(CLAIM_ROLES);
            return new ParsedToken(claims.getLongClaim(CLAIM_USER_ID), claims.getSubject(), orgId,
                    roles == null ? List.of() : roles, type);
        } catch (UnauthorizedException e) {
            throw e;
        } catch (Exception e) {
            throw new UnauthorizedException(ErrorCodes.UNAUTHORIZED, "Invalid token");
        }
    }

    public Duration accessTokenTtl() {
        return Duration.ofMinutes(props.accessTokenTtlMinutes());
    }

    private String sign(long userId, String username, Long organizationId, List<String> roles,
                        String type, long ttlSeconds) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .subject(username)
                .issuer(props.issuer())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(ttlSeconds)))
                .claim(CLAIM_USER_ID, userId)
                .claim(CLAIM_TYPE, type);
        if (organizationId != null) {
            builder.claim(CLAIM_ORG_ID, organizationId);
        }
        if (!roles.isEmpty()) {
            builder.claim(CLAIM_ROLES, roles);
        }
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).build(), builder.build());
            jwt.sign(new MACSigner(key));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign JWT", e);
        }
    }
}
