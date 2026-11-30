package com.ccm.identity.application;

import com.ccm.identity.domain.UserStatus;

/**
 * Read model other modules use to reference users (e.g. project members).
 * It is the only user representation leaving the identity module for cross-module reads.
 */
public record UserSummary(Long id, String username, String fullName, UserStatus status, Long organizationId) {

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }
}
