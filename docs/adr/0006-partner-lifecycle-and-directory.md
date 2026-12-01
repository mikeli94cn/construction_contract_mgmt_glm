# ADR-0006: Partner lifecycle and directory semantics

**Status:** Accepted (2026-11-30)

## Context

Phase 3 introduces business partners (docs/ARCHITECTURE.md §4 V3) whose acceptance is
"partners selectable in contract forms". The sketch defines a partner with a `status`
and a dedicated status endpoint, but not the concrete lifecycle or the read rules.

## Decision

**Lifecycle** (`PUT /api/v1/partners/{id}/status`, the only way to change status):

```
ACTIVE ⇄ SUSPENDED → BLACKLISTED → SUSPENDED (deliberate demotion; never directly ACTIVE)
```

- Only `ACTIVE` partners are contractable (`contractable` flag in every response; Phase 4
  contract forms must filter on it).
- Details and contacts can be edited while `ACTIVE` or `SUSPENDED`; a `BLACKLISTED` partner
  is a frozen record (any modification → `409 INVALID_STATE`).
- Lifting a blacklist goes to `SUSPENDED` first; full reactivation is an explicit second step.

**Reads:** partners are a shared directory of the organization. Every authenticated user of
the organization can list/read them (unlike projects, there is no membership concept);
users of other organizations get 404 and never appear in lists. Writes need the global
`ADMIN` or `CONTRACT_MANAGER` role and are always scoped to the caller's organization.

**Cross-module reads:** `PartnerQueryService` (`PartnerSummary` read model) is the door that
the contract module (Phase 4) uses to resolve counterparties; contracts will store
`partner_id` without a JPA association (ADR-0005).

**Repository note (fixed in Phase 3):** aggregate repositories must not `merge()` a *managed*
aggregate — Spring Data's `save()` merges because `@Version` marks loaded aggregates as
"not new", and merge copies NEW collection elements (members/contacts) into fresh managed
instances, so the caller's originals never receive their generated ids. `save()` therefore
flushes managed aggregates and persists only transient ones. Applied to the partner and
project repositories (the project module had the same latent trap).

## Consequences

- Contact ids are returned by `POST …/contacts` and can be updated/removed reliably.
- Deleting a contact that no longer exists answers 404 (missing-child errors in aggregate
  roots use `NotFoundException`, not `BusinessException(NOT_FOUND)`).
- Phase 4 contract creation must reject non-`contractable` partners server-side.
