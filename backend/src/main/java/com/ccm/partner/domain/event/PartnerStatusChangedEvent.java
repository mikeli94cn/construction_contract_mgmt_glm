package com.ccm.partner.domain.event;

import com.ccm.partner.domain.PartnerStatus;
import com.ccm.shared.event.DomainEvent;
import java.time.Instant;

/** Published when the status of a business partner changes. */
public record PartnerStatusChangedEvent(Long partnerId, PartnerStatus from, PartnerStatus to, Instant occurredAt)
        implements DomainEvent {
}
