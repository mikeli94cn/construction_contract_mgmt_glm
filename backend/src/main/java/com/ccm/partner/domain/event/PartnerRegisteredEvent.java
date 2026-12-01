package com.ccm.partner.domain.event;

import com.ccm.shared.event.DomainEvent;
import java.time.Instant;

/** Published when a business partner is registered. */
public record PartnerRegisteredEvent(Long partnerId, String code, String name, Long organizationId,
                                     Instant occurredAt) implements DomainEvent {
}
