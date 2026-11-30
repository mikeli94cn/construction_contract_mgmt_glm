package com.ccm.shared.security;

import com.ccm.shared.error.UnauthorizedException;
import com.ccm.shared.error.ErrorCodes;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

/** Helpers to read the current caller out of the Spring Security context. */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static CurrentUser currentUser(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new UnauthorizedException(ErrorCodes.UNAUTHORIZED, "Authentication required");
        }
        Long userId = claimAsLong(jwt, JwtService.CLAIM_USER_ID);
        Long orgId = claimAsLong(jwt, JwtService.CLAIM_ORG_ID);
        List<String> roles = jwt.getClaimAsStringList(JwtService.CLAIM_ROLES);
        return new CurrentUser(userId, jwt.getSubject(), orgId, roles == null ? List.of() : roles);
    }

    private static Long claimAsLong(Jwt jwt, String claim) {
        Object value = jwt.getClaim(claim);
        return value instanceof Number number ? number.longValue() : null;
    }
}
