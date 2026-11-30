package com.ccm.project.domain.event;

import com.ccm.shared.event.DomainEvent;
import java.time.Instant;

/** Published when a user is removed from a project. */
public record ProjectMemberRemovedEvent(Long projectId, Long userId, Instant occurredAt) implements DomainEvent {
}
