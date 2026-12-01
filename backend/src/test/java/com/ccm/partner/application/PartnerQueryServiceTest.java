package com.ccm.partner.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ccm.partner.domain.Partner;
import com.ccm.partner.domain.PartnerRepository;
import com.ccm.partner.domain.PartnerType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Unit tests of the cross-module partner read model (used by the contract module from Phase 4). */
class PartnerQueryServiceTest {

    private static final long HQ = 1L;
    private static final long BRANCH = 2L;

    private PartnerRepository partners;
    private PartnerQueryService service;

    @BeforeEach
    void setUp() {
        partners = mock(PartnerRepository.class);
        service = new PartnerQueryService(partners);
    }

    private static Partner partner(long id, Long organizationId, String code) {
        Partner partner = new Partner(organizationId);
        partner.updateDetails(code, code + " name", PartnerType.SUPPLIER, null, null, null, null, null, null);
        // simulate what the database would have assigned
        setId(partner, id);
        return partner;
    }

    private static void setId(Partner partner, long id) {
        try {
            var field = Partner.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(partner, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void findPartnerHidesPartnersOfOtherOrganizations() {
        when(partners.findById(5L)).thenReturn(Optional.of(partner(5L, BRANCH, "SUP-F")));

        assertThat(service.findPartner(HQ, 5L)).isEmpty();
        assertThat(service.findPartner(BRANCH, 5L)).isPresent();
    }

    @Test
    void findPartnersReturnsOnlyTheRequestedOrganization() {
        when(partners.findByIdIn(HQ, List.of(1L, 2L, 3L)))
                .thenReturn(List.of(partner(1L, HQ, "SUP-A"), partner(2L, HQ, "SUP-B")));

        Map<Long, PartnerSummary> found = service.findPartners(HQ, List.of(1L, 2L, 3L));

        assertThat(found.keySet()).containsExactly(1L, 2L);
        assertThat(found.get(1L).code()).isEqualTo("SUP-A");
        assertThat(found.get(1L).isContractable()).isTrue();
    }

    @Test
    void emptyIdListYieldsAnEmptyMapWithoutQuerying() {
        assertThat(service.findPartners(HQ, List.of())).isEmpty();
        assertThat(service.findPartners(HQ, null)).isEmpty();
    }
}
