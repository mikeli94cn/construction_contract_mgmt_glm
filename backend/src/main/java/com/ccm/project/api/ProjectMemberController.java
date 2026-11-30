package com.ccm.project.api;

import com.ccm.project.api.dto.ProjectDtos.ProjectMemberRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectMemberResponse;
import com.ccm.project.api.dto.ProjectDtos.ProjectMemberRoleRequest;
import com.ccm.project.application.ProjectMemberService;
import com.ccm.shared.security.CurrentUser;
import com.ccm.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Project membership endpoints. Modifying members requires the project MANAGER role (or ADMIN). */
@RestController
@RequestMapping("/api/v1/projects/{projectId}/members")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Projects")
public class ProjectMemberController {

    private final ProjectMemberService memberService;

    public ProjectMemberController(ProjectMemberService memberService) {
        this.memberService = memberService;
    }

    @Operation(summary = "List the members of a project")
    @GetMapping
    public List<ProjectMemberResponse> list(@PathVariable Long projectId, Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return memberService.list(projectId, current);
    }

    @Operation(summary = "Add a member (must be an active user of the project's organization)")
    @PostMapping
    public ResponseEntity<ProjectMemberResponse> add(@PathVariable Long projectId,
                                                     @Valid @RequestBody ProjectMemberRequest request,
                                                     Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(memberService.add(projectId, request, current));
    }

    @Operation(summary = "Change the project role of a member (a project always keeps one manager)")
    @PutMapping("/{userId}")
    public ProjectMemberResponse changeRole(@PathVariable Long projectId, @PathVariable Long userId,
                                            @Valid @RequestBody ProjectMemberRoleRequest request,
                                            Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return memberService.changeRole(projectId, userId, request, current);
    }

    @Operation(summary = "Remove a member (a project always keeps one manager)")
    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> remove(@PathVariable Long projectId, @PathVariable Long userId,
                                       Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        memberService.remove(projectId, userId, current);
        return ResponseEntity.noContent().build();
    }
}
