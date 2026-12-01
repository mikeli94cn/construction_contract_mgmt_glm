package com.ccm.partner.api;

import com.ccm.partner.api.dto.PartnerDtos.PartnerCreateRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerResponse;
import com.ccm.partner.api.dto.PartnerDtos.PartnerStatusRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerUpdateRequest;
import com.ccm.partner.application.PartnerService;
import com.ccm.partner.domain.PartnerStatus;
import com.ccm.partner.domain.PartnerType;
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

/**
 * Business partner endpoints. Reads are open to every signed-in user (the partner
 * directory of their organization); writes require ADMIN or CONTRACT_MANAGER and are
 * always scoped to the caller's organization.
 */
@RestController
@RequestMapping("/api/v1/partners")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Partners")
public class PartnerController {

    private final PartnerService partnerService;

    public PartnerController(PartnerService partnerService) {
        this.partnerService = partnerService;
    }

    @Operation(summary = "Search partners of the caller's organization (keyword matches code or name)")
    @GetMapping
    public PageDTO<PartnerResponse> search(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) PartnerType type,
                                           @RequestParam(required = false) PartnerStatus status,
                                           @PageableDefault(size = 20) Pageable pageable,
                                           Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return partnerService.search(keyword, type, status, pageable, current);
    }

    @Operation(summary = "Get a partner (without contacts)")
    @GetMapping("/{id}")
    public PartnerResponse get(@PathVariable Long id, Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return partnerService.get(id, current);
    }

    @Operation(summary = "Register a partner (ADMIN or CONTRACT_MANAGER); status starts as ACTIVE")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','CONTRACT_MANAGER')")
    public ResponseEntity<PartnerResponse> create(@Valid @RequestBody PartnerCreateRequest request,
                                                  Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(partnerService.create(request, current));
    }

    @Operation(summary = "Update partner details (ADMIN or CONTRACT_MANAGER); body must carry the loaded version")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CONTRACT_MANAGER')")
    public PartnerResponse update(@PathVariable Long id, @Valid @RequestBody PartnerUpdateRequest request,
                                  Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return partnerService.update(id, request, current);
    }

    @Operation(summary = "Change the lifecycle status (ACTIVE ⇄ SUSPENDED, → BLACKLISTED, BLACKLISTED → SUSPENDED)")
    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','CONTRACT_MANAGER')")
    public PartnerResponse updateStatus(@PathVariable Long id, @Valid @RequestBody PartnerStatusRequest request,
                                        Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return partnerService.updateStatus(id, request, current);
    }
}
