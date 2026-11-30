package com.ccm.project.domain.event;

import com.ccm.shared.event.DomainEvent;
import com.ccm.project.domain.ProjectStatus;
import java.time.Instant;

/** Published when the status of a project changes (completed, reopened, cancelled). */
public record ProjectStatusChangedEvent(Long projectId, ProjectStatus from, ProjectStatus to, Instant occurredAt)
        implements DomainEvent {
}
