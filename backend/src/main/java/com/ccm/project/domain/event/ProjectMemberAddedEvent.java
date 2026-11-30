package com.ccm.project.domain.event;

import com.ccm.shared.event.DomainEvent;
import com.ccm.project.domain.ProjectRole;
import java.time.Instant;

/** Published when a user is added to a project. */
public record ProjectMemberAddedEvent(Long projectId, Long userId, ProjectRole role, Instant occurredAt)
        implements DomainEvent {
}
