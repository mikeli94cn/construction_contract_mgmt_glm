package com.ccm.identity.api;

import com.ccm.identity.api.dto.UserDtos.UserCreateRequest;
import com.ccm.identity.api.dto.UserDtos.UserResponse;
import com.ccm.identity.api.dto.UserDtos.UserRolesRequest;
import com.ccm.identity.api.dto.UserDtos.UserStatusRequest;
import com.ccm.identity.api.dto.UserDtos.UserUpdateRequest;
import com.ccm.identity.application.UserService;
import com.ccm.shared.api.PageDTO;
import com.ccm.shared.security.CurrentUser;
import com.ccm.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** User management (ADMIN only). */
@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "Search users (keyword matches username or full name)")
    @GetMapping
    public PageDTO<UserResponse> search(@RequestParam(required = false) String keyword,
                                        @PageableDefault(size = 20) Pageable pageable) {
        return userService.search(keyword, pageable);
    }

    @Operation(summary = "Get a user")
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable Long id) {
        return userService.get(id);
    }

    @Operation(summary = "Create a user")
    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.create(request));
    }

    @Operation(summary = "Update profile and roles")
    @PutMapping("/{id}")
    public UserResponse update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return userService.update(id, request);
    }

    @Operation(summary = "Replace the user's roles")
    @PostMapping("/{id}/roles")
    public UserResponse assignRoles(@PathVariable Long id, @Valid @RequestBody UserRolesRequest request) {
        return userService.assignRoles(id, request);
    }

    @Operation(summary = "Activate or deactivate a user")
    @PutMapping("/{id}/status")
    public UserResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UserStatusRequest request,
                                     Authentication authentication) {
        CurrentUser actor = SecurityUtils.currentUser(authentication);
        return userService.updateStatus(id, request, actor);
    }
}
