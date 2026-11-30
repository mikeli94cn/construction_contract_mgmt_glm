package com.ccm.identity.domain.event;

import com.ccm.shared.event.DomainEvent;
import java.time.Instant;

/** Published after a user account is deactivated. */
public record UserDeactivatedEvent(Long userId, String username, Instant occurredAt) implements DomainEvent {
}
