package com.ccm.project.domain.event;

import com.ccm.shared.event.DomainEvent;
import com.ccm.project.domain.ProjectRole;
import java.time.Instant;

/** Published when the project role of a member changes. */
public record ProjectMemberRoleChangedEvent(Long projectId, Long userId, ProjectRole from, ProjectRole to,
                                            Instant occurredAt) implements DomainEvent {
}
