# Construction Contract Management System — Architecture & Implementation Plan

> Status: **REVISED per user decisions (A1, A2, A7 decided; A2 revised back to both main & sub contracts) — awaiting final approval before any application code is generated.**
> Source requirements: `docs/PROJECT_SPEC.md`

---

## 1. Requirements analysis & identified ambiguities

### 1.1 What the system must do (inferred core domain)

A contractor/owner-side system that manages the lifecycle of construction contracts:

1. Organizations and users log in and are assigned roles.
2. Projects are created; users are attached to projects.
3. Business partners (suppliers, subcontractors, consultants) are registered.
4. Contracts are created per project, with a partner as the counterparty, with contract amount, terms, and attached documents.
5. Contracts go through an approval workflow before becoming effective.
6. Approved contracts can be changed via change orders (each change also goes through approval and adjusts the contract value).
7. Payments (progress payments / advances / final payments) are applied for, approved, and recorded against the contract.
8. At contract completion, a final settlement is computed and approved (contract value + changes − payments − retention, etc.).
9. All actions on financial objects are audited; approved financial records are immutable.

### 1.2 Ambiguities requiring your decision

| # | Decision | Status |
|---|----------|--------|
| A1 | Currency | **DECIDED: Multi-currency.** Every monetary field is stored with a `currency_code CHAR(3)` (ISO 4217, e.g. CNY/USD). A shared `Money` value object (amount + currency) prevents mixing currencies in arithmetic. Reporting aggregates in a functional currency (organization default, CNY) use a monthly `exchange_rate` table — see §4 note. |
| A2 | Contract types | **DECIDED (revised): Both main contracts and subcontracts.** `contract_type ENUM('MAIN','SUB')` — 'MAIN' = contract with the owner, 'SUB' = contract with a partner (subcontractor/supplier/consultant). The column remains extensible for future types. |
| A3 | Approval workflow shape | Accepted default: **configurable linear chains** of approver roles per object type. Graph-based/multi-branch flows deferred (Flowable later, per spec §18). |
| A4 | Payment model | Accepted default: progress payments by **completed value percentage**, plus advance payment and retention (e.g., 5% quality-retention) handled as fields on the payment. |
| A5 | Document storage backend | Accepted default: local filesystem volume (Docker) behind a storage abstraction interface (`DocumentStorage`), S3/MinIO adapter later. |
| A6 | Authentication | Accepted default: username + password, BCrypt, JWT access/refresh tokens. No SSO in MVP. |
| A7 | UI language | **DECIDED: English-first.** All UI text in English by default, with the i18n message-catalog structure in place so a Chinese (or any) locale can be added without code changes. Backend error codes are language-neutral. |
| A8 | Multi-tenancy | Accepted default: single deployment, shared database; all data scoped by `organization_id` and enforced at the service layer (row-level filters). |
| A9 | Tax handling | Accepted default: contracts/payments store amounts excluding VAT plus a `tax_rate` field; tax-inclusive totals computed. |
| A10 | BOQ / bill-of-items detail | Accepted default: contract **amount totals and a simple item list** (name, quantity, unit price). Full BOQ import (Excel) is post-MVP. |

> Decisions above are locked for implementation. Multi-currency (A1), both main & sub contract types (A2), and English-first UI (A7) are user decisions.

---

## 2. System architecture

### 2.1 Shape

**Modular monolith, package-by-feature.** One deployable Spring Boot application + one Vue SPA, fronted by Nginx in Docker Compose. Modules communicate internally via application services and domain events (Spring `ApplicationEvent`); they never reach into each other's repositories.

```
┌────────────────────────────────────────────────────────────┐
│  Nginx (static Vue SPA + reverse proxy /api → backend)     │
└──────────────────────────────┬─────────────────────────────┘
                               │
┌──────────────────────────────▼─────────────────────────────┐
│  Spring Boot 3.5 (Java 21)                                 │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌───────────────┐  │
│  │ identity │ │ project  │ │ partner  │ │ contract      │  │
│  ├──────────┤ ├──────────┤ ├──────────┤ ├───────────────┤  │
│  │ workflow │ │ document │ │ change-  │ │ payment       │  │
│  │          │ │          │ │  order   │ │               │  │
│  ├──────────┴──────────┴──────────┴──┴───────────────┤  │
│  │ settlement      │  audit & reporting (event-driven)│  │
│  └─────────────────┴──────────────────────────────────┘  │
│  shared kernel: security, errors, money, events, auditing  │
└──────────────────────────────┬─────────────────────────────┘
                               │
┌──────────────────────────────▼─────────────────────────────┐
│  MySQL 8.4 (Flyway-managed schema)   +  file volume        │
└────────────────────────────────────────────────────────────┘
```

### 2.2 Version choices

| Component | Choice | Rationale |
|---|---|---|
| Java | 21 LTS | Per spec. |
| Spring Boot | **3.5.x** (current supported line for Java 21) | Spring Security 6, Hibernate 6/7, Spring Data 3.5. |
| Security | Spring Security 6, JWT (nimbus-jose-jwt via `spring-boot-starter-oauth2-resource-server`) | Stateless, standards-based, no extra dependency. |
| API docs | `springdoc-openapi-starter-webmvc-ui` (Swagger UI at `/swagger-ui.html`) | Spec requires OpenAPI. |
| Mapping | Hand-written mappers (or MapStruct if agreed) | Keep DTO mapping explicit and reviewable. |
| Tests | JUnit 5, Mockito, Testcontainers `mysql:8.4`, MockMvc | Spec. |

### 2.3 Module layout convention

```
com.ccm
├── shared/            # kernel: error model, money utils, security utils, event bus, audit hooks
├── identity/          # orgs, users, roles, memberships
│   ├── api/           # REST controllers + DTOs (thin)
│   ├── application/   # use-case services, transactions, authorization checks
│   ├── domain/        # entities, value objects, domain events, repository interfaces
│   └── infrastructure/# JPA repositories, config
├── project/
├── partner/
├── contract/
├── workflow/
├── document/
├── changeorder/
├── payment/
├── settlement/
└── audit/             # audit event listener, reporting queries
```

Dependency rules (enforced by review, optionally ArchUnit test):

- `shared` depends on nothing inside the app.
- `identity`, `project`, `partner`, `document`, `workflow` are **foundation modules**; they may depend on `shared` and each other only in limited ways (e.g., `project` needs `identity` for users).
- `contract` → project, partner, workflow, document.
- `changeorder` → contract.
- `payment` → contract, changeorder, workflow.
- `settlement` → contract, payment, workflow.
- `audit` → listens to events from all modules; depends on nothing else at compile time beyond `shared` event contracts.
- Cross-module reads go through the owning module's **application service or a read-model query service** — never through foreign repositories.

### 2.4 Cross-cutting decisions

- **Money**: `BigDecimal` amounts in Java, always paired with an ISO 4217 currency code via a shared `Money` value object; `DECIMAL(18,2)` + `currency_code CHAR(3)` in MySQL; arithmetic refuses to mix currencies. FX conversion for reporting only, via a `exchange_rate` table (base currency = organization's functional currency, default CNY).
- **Transactions**: `@Transactional` at the application-service boundary only.
- **Optimistic locking**: `version BIGINT` + JPA `@Version` on all mutating aggregates (contract, change order, payment application, settlement, partner, project).
- **Authorization**: two layers — (1) RBAC via Spring Security (`ROLE_ADMIN`, `ROLE_CONTRACT_MANAGER`, `ROLE_FINANCE`, `ROLE_VIEWER`, `ROLE_APPROVER`); (2) resource-level checks in application services (e.g., only project members may touch that project's contracts) via a `ProjectAccessService`.
- **Immutability of approved records**: contracts/change orders/payments/settlements move through a state machine (`DRAFT → IN_APPROVAL → APPROVED → ...`). `UPDATE` endpoints reject anything not in an editable state; the state machine lives in the domain layer and is unit-tested exhaustively. Corrections after approval happen only via a new amendment/reversal document, never by editing.
- **Audit**: domain events → `AuditEvent` listener → `audit_event` table (actor, action, entity type/id, before/after JSON, timestamp). Read-only API for auditors.
- **Errors**: RFC 7807 problem+json responses with stable error codes; a shared `@RestControllerAdvice`.
- **No credentials in code**: all secrets via environment variables in `docker-compose.yml` and `.env` (git-ignored); `application.yml` uses `${ENV:default}` placeholders only.

---

## 3. Module definitions & dependencies

| Module | Owns | Publishes events | Consumes |
|---|---|---|---|
| **identity** | Organizations, users, roles, user-role assignments, memberships | `UserCreated`, `UserDeactivated` | — |
| **project** | Projects, project members (links users ↔ projects with a project role) | `ProjectCreated`, `MemberAdded/Removed` | identity (user existence) |
| **partner** | Business partners, partner contacts, qualification files (as documents) | `PartnerRegistered`, `PartnerUpdated` | — |
| **contract** | Contracts, contract items, contract–partner link, contract state machine | `ContractCreated`, `ContractApproved`, `ContractAmended` | project, partner, workflow, document |
| **workflow** | Approval definitions (per object type), approval instances, tasks, decision records | `ApprovalCompleted`, `ApprovalRejected` | identity (approvers) |
| **document** | Document metadata + versioned file bytes (version chain, checksum, visibility) | `DocumentUploaded`, `DocumentVersionAdded` | — |
| **changeorder** | Change orders, change items, cumulative-change tracking | `ChangeOrderApproved` | contract, workflow, document |
| **payment** | Payment applications, payment records, retention tracking | `PaymentApproved`, `PaymentRecorded` | contract, changeorder, workflow |
| **settlement** | Final settlements, settlement items, balances | `SettlementApproved` | contract, payment, workflow |
| **audit** | Audit events, audit trail API, MVP reports (contract value by project/status, payment totals) | — | all (via events only) |

MVP workflow is a **generic engine**: any aggregate can start an approval by creating an `ApprovalInstance` referencing `(object_type, object_id)`; approvers configured as an ordered list of roles per object type; each step is claimed/decided by a user holding that role; on final step the engine publishes `ApprovalCompleted` and the owning module transitions its state.

---

## 4. Initial database schema (Flyway)

Naming: snake_case, singular table names, `id BIGINT UNSIGNED AUTO_INCREMENT` PKs (surrogate), FKs named `fk_<table>_<ref>`, indexes on all FK and query columns. All money `DECIMAL(18,2) NOT NULL`. All user-owned rows carry `created_by`, `created_at`, `updated_by`, `updated_at`.

### V1 — identity

- `organization` (id, code UQ, name, status, …)
- `app_user` (id, username UQ, password_hash, full_name, email, phone, status, organization_id FK)
- `role` (id, code UQ, name, description) — seeded: ADMIN, CONTRACT_MANAGER, FINANCE, APPROVER, VIEWER
- `user_role` (user_id FK, role_id FK, PK(user_id, role_id))

### V2 — project

- `project` (id, organization_id FK, code, name, owner, location, start_date, planned_end_date, status, budget DECIMAL(18,2), budget_currency CHAR(3), description, version, …; UQ(org_id, code))
- `project_member` (id, project_id FK, user_id FK, project_role ENUM('MANAGER','ENGINEER','FINANCE','VIEWER'), UQ(project_id, user_id))

### V3 — partner

- `business_partner` (id, organization_id FK, code UQ within org, name, partner_type ENUM('SUPPLIER','SUBCONTRACTOR','CONSULTANT','OWNER','OTHER'), tax_no, legal_rep, contact_phone, address, bank_name, bank_account, status, version, …)
- `partner_contact` (id, partner_id FK, name, position, phone, email, is_primary)

### V4 — contract

- `contract` (id, contract_no UQ, organization_id FK, project_id FK, partner_id FK, contract_type ENUM('MAIN','SUB'), name, currency_code CHAR(3), sign_date, effective_date, original_amount DECIMAL(18,2), tax_rate DECIMAL(5,4), status ENUM('DRAFT','IN_APPROVAL','APPROVED','ACTIVE','COMPLETED','TERMINATED','CANCELLED'), current_amount DECIMAL(18,2) — original + approved changes, paid_amount DECIMAL(18,2) — denormalized, maintained transactionally, retention_rate, warranty_end_date, remarks, version)
- `contract_item` (id, contract_id FK, item_no, name, unit, quantity DECIMAL(18,4), unit_price DECIMAL(18,2), amount DECIMAL(18,2)) — currency inherited from the parent contract
- `contract_counterparty_signer` (id, contract_id FK, name, position, signed_at) — optional signer record

### V5 — document

- `document` (id, organization_id FK, object_type ENUM('CONTRACT','CHANGE_ORDER','PAYMENT','SETTLEMENT','PARTNER','PROJECT'), object_id BIGINT, category ENUM('CONTRACT_SCAN','CHANGE_DOC','PAYMENT_VOUCHER','DRAWING','OTHER'), name, current_version INT, status, created_by FK)
- `document_version` (id, document_id FK, version_no INT, file_name, storage_path, mime_type, size_bytes BIGINT, sha256 CHAR(64), uploaded_by FK, uploaded_at; UQ(document_id, version_no))

### V6 — workflow

- `approval_definition` (id, organization_id FK, object_type ENUM('CONTRACT','CHANGE_ORDER','PAYMENT','SETTLEMENT'), name, version INT, steps JSON — ordered list of {step_no, role_code, description}, active BOOL)
- `approval_instance` (id, definition_id FK, object_type, object_id, status ENUM('PENDING','APPROVED','REJECTED','CANCELLED'), current_step INT, submitted_by FK, submitted_at, finished_at)
- `approval_task` (id, instance_id FK, step_no, role_code, assignee_id FK NULL, status ENUM('PENDING','CLAIMED','APPROVED','REJECTED'), decided_by, decided_at, comment)

### V7 — change order

- `change_order` (id, change_no UQ, contract_id FK, organization_id FK, title, reason, amount DECIMAL(18,2) — signed, can be negative, tax_rate, status ENUM('DRAFT','IN_APPROVAL','APPROVED','REJECTED','CANCELLED'), change_date, version) — currency inherited from the parent contract; a change order cannot be created against a contract whose currency differs
- `change_order_item` (id, change_order_id FK, contract_item_id FK NULL, name, unit, quantity, unit_price, amount)

### V8 — payment

- `payment_application` (id, payment_no UQ, contract_id FK, organization_id FK, type ENUM('ADVANCE','PROGRESS','SETTLEMENT','RETENTION_RELEASE'), period_label, applied_amount DECIMAL(18,2), retention_amount DECIMAL(18,2), net_amount DECIMAL(18,2), completed_ratio DECIMAL(5,4), status ENUM('DRAFT','IN_APPROVAL','APPROVED','REJECTED','PAID','CANCELLED'), planned_pay_date, version) — currency inherited from the parent contract
- `payment_record` (id, payment_application_id FK, paid_amount DECIMAL(18,2), paid_at, payment_method, voucher_document_id FK → document, created_by) — the finance confirmation that money actually moved

### V9 — settlement

- `final_settlement` (id, settlement_no UQ, contract_id FK, organization_id FK, original_amount, total_change_amount, settlement_amount DECIMAL(18,2), total_paid_amount, retention_held, retention_released, balance DECIMAL(18,2), status ENUM('DRAFT','IN_APPROVAL','APPROVED','CANCELLED'), settlement_date, version) — currency inherited from the parent contract
- `settlement_item` (id, settlement_id FK, contract_item_id FK NULL, name, quantity, unit_price, amount)

### V10 — audit

- `audit_event` (id BIGINT, occurred_at, actor_id FK NULL, actor_username, organization_id, action VARCHAR(64) — e.g. `CONTRACT_APPROVED`, object_type, object_id, before_json JSON NULL, after_json JSON NULL, ip_address) — insert-only, indexed (object_type, object_id), (organization_id, occurred_at)

### V11 — exchange rates (multi-currency support)

- `exchange_rate` (id, base_currency CHAR(3), quote_currency CHAR(3), rate DECIMAL(18,8), effective_from DATE, created_by FK; UQ(base_currency, quote_currency, effective_from)) — used only for reporting aggregation in the organization's functional currency; contract/change/payment/settlement documents are always kept in their original currency.

### Later migrations (not MVP)

Excel BOQ import staging tables, S3 storage adapter, Flowable integration tables, report aggregates/materialized summaries, additional UI locales.

---

## 5. MVP REST API surface (`/api/v1`, JSON, JWT bearer)

Auth is covered by `shared`/`identity`:

| Method & path | Purpose | Roles |
|---|---|---|
| `POST /auth/login` | username/password → access + refresh JWT | public |
| `POST /auth/refresh` | refresh token → new access token | any |
| `GET  /auth/me` | current user profile + roles | any |

Identity:

- `GET/POST /organizations` (admin), `GET/PUT /organizations/{id}`
- `GET/POST /users`, `GET/PUT /users/{id}`, `POST /users/{id}/roles`, `PUT /users/{id}/status`

Projects:

- `GET/POST /projects`, `GET/PUT/DELETE /projects/{id}` (DELETE = cancel, only if no contracts)
- `GET/POST /projects/{id}/members`, `DELETE /projects/{id}/members/{userId}`

Partners:

- `GET/POST /partners`, `GET/PUT /partners/{id}` (status change only via dedicated endpoint)
- `GET/POST /partners/{id}/contacts`

Contracts:

- `GET/POST /contracts?projectId=&status=&partnerId=`, `GET/PUT/DELETE /contracts/{id}` (delete only in DRAFT)
- `PUT /contracts/{id}/items` (replace item list while DRAFT)
- `POST /contracts/{id}/submit` (DRAFT → IN_APPROVAL, starts workflow)
- `POST /contracts/{id}/activate` (APPROVED → ACTIVE, contract manager)
- `GET /contracts/{id}/summary` (amounts, changes, payments, balance)

Workflow:

- `GET/POST /approval-definitions` (admin, per object type)
- `GET /approval-tasks?assignee=me`, `POST /approval-tasks/{id}/claim`, `POST /approval-tasks/{id}/decision` {approve|reject, comment}
- `GET /approvals?objectType=&objectId=` (history for any object)

Documents:

- `POST /documents` (multipart upload → creates version 1), `POST /documents/{id}/versions` (new version)
- `GET /documents/{id}`, `GET /documents/{id}/versions`, `GET /documents/{id}/versions/{no}/content` (download, owner-checked)
- `GET /documents?objectType=&objectId=`

Change orders:

- `GET/POST /change-orders?contractId=`, `GET/PUT /change-orders/{id}` (DRAFT only)
- `POST /change-orders/{id}/submit` (approval; on approve → contract.current_amount updated transactionally)

Payments:

- `GET/POST /payment-applications?contractId=`, `GET/PUT /payment-applications/{id}` (DRAFT only)
- `POST /payment-applications/{id}/submit` (approval; business rule: cumulative approved payments + this ≤ contract.current_amount × policy)
- `POST /payment-applications/{id}/records` (finance marks PAID, attaches voucher document)

Settlement:

- `GET/POST /settlements?contractId=` (system proposes amounts from contract + changes + payments)
- `PUT /settlements/{id}` (DRAFT), `POST /settlements/{id}/submit`, on approve → contract COMPLETED

Audit & reporting:

- `GET /audit-events?objectType=&objectId=&from=&to=` (ADMIN/FINANCE)
- `GET/POST /exchange-rates` (ADMIN; list/upsert monthly rates used for functional-currency reporting)
- `GET /reports/contracts-by-project`, `GET /reports/payment-summary?projectId=`

All list endpoints support pagination (`page`, `size`, `sort`) and return `PageDTO<T>`. All write endpoints require the acting user's ID from the JWT, never from the request body.

---

## 6. Phased implementation plan

Each phase is a vertical slice: backend + frontend + migration + tests + build run + verification report.

| Phase | Scope | Key deliverables |
|---|---|---|
| **0. Skeleton** | Maven multi-module single app, Boot 3.5, Flyway wiring, Docker Compose (MySQL 8.4 + backend + nginx/SPA), shared kernel (error model, security config skeleton, OpenAPI), empty SPA scaffold with router/login shell, CI-ready build | `docker compose up` boots; Swagger UI reachable; `/api/v1/auth/*` returns 401 properly |
| **1. Identity & auth** | V1 migration; login/refresh/me; user & role CRUD; JWT issuance/validation; global exception handling; tests (unit + Testcontainers integration) | Can log in as seeded admin, manage users/roles |
| **2. Projects** | V2; project CRUD, project members, project-level access service | Project managers can only see/edit their projects |
| **3. Partners** | V3; partner & contact CRUD, partner status lifecycle | Partners selectable in contract forms |
| **4. Contracts + documents** | V4, V5; contract CRUD + items + state machine; document upload/versioning/download; contract summary | Contract created in DRAFT with documents; amounts enforced server-side |
| **5. Approval workflow** | V6; generic approval engine wired into contract submit; task claim/decide; on approve → contract APPROVED; audit events for all actions | End-to-end: draft → submit → approve → activate, full audit trail |
| **6. Change orders** | V7; change order lifecycle; on approve → contract.current_amount updated in same transaction | Approved change reflects in contract summary |
| **7. Payments** | V8; payment applications, approval, payment records, budget check | Paid amounts tracked; over-payment rejected |
| **8. Settlement** | V9; settlement proposal from system data, approval, contract completion | Balance computed and locked |
| **9. Audit, reporting & hardening** | V10 reporting endpoints; frontend polish (dashboards); ArchUnit dependency tests; security review pass; docs (ADR folder) | MVP complete |

Post-MVP backlog (recorded, not built now): Flowable integration, Excel BOQ import, S3 storage adapter, multi-currency, notifications (email/in-app), Playwright E2E suite, i18n completion.

### Testing strategy per phase

- **Unit**: domain state machines, business rules, mappers (Mockito for ports).
- **Integration**: repositories & application services against Testcontainers MySQL 8.4.
- **API**: MockMvc/WebMvcTest for controller+security slices.
- **Frontend**: Vitest unit tests for stores/components with API layer mocked.

---

## 7. Proposed repository layout

```
construction_contract_mgmt_oc/
├── docs/                  # PROJECT_SPEC.md, ARCHITECTURE.md, adr/
├── docker-compose.yml     # mysql, backend, nginx(frontend)
├── .env.example
├── backend/
│   ├── pom.xml
│   └── src/main/java/com/ccm/...   # per §2.3
│   └── src/main/resources/db/migration/  # V1__identity.sql ...
├── frontend/              # Vite + Vue 3 + TS + Element Plus
│   └── src/{api,modules,components,router,stores}
└── README.md
```

---

*End of plan. Awaiting approval and answers to §1.2 before code generation.*
