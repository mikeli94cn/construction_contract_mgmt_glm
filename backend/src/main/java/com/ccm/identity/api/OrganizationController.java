package com.ccm.identity.api;

import com.ccm.identity.api.dto.OrganizationDtos.OrganizationCreateRequest;
import com.ccm.identity.api.dto.OrganizationDtos.OrganizationResponse;
import com.ccm.identity.api.dto.OrganizationDtos.OrganizationUpdateRequest;
import com.ccm.identity.application.OrganizationService;
import com.ccm.shared.api.PageDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Organization management. Writes are ADMIN-only; reads available to all authenticated users. */
@RestController
@RequestMapping("/api/v1/organizations")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Organizations")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @Operation(summary = "List organizations")
    @GetMapping
    public PageDTO<OrganizationResponse> list(@PageableDefault(size = 20) Pageable pageable) {
        return organizationService.list(pageable);
    }

    @Operation(summary = "Get an organization")
    @GetMapping("/{id}")
    public OrganizationResponse get(@PathVariable Long id) {
        return organizationService.get(id);
    }

    @Operation(summary = "Create an organization (ADMIN only)")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrganizationResponse> create(@Valid @RequestBody OrganizationCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(organizationService.create(request));
    }

    @Operation(summary = "Update an organization (ADMIN only)")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public OrganizationResponse update(@PathVariable Long id,
                                       @Valid @RequestBody OrganizationUpdateRequest request) {
        return organizationService.update(id, request);
    }
}
