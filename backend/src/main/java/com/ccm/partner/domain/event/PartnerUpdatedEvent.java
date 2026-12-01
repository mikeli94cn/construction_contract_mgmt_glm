package com.ccm.partner.domain.event;

import com.ccm.shared.event.DomainEvent;
import java.time.Instant;

/** Published when a business partner's details change. */
public record PartnerUpdatedEvent(Long partnerId, String code, Instant occurredAt) implements DomainEvent {
}
