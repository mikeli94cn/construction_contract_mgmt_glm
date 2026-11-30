package com.ccm.identity.application;

import com.ccm.identity.api.dto.UserDtos.UserCreateRequest;
import com.ccm.identity.api.dto.UserDtos.UserResponse;
import com.ccm.identity.api.dto.UserDtos.UserRolesRequest;
import com.ccm.identity.api.dto.UserDtos.UserStatusRequest;
import com.ccm.identity.api.dto.UserDtos.UserUpdateRequest;
import com.ccm.identity.domain.Organization;
import com.ccm.identity.domain.OrganizationRepository;
import com.ccm.identity.domain.Role;
import com.ccm.identity.domain.RoleRepository;
import com.ccm.identity.domain.User;
import com.ccm.identity.domain.UserRepository;
import com.ccm.identity.domain.UserStatus;
import com.ccm.identity.domain.event.UserCreatedEvent;
import com.ccm.identity.domain.event.UserDeactivatedEvent;
import com.ccm.shared.api.PageDTO;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.NotFoundException;
import com.ccm.shared.security.CurrentUser;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User management use cases. Enforces server-side business rules: unique username,
 * known roles, organization must exist and be active, and no self-deactivation.
 * Deactivation publishes {@link UserDeactivatedEvent} for downstream modules.
 */
@Service
public class UserService {

    private final UserRepository users;
    private final OrganizationRepository organizations;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;

    public UserService(UserRepository users, OrganizationRepository organizations, RoleRepository roles,
                       PasswordEncoder passwordEncoder, ApplicationEventPublisher events) {
        this.users = users;
        this.organizations = organizations;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageDTO<UserResponse> search(String keyword, Pageable pageable) {
        Page<User> page = users.search(keyword, pageable);
        return PageDTO.of(page.getContent().stream().map(UserDtoMapper::toResponse).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return UserDtoMapper.toResponse(load(id));
    }

    @Transactional
    public UserResponse create(UserCreateRequest request) {
        String username = request.username().trim();
        if (users.existsByUsername(username)) {
            throw new BusinessException(ErrorCodes.DUPLICATE, "Username '%s' already exists".formatted(username));
        }
        Organization organization = loadOrganization(request.organizationId());
        User user = new User(username, passwordEncoder.encode(request.password()),
                request.fullName().trim(), organization);
        user.assignRoles(loadRoles(request.roleCodes()));
        user = users.save(user);
        events.publishEvent(new UserCreatedEvent(user.getId(), user.getUsername(), Instant.now()));
        return UserDtoMapper.toResponse(user);
    }

    @Transactional
    public UserResponse update(Long id, UserUpdateRequest request) {
        User user = load(id);
        user.updateProfile(request.fullName(), emailOrNull(request.email()), request.phone());
        if (request.roleCodes() != null) {
            user.assignRoles(loadRoles(request.roleCodes()));
        }
        return UserDtoMapper.toResponse(users.save(user));
    }

    @Transactional
    public UserResponse assignRoles(Long id, UserRolesRequest request) {
        User user = load(id);
        user.assignRoles(loadRoles(request.roleCodes()));
        return UserDtoMapper.toResponse(users.save(user));
    }

    @Transactional
    public UserResponse updateStatus(Long id, UserStatusRequest request, CurrentUser actor) {
        UserStatus status = parseStatus(request.status());
        User user = load(id);
        if (status == UserStatus.INACTIVE) {
            if (actor.userId() != null && actor.userId().equals(id)) {
                throw new BusinessException(ErrorCodes.INVALID_STATE, "You cannot deactivate your own account");
            }
            user.deactivate();
            user = users.save(user);
            events.publishEvent(new UserDeactivatedEvent(user.getId(), user.getUsername(), Instant.now()));
        } else {
            user.activate();
            user = users.save(user);
        }
        return UserDtoMapper.toResponse(user);
    }

    // -- helpers -------------------------------------------------------------

    private User load(Long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("User", id));
    }

    private Organization loadOrganization(Long id) {
        Organization org = organizations.findById(id)
                .orElseThrow(() -> new NotFoundException("Organization", id));
        if (org.getStatus() == com.ccm.identity.domain.OrganizationStatus.INACTIVE) {
            throw new BusinessException(ErrorCodes.INVALID_STATE, "Organization %s is inactive".formatted(id));
        }
        return org;
    }

    private Set<Role> loadRoles(java.util.List<String> roleCodes) {
        Set<String> requested = new HashSet<>();
        for (String code : roleCodes) {
            if (code == null || code.isBlank()) {
                throw new BusinessException(ErrorCodes.VALIDATION_FAILED, "Role codes must not be blank");
            }
            requested.add(code.trim());
        }
        Set<Role> found = new HashSet<>(roles.findByCodeIn(requested));
        if (found.size() != requested.size()) {
            throw new NotFoundException("Role", "in request");
        }
        return found;
    }

    private static String emailOrNull(String email) {
        return email == null || email.isBlank() ? null : email.trim();
    }

    private static UserStatus parseStatus(String value) {
        try {
            return UserStatus.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw BusinessException.validation("status must be one of ACTIVE, INACTIVE");
        }
    }
}
