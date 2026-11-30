package com.ccm.identity.application;

import com.ccm.identity.api.dto.OrganizationDtos.OrganizationCreateRequest;
import com.ccm.identity.api.dto.OrganizationDtos.OrganizationResponse;
import com.ccm.identity.api.dto.OrganizationDtos.OrganizationUpdateRequest;
import com.ccm.identity.domain.Organization;
import com.ccm.identity.domain.OrganizationRepository;
import com.ccm.shared.api.PageDTO;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organization CRUD (multi-tenant scope, decision A8). */
@Service
public class OrganizationService {

    private final OrganizationRepository organizations;

    public OrganizationService(OrganizationRepository organizations) {
        this.organizations = organizations;
    }

    @Transactional(readOnly = true)
    public PageDTO<OrganizationResponse> list(Pageable pageable) {
        Page<Organization> page = organizations.findAll(pageable);
        return PageDTO.of(page.getContent().stream().map(OrganizationService::toResponse).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public OrganizationResponse get(Long id) {
        return toResponse(load(id));
    }

    @Transactional
    public OrganizationResponse create(OrganizationCreateRequest request) {
        String code = request.code().trim();
        if (organizations.existsByCode(code)) {
            throw new BusinessException(ErrorCodes.DUPLICATE, "Organization code '%s' already exists".formatted(code));
        }
        return toResponse(organizations.save(new Organization(code, request.name().trim())));
    }

    @Transactional
    public OrganizationResponse update(Long id, OrganizationUpdateRequest request) {
        Organization organization = load(id);
        String code = request.code().trim();
        if (organizations.existsByCode(code) && !code.equals(organization.getCode())) {
            throw new BusinessException(ErrorCodes.DUPLICATE, "Organization code '%s' already exists".formatted(code));
        }
        organization.rename(code, request.name().trim());
        return toResponse(organizations.save(organization));
    }

    private Organization load(Long id) {
        return organizations.findById(id).orElseThrow(() -> new NotFoundException("Organization", id));
    }

    private static OrganizationResponse toResponse(Organization o) {
        return new OrganizationResponse(o.getId(), o.getCode(), o.getName(), o.getStatus().name(),
                o.getVersion(), o.getCreatedAt(), o.getUpdatedAt());
    }
}
