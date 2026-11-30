# ADR-0001: Modular monolith with package-by-feature organization

**Status:** Accepted (2026-11-28)

## Context

The system must cover ten business modules (identity … audit) as a first deliverable,
with an evolution path toward extracting modules if scale ever demands it
(docs/PROJECT_SPEC.md, docs/ARCHITECTURE.md §2).

## Decision

Single Spring Boot deployable. Code organized by feature package (`com.ccm.identity`,
`com.ccm.project`, …), each with `api` / `application` / `domain` / `infrastructure`
sub-packages. Cross-module access only through application services or domain events
(Spring `ApplicationEvent`), never through another module's repositories.
`com.ccm.shared` holds the kernel (error model, security, money, events) and depends
on nothing else in the app.

## Consequences

- Fastest path to an MVP with real transactional consistency.
- Dependency rules are review-enforced now; an ArchUnit test is planned for Phase 9.
- Module boundaries follow the port/adapter pattern (repository interfaces in
  `domain`, JPA implementations in `infrastructure`) so later extraction is mechanical.
