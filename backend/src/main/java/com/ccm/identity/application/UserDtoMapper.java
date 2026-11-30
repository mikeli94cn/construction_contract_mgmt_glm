package com.ccm.identity.application;

import com.ccm.identity.api.dto.UserDtos.UserResponse;
import com.ccm.identity.domain.Role;
import com.ccm.identity.domain.User;
import java.util.Comparator;

/** Explicit DTO mapping for users (hand-written per the mapping decision in §2.2). */
final class UserDtoMapper {

    private UserDtoMapper() {
    }

    static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getStatus().name(),
                user.getOrganization() != null ? user.getOrganization().getId() : null,
                user.getOrganization() != null ? user.getOrganization().getName() : null,
                user.getRoles().stream().map(Role::getCode).sorted().toList(),
                user.getVersion(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}
