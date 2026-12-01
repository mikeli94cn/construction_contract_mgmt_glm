package com.ccm.partner.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import org.junit.jupiter.api.Test;

/** Unit tests of the Partner aggregate: status lifecycle, read-only blacklist, contact invariants. */
class PartnerTest {

    private static final long ORG_ID = 7L;

    private static Partner partner() {
        Partner partner = new Partner(ORG_ID);
        partner.updateDetails("SUP-1", "Acme Steel", PartnerType.SUPPLIER, null, null, null, null, null, null);
        return partner;
    }

    private static void assertCode(Throwable thrown, String code) {
        assertThat(thrown).isInstanceOfSatisfying(com.ccm.shared.error.ApiException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(code));
    }

    // -- details -----------------------------------------------------------------------------

    @Test
    void newPartnerIsActiveAndContractable() {
        Partner partner = partner();

        assertThat(partner.getStatus()).isEqualTo(PartnerStatus.ACTIVE);
        assertThat(partner.isContractable()).isTrue();
        assertThat(partner.getOrganizationId()).isEqualTo(ORG_ID);
    }

    @Test
    void detailsAreTrimmedAndBlankOptionalsBecomeNull() {
        Partner partner = new Partner(ORG_ID);
        partner.updateDetails(" SUP-2 ", "  Acme  ", PartnerType.OWNER, " ", "Li", "  ", "Shanghai", null, "");

        assertThat(partner.getCode()).isEqualTo("SUP-2");
        assertThat(partner.getName()).isEqualTo("Acme");
        assertThat(partner.getTaxNo()).isNull();
        assertThat(partner.getLegalRep()).isEqualTo("Li");
        assertThat(partner.getContactPhone()).isNull();
        assertThat(partner.getAddress()).isEqualTo("Shanghai");
        assertThat(partner.getBankName()).isNull();
    }

    @Test
    void codeNameAndTypeAreRequired() {
        Partner partner = partner();

        assertCode(assertThatThrownBy(() -> partner.updateDetails(" ", "Acme", PartnerType.SUPPLIER,
                null, null, null, null, null, null)).actual(), ErrorCodes.VALIDATION_FAILED);
        assertCode(assertThatThrownBy(() -> partner.updateDetails("SUP-1", "", PartnerType.SUPPLIER,
                null, null, null, null, null, null)).actual(), ErrorCodes.VALIDATION_FAILED);
        assertCode(assertThatThrownBy(() -> partner.updateDetails("SUP-1", "Acme", null,
                null, null, null, null, null, null)).actual(), ErrorCodes.VALIDATION_FAILED);
    }

    // -- status lifecycle ----------------------------------------------------------------------

    @Test
    void activeAndSuspendedCanBeToggled() {
        Partner partner = partner();

        partner.changeStatus(PartnerStatus.SUSPENDED);
        assertThat(partner.getStatus()).isEqualTo(PartnerStatus.SUSPENDED);
        assertThat(partner.isContractable()).isFalse();

        partner.changeStatus(PartnerStatus.ACTIVE);
        assertThat(partner.isContractable()).isTrue();
    }

    @Test
    void suspendedAndActiveCanBeBlacklisted() {
        Partner fromActive = partner();
        fromActive.changeStatus(PartnerStatus.BLACKLISTED);
        assertThat(fromActive.getStatus()).isEqualTo(PartnerStatus.BLACKLISTED);

        Partner viaSuspended = partner();
        viaSuspended.changeStatus(PartnerStatus.SUSPENDED);
        viaSuspended.changeStatus(PartnerStatus.BLACKLISTED);
        assertThat(viaSuspended.getStatus()).isEqualTo(PartnerStatus.BLACKLISTED);
    }

    @Test
    void blacklistedPartnerCanOnlyBeDemotedToSuspended() {
        Partner partner = partner();
        partner.changeStatus(PartnerStatus.BLACKLISTED);

        assertCode(assertThatThrownBy(() -> partner.changeStatus(PartnerStatus.ACTIVE)).actual(),
                ErrorCodes.INVALID_STATE);
        partner.changeStatus(PartnerStatus.SUSPENDED);
        assertThat(partner.getStatus()).isEqualTo(PartnerStatus.SUSPENDED);
        assertThat(partner.isContractable()).isFalse();
    }

    @Test
    void settingTheCurrentStatusAgainIsANoOp() {
        Partner partner = partner();

        partner.changeStatus(PartnerStatus.ACTIVE);

        assertThat(partner.getStatus()).isEqualTo(PartnerStatus.ACTIVE);
    }

    // -- blacklist freezes the record -----------------------------------------------------------

    @Test
    void blacklistedPartnerIsReadOnly() {
        Partner partner = partner();
        partner.addContact("Wang", "Sales", null, null, true);
        partner.changeStatus(PartnerStatus.BLACKLISTED);

        assertCode(assertThatThrownBy(() -> partner.updateDetails("SUP-1", "New", PartnerType.SUPPLIER,
                null, null, null, null, null, null)).actual(), ErrorCodes.INVALID_STATE);
        assertCode(assertThatThrownBy(() -> partner.addContact("Li", null, null, null, false)).actual(),
                ErrorCodes.INVALID_STATE);
        assertCode(assertThatThrownBy(() -> partner.updateContact(1L, "Wang", null, null, null, false)).actual(),
                ErrorCodes.INVALID_STATE);
        assertCode(assertThatThrownBy(() -> partner.removeContact(1L)).actual(), ErrorCodes.INVALID_STATE);
    }

    // -- contacts -------------------------------------------------------------------------------

    @Test
    void contactsCanBeAddedUpdatedAndRemoved() {
        Partner partner = partner();

        PartnerContact first = partner.addContact("Wang", "Sales", "13800000000", "wang@acme.cn", true);
        setContactId(first, 1L);
        assertThat(first.isPrimary()).isTrue();

        // a second primary demotes the first
        PartnerContact second = partner.addContact("Li", null, null, "li@acme.cn", true);
        setContactId(second, 2L);
        assertThat(second.isPrimary()).isTrue();
        assertThat(first.isPrimary()).isFalse();

        // a plain addition does not touch the primary flag
        PartnerContact third = partner.addContact("Zhao", "Logistics", null, null, false);
        setContactId(third, 3L);
        assertThat(third.isPrimary()).isFalse();
        assertThat(second.isPrimary()).isTrue();

        partner.updateContact(first.getId(), "Wang Wei", "Key account", "13900000000", "wangwei@acme.cn", true);
        assertThat(first.isPrimary()).isTrue();
        assertThat(second.isPrimary()).isFalse();
        assertThat(first.getPhone()).isEqualTo("13900000000");

        partner.removeContact(third.getId());
        assertThat(partner.findContact(third.getId())).isEmpty();
    }

    private static void setContactId(PartnerContact contact, long id) {
        try {
            var field = PartnerContact.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(contact, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void unknownContactIsReportedAsNotFound() {
        Partner partner = partner();

        assertCode(assertThatThrownBy(() -> partner.updateContact(99L, "X", null, null, null, false)).actual(),
                ErrorCodes.NOT_FOUND);
        assertCode(assertThatThrownBy(() -> partner.removeContact(99L)).actual(), ErrorCodes.NOT_FOUND);
    }

    @Test
    void contactNameIsRequired() {
        Partner partner = partner();

        assertCode(assertThatThrownBy(() -> partner.addContact(" ", null, null, null, false)).actual(),
                ErrorCodes.VALIDATION_FAILED);
    }
}
