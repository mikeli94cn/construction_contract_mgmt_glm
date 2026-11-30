package com.ccm.project.domain.event;

import com.ccm.shared.event.DomainEvent;
import java.time.Instant;

/** Published when a project is created. */
public record ProjectCreatedEvent(Long projectId, String code, String name, Long organizationId,
                                  Long createdById, Instant occurredAt) implements DomainEvent {
}
