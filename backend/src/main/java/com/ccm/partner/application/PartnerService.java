package com.ccm.partner.application;

import com.ccm.partner.api.dto.PartnerDtos.PartnerContactRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerContactResponse;
import com.ccm.partner.api.dto.PartnerDtos.PartnerCreateRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerResponse;
import com.ccm.partner.api.dto.PartnerDtos.PartnerStatusRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerUpdateRequest;
import com.ccm.partner.domain.Partner;
import com.ccm.partner.domain.PartnerContact;
import com.ccm.partner.domain.PartnerQuery;
import com.ccm.partner.domain.PartnerRepository;
import com.ccm.partner.domain.PartnerStatus;
import com.ccm.partner.domain.PartnerType;
import com.ccm.partner.domain.event.PartnerRegisteredEvent;
import com.ccm.partner.domain.event.PartnerStatusChangedEvent;
import com.ccm.partner.domain.event.PartnerUpdatedEvent;
import com.ccm.shared.api.PageDTO;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.ForbiddenException;
import com.ccm.shared.error.NotFoundException;
import com.ccm.shared.error.UnauthorizedException;
import com.ccm.shared.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Partner use cases: registration, search, details, updates, status lifecycle and contacts.
 * Partners are a shared directory of the organization — every authenticated user of the
 * organization may read them; only ADMIN / CONTRACT_MANAGER may modify (RBAC layer 1 in
 * {@code @PreAuthorize}, organization scope and role re-checked here as layer 2).
 */
@Service
public class PartnerService {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_CONTRACT_MANAGER = "CONTRACT_MANAGER";

    private final PartnerRepository partners;
    private final ApplicationEventPublisher events;

    public PartnerService(PartnerRepository partners, ApplicationEventPublisher events) {
        this.partners = partners;
        this.events = events;
    }

    // -- partner -----------------------------------------------------------------------------

    @Transactional
    public PartnerResponse create(PartnerCreateRequest request, CurrentUser actor) {
        requirePartnerManager(actor);
        Long organizationId = requireOrganization(actor);
        Partner partner = new Partner(organizationId);
        partner.updateDetails(request.code(), request.name(), request.type(), request.taxNo(), request.legalRep(),
                request.contactPhone(), request.address(), request.bankName(), request.bankAccount());
        assertCodeAvailable(organizationId, partner.getCode());
        partner = partners.save(partner);
        events.publishEvent(new PartnerRegisteredEvent(partner.getId(), partner.getCode(), partner.getName(),
                organizationId, Instant.now()));
        return toResponse(partner, actor);
    }

    @Transactional(readOnly = true)
    public PageDTO<PartnerResponse> search(String keyword, PartnerType type, PartnerStatus status,
                                           Pageable pageable, CurrentUser actor) {
        Page<Partner> page = partners.search(new PartnerQuery(requireOrganization(actor), keyword, type, status),
                pageable);
        List<PartnerResponse> content = page.getContent().stream()
                .map(partner -> PartnerDtoMapper.toResponse(partner, canEdit(partner, actor)))
                .toList();
        return PageDTO.of(content, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PartnerResponse get(Long id, CurrentUser actor) {
        return toResponse(loadScoped(id, actor), actor);
    }

    @Transactional
    public PartnerResponse update(Long id, PartnerUpdateRequest request, CurrentUser actor) {
        requirePartnerManager(actor);
        Partner partner = loadScoped(id, actor);
        long currentVersion = partner.getVersion() == null ? 0L : partner.getVersion();
        if (request.version() != currentVersion) {
            throw new BusinessException(ErrorCodes.VERSION_CONFLICT,
                    "The partner was modified by someone else. Reload and retry.");
        }
        String code = request.code().trim();
        if (!code.equals(partner.getCode())) {
            assertCodeAvailable(partner.getOrganizationId(), code);
        }
        partner.updateDetails(code, request.name(), request.type(), request.taxNo(), request.legalRep(),
                request.contactPhone(), request.address(), request.bankName(), request.bankAccount());
        partner = partners.save(partner);
        events.publishEvent(new PartnerUpdatedEvent(partner.getId(), partner.getCode(), Instant.now()));
        return toResponse(partner, actor);
    }

    /** Status changes go exclusively through this endpoint (docs/ARCHITECTURE.md §5). */
    @Transactional
    public PartnerResponse updateStatus(Long id, PartnerStatusRequest request, CurrentUser actor) {
        requirePartnerManager(actor);
        Partner partner = loadScoped(id, actor);
        PartnerStatus target = parseStatus(request.status());
        PartnerStatus from = partner.getStatus();
        partner.changeStatus(target);
        partner = partners.save(partner);
        if (from != target) {
            events.publishEvent(new PartnerStatusChangedEvent(partner.getId(), from, target, Instant.now()));
        }
        return toResponse(partner, actor);
    }

    // -- contacts ----------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<PartnerContactResponse> listContacts(Long partnerId, CurrentUser actor) {
        Partner partner = loadScoped(partnerId, actor);
        return partner.getContacts().stream()
                .sorted(java.util.Comparator.comparing(PartnerContact::getId,
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .map(PartnerDtoMapper::toResponse)
                .toList();
    }

    @Transactional
    public PartnerContactResponse addContact(Long partnerId, PartnerContactRequest request, CurrentUser actor) {
        requirePartnerManager(actor);
        Partner partner = loadScoped(partnerId, actor);
        boolean primary = Boolean.TRUE.equals(request.isPrimary());
        PartnerContact contact = partner.addContact(request.name(), request.position(), request.phone(),
                request.email(), primary);
        partner = partners.save(partner);
        PartnerContact saved = partner.findContact(contact.getId()).orElse(contact);
        return PartnerDtoMapper.toResponse(saved);
    }

    @Transactional
    public PartnerContactResponse updateContact(Long partnerId, Long contactId, PartnerContactRequest request,
                                                CurrentUser actor) {
        requirePartnerManager(actor);
        Partner partner = loadScoped(partnerId, actor);
        partner.updateContact(contactId, request.name(), request.position(), request.phone(), request.email(),
                Boolean.TRUE.equals(request.isPrimary()));
        partner = partners.save(partner);
        return PartnerDtoMapper.toResponse(partner.findContact(contactId).orElseThrow());
    }

    @Transactional
    public void removeContact(Long partnerId, Long contactId, CurrentUser actor) {
        requirePartnerManager(actor);
        Partner partner = loadScoped(partnerId, actor);
        partner.removeContact(contactId);
        partners.save(partner);
    }

    // -- helpers -----------------------------------------------------------------------------

    /**
     * Loads a partner of the caller's organization; a partner of another organization is
     * indistinguishable from a non-existent one (ADR-0004 principle).
     */
    private Partner loadScoped(Long id, CurrentUser actor) {
        Partner partner = partners.findById(id).orElseThrow(() -> new NotFoundException("Partner", id));
        if (!Objects.equals(partner.getOrganizationId(), requireOrganization(actor))) {
            throw new NotFoundException("Partner", id);
        }
        return partner;
    }

    private boolean canEdit(Partner partner, CurrentUser actor) {
        return isPartnerManager(actor) && Objects.equals(partner.getOrganizationId(), actor.organizationId());
    }

    static boolean isPartnerManager(CurrentUser actor) {
        return actor.hasRole(ROLE_ADMIN) || actor.hasRole(ROLE_CONTRACT_MANAGER);
    }

    private void requirePartnerManager(CurrentUser actor) {
        if (!isPartnerManager(actor)) {
            throw new ForbiddenException("Only administrators and contract managers can manage partners");
        }
    }

    private PartnerResponse toResponse(Partner partner, CurrentUser actor) {
        return PartnerDtoMapper.toResponse(partner, canEdit(partner, actor));
    }

    private void assertCodeAvailable(Long organizationId, String code) {
        if (partners.existsByOrganizationIdAndCode(organizationId, code)) {
            throw new BusinessException(ErrorCodes.DUPLICATE,
                    "Partner code '%s' already exists in this organization".formatted(code));
        }
    }

    private static PartnerStatus parseStatus(String value) {
        try {
            return PartnerStatus.valueOf(value.trim());
        } catch (IllegalArgumentException e) {
            throw BusinessException.validation("status must be one of ACTIVE, SUSPENDED, BLACKLISTED");
        }
    }

    private static Long requireOrganization(CurrentUser actor) {
        if (actor.organizationId() == null) {
            throw new UnauthorizedException(ErrorCodes.UNAUTHORIZED,
                    "Your account is not assigned to an organization");
        }
        return actor.organizationId();
    }
}
