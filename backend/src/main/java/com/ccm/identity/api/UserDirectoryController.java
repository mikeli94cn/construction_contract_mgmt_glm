package com.ccm.identity.api;

import com.ccm.identity.api.dto.UserDtos.UserDirectoryEntry;
import com.ccm.identity.application.UserQueryService;
import com.ccm.shared.api.PageDTO;
import com.ccm.shared.security.CurrentUser;
import com.ccm.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Limited user directory for member pickers. Unlike {@link UserController} (ADMIN only)
 * this is open to every signed-in user, returns only id / username / full name and is
 * always scoped to the caller's own organization (decision A8).
 */
@RestController
@RequestMapping("/api/v1/users")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Users")
public class UserDirectoryController {

    private static final int MAX_PAGE_SIZE = 50;

    private final UserQueryService userQueryService;

    public UserDirectoryController(UserQueryService userQueryService) {
        this.userQueryService = userQueryService;
    }

    @Operation(summary = "Directory of active users in the caller's organization (for member pickers)")
    @GetMapping("/directory")
    public PageDTO<UserDirectoryEntry> directory(@RequestParam(required = false) String keyword,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size,
                                                 Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        var pageResult = userQueryService.searchActiveDirectory(current.organizationId(), keyword, pageable);
        return PageDTO.of(
                pageResult.map(u -> new UserDirectoryEntry(u.id(), u.username(), u.fullName())).getContent(),
                pageable.getPageNumber(), pageable.getPageSize(), pageResult.getTotalElements());
    }
}
