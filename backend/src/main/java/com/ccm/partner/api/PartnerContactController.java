package com.ccm.partner.api;

import com.ccm.partner.api.dto.PartnerDtos.PartnerContactRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerContactResponse;
import com.ccm.partner.application.PartnerService;
import com.ccm.shared.security.CurrentUser;
import com.ccm.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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
import org.springframework.web.bind.annotation.RestController;

/** Contact persons of a business partner (part of the partner aggregate). */
@RestController
@RequestMapping("/api/v1/partners/{partnerId}/contacts")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Partners")
public class PartnerContactController {

    private final PartnerService partnerService;

    public PartnerContactController(PartnerService partnerService) {
        this.partnerService = partnerService;
    }

    @Operation(summary = "List the contact persons of a partner")
    @GetMapping
    public List<PartnerContactResponse> list(@PathVariable Long partnerId, Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return partnerService.listContacts(partnerId, current);
    }

    @Operation(summary = "Add a contact person (ADMIN or CONTRACT_MANAGER)")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','CONTRACT_MANAGER')")
    public ResponseEntity<PartnerContactResponse> add(@PathVariable Long partnerId,
                                                      @Valid @RequestBody PartnerContactRequest request,
                                                      Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(partnerService.addContact(partnerId, request, current));
    }

    @Operation(summary = "Update a contact person; isPrimary=true demotes the previous primary contact")
    @PutMapping("/{contactId}")
    @PreAuthorize("hasAnyRole('ADMIN','CONTRACT_MANAGER')")
    public PartnerContactResponse update(@PathVariable Long partnerId, @PathVariable Long contactId,
                                         @Valid @RequestBody PartnerContactRequest request,
                                         Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        return partnerService.updateContact(partnerId, contactId, request, current);
    }

    @Operation(summary = "Remove a contact person (ADMIN or CONTRACT_MANAGER)")
    @DeleteMapping("/{contactId}")
    @PreAuthorize("hasAnyRole('ADMIN','CONTRACT_MANAGER')")
    public ResponseEntity<Void> remove(@PathVariable Long partnerId, @PathVariable Long contactId,
                                       Authentication authentication) {
        CurrentUser current = SecurityUtils.currentUser(authentication);
        partnerService.removeContact(partnerId, contactId, current);
        return ResponseEntity.noContent().build();
    }
}
