# ADR-0002: Status columns as VARCHAR + CHECK instead of MySQL ENUM

**Status:** Accepted (2026-11-28)

## Context

docs/ARCHITECTURE.md §4 sketches status columns as MySQL `ENUM('DRAFT', …)`.
Hibernate 6 schema validation (`ddl-auto: validate`, the engineering requirement)
is brittle against MySQL ENUM columns: the validator compares rendered types and
ENUM evolution requires table rebuilds.

## Decision

All enumerated columns are stored as `VARCHAR(n)` with an explicit `CHECK (col IN (…))`
constraint, mapped in Java with `@Enumerated(EnumType.STRING)`.

## Consequences

- Hibernate validation passes against plain `VARCHAR` metadata.
- Adding a status value later is a small migration (`ALTER TABLE … DROP CHECK / ADD CHECK`)
  instead of a column rebuild.
- DB-level enforcement is preserved (CHECK constraints are enforced by MySQL 8.4).
- Minor deviation from the schema sketch in the architecture doc; recorded here for traceability.
