package com.ccm.partner.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ccm.partner.api.dto.PartnerDtos.PartnerContactRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerCreateRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerStatusRequest;
import com.ccm.partner.api.dto.PartnerDtos.PartnerUpdateRequest;
import com.ccm.partner.domain.Partner;
import com.ccm.partner.domain.PartnerContact;
import com.ccm.partner.domain.PartnerRepository;
import com.ccm.partner.domain.PartnerStatus;
import com.ccm.partner.domain.PartnerType;
import com.ccm.partner.domain.event.PartnerRegisteredEvent;
import com.ccm.partner.domain.event.PartnerStatusChangedEvent;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ForbiddenException;
import com.ccm.shared.error.NotFoundException;
import com.ccm.shared.security.CurrentUser;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

/** Unit tests of the partner use cases with mocked persistence and event publishing. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PartnerServiceTest {

    private static final long PARTNER_ID = 10L;
    private static final long ORG_ID = 1L;
    private static final long OTHER_ORG_ID = 2L;

    private final CurrentUser manager = new CurrentUser(2L, "pm", ORG_ID, List.of("CONTRACT_MANAGER"));
    private final CurrentUser viewer = new CurrentUser(3L, "viewer", ORG_ID, List.of("VIEWER"));

    @Mock
    private PartnerRepository partners;
    @Mock
    private org.springframework.context.ApplicationEventPublisher events;

    private PartnerService service;
    private Partner existing;

    @BeforeEach
    void setUp() {
        service = new PartnerService(partners, events);
        when(partners.save(any(Partner.class))).thenAnswer(invocation -> invocation.getArgument(0));

        existing = new Partner(ORG_ID);
        existing.updateDetails("SUP-10", "Acme Steel", PartnerType.SUPPLIER, null, null, null, null, null, null);
        when(partners.findById(PARTNER_ID)).thenReturn(Optional.of(existing));
    }

    private static PartnerCreateRequest createRequest(String code) {
        return new PartnerCreateRequest(code, "Acme Steel", PartnerType.SUPPLIER, null, null, null, null, null, null);
    }

    private static PartnerUpdateRequest updateRequest(String name, Long version) {
        return new PartnerUpdateRequest(version, "SUP-10", name, PartnerType.SUPPLIER,
                null, null, null, null, null, null);
    }

    // -- creation -----------------------------------------------------------------------------

    @Test
    void registerStoresPartnerInCallersOrganizationAndPublishesAnEvent() {
        var response = service.create(createRequest("SUP-NEW"), manager);

        assertThat(response.status()).isEqualTo("ACTIVE");
        assertThat(response.contractable()).isTrue();
        assertThat(response.canEdit()).isTrue();
        assertThat(response.organizationId()).isEqualTo(ORG_ID);

        ArgumentCaptor<Partner> saved = ArgumentCaptor.forClass(Partner.class);
        verify(partners).save(saved.capture());
        assertThat(saved.getValue().getOrganizationId()).isEqualTo(ORG_ID);

        ArgumentCaptor<PartnerRegisteredEvent> event = ArgumentCaptor.forClass(PartnerRegisteredEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().code()).isEqualTo("SUP-NEW");
        assertThat(event.getValue().organizationId()).isEqualTo(ORG_ID);
    }

    @Test
    void registerIsRefusedWithoutTheContractManagerRole() {
        assertThatThrownBy(() -> service.create(createRequest("SUP-NEW"), viewer))
                .isInstanceOf(ForbiddenException.class);
        verify(partners, never()).save(any());
    }

    @Test
    void registerRejectsADuplicateCodeWithinTheOrganization() {
        when(partners.existsByOrganizationIdAndCode(ORG_ID, "SUP-NEW")).thenReturn(true);

        assertThatThrownBy(() -> service.create(createRequest("SUP-NEW"), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("DUPLICATE"));
    }

    // -- update ---------------------------------------------------------------------------------

    @Test
    void updateAppliesTheDetails() {
        var response = service.update(PARTNER_ID, updateRequest("Acme Steel Ltd", 0L), manager);

        assertThat(response.name()).isEqualTo("Acme Steel Ltd");
        assertThat(existing.getName()).isEqualTo("Acme Steel Ltd");
    }

    @Test
    void updateWithAStaleVersionIsRejected() {
        assertThatThrownBy(() -> service.update(PARTNER_ID, updateRequest("X", 5L), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("VERSION_CONFLICT"));
    }

    @Test
    void updateRejectsADuplicateCodeOnCodeChange() {
        when(partners.existsByOrganizationIdAndCode(ORG_ID, "SUP-OTHER")).thenReturn(true);

        assertThatThrownBy(() -> service.update(PARTNER_ID, new PartnerUpdateRequest(0L, "SUP-OTHER", "Acme",
                PartnerType.SUPPLIER, null, null, null, null, null, null), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("DUPLICATE"));
    }

    // -- status -----------------------------------------------------------------------------------

    @Test
    void statusChangePublishesFromAndTo() {
        var response = service.updateStatus(PARTNER_ID, new PartnerStatusRequest("SUSPENDED"), manager);

        assertThat(response.status()).isEqualTo("SUSPENDED");
        assertThat(response.contractable()).isFalse();
        ArgumentCaptor<PartnerStatusChangedEvent> event = ArgumentCaptor.forClass(PartnerStatusChangedEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().from()).isEqualTo(PartnerStatus.ACTIVE);
        assertThat(event.getValue().to()).isEqualTo(PartnerStatus.SUSPENDED);
    }

    @Test
    void sameStatusIsANoOpWithoutAnEvent() {
        service.updateStatus(PARTNER_ID, new PartnerStatusRequest("ACTIVE"), manager);

        assertThat(existing.getStatus()).isEqualTo(PartnerStatus.ACTIVE);
        verify(events, never()).publishEvent(any(PartnerStatusChangedEvent.class));
    }

    @Test
    void unknownStatusNameIsAValidationError() {
        assertThatThrownBy(() -> service.updateStatus(PARTNER_ID, new PartnerStatusRequest("DELETED"), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED"));
    }

    // -- organization scope ------------------------------------------------------------------------

    @Test
    void partnersOfOtherOrganizationsAreInvisible() {
        Partner foreign = new Partner(OTHER_ORG_ID);
        foreign.updateDetails("SUP-F", "Foreign", PartnerType.SUPPLIER, null, null, null, null, null, null);
        when(partners.findById(PARTNER_ID)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.get(PARTNER_ID, manager)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.update(PARTNER_ID, updateRequest("X", 0L), manager))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.updateStatus(PARTNER_ID, new PartnerStatusRequest("SUSPENDED"), manager))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.listContacts(PARTNER_ID, manager)).isInstanceOf(NotFoundException.class);
    }

    // -- contacts -----------------------------------------------------------------------------------

    @Test
    void contactsAreAddedThroughTheAggregateAndPrimaryIsExclusive() {
        service.addContact(PARTNER_ID, new PartnerContactRequest("Wang", "Sales", null, "wang@acme.cn", true),
                manager);
        service.addContact(PARTNER_ID, new PartnerContactRequest("Li", "Logistics", null, null, true), manager);

        assertThat(existing.getContacts()).hasSize(2);
        assertThat(existing.getContacts().stream().filter(PartnerContact::isPrimary).count()).isEqualTo(1);
        assertThat(existing.getContacts().stream().filter(PartnerContact::isPrimary).findFirst().orElseThrow()
                .getName()).isEqualTo("Li");
    }

    @Test
    void contactChangesRequireThePartnerManagerRole() {
        assertThatThrownBy(() -> service.addContact(PARTNER_ID,
                new PartnerContactRequest("Li", null, null, null, false), viewer))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.removeContact(PARTNER_ID, 1L, viewer))
                .isInstanceOf(ForbiddenException.class);
    }
}
