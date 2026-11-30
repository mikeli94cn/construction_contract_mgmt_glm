package com.ccm.project.api;

import com.ccm.project.api.dto.ProjectDtos.ProjectCreateRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectResponse;
import com.ccm.project.api.dto.ProjectDtos.ProjectStatusRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectUpdateRequest;
import com.ccm.project.application.ProjectService;
import com.ccm.project.domain.ProjectStatus;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Project endpoints. Every result is scoped by resource-level rules in
 * {@code ProjectAccessService}: callers only ever receive projects they may see.
 */
@RestController
@RequestMapping("/api/v1/projects")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @Operation(summary = "Search projects visible to the current user (keyword matches code or name)")
    @GetMapping
    public PageDTO<ProjectResponse> search(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) ProjectStatus status,
                                           @PageableDefault(size = 20) Pageable pageable,
                                           Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return projectService.search(keyword, status, pageable, current);
    }

    @Operation(summary = "Create a project (ADMIN or CONTRACT_MANAGER); the creator becomes project manager")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','CONTRACT_MANAGER')")
    public ResponseEntity<ProjectResponse> create(@Valid @RequestBody ProjectCreateRequest request,
                                                  Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.create(request, current));
    }

    @Operation(summary = "Get a project (members of the project, or ADMIN)")
    @GetMapping("/{id}")
    public ProjectResponse get(@PathVariable Long id, Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return projectService.get(id, current);
    }

    @Operation(summary = "Update project details (project manager or ADMIN); body must carry the loaded version")
    @PutMapping("/{id}")
    public ProjectResponse update(@PathVariable Long id, @Valid @RequestBody ProjectUpdateRequest request,
                                  Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return projectService.update(id, request, current);
    }

    @Operation(summary = "Set the status to ACTIVE (reopen) or COMPLETED")
    @PutMapping("/{id}/status")
    public ProjectResponse updateStatus(@PathVariable Long id, @Valid @RequestBody ProjectStatusRequest request,
                                        Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return projectService.updateStatus(id, request, current);
    }

    @Operation(summary = "Cancel a project (final); refused while contracts exist")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancel(@PathVariable Long id, Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        projectService.cancel(id, current);
        return ResponseEntity.noContent().build();
    }
}
