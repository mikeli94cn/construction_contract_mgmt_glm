package com.ccm.shared.security;

import java.util.List;

/**
 * The authenticated caller, mapped from JWT claims. Services use this for
 * resource-level authorization and audit attribution — never a user id from
 * the request body.
 */
public record CurrentUser(Long userId, String username, Long organizationId, List<String> roles) {

    public boolean hasRole(String roleCode) {
        return roles != null && roles.contains(roleCode);
    }
}
