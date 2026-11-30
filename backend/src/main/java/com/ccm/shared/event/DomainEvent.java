package com.ccm.shared.event;

/**
 * Marker for domain events published through Spring's {@code ApplicationEventPublisher}.
 * The audit module (Phase 9) listens to these to build the audit trail; modules never
 * depend on each other's internals for eventing.
 */
public interface DomainEvent {
}
