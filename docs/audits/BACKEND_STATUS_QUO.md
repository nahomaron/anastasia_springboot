# Anastasis backend status quo

Audit date **2026-12-07**. Audited staging at `ae373c543d0c0fa8dd549778733d67c78ce8eb5f`. Local application commit is one ahead of upstream staging. Static inspection. Implementation, successful test execution and deployed operation are separate claims.

## Contents

- [Executive assessment](#sec-1)
- [Repository and technology inventory](#sec-2)
- [Product and workflow coverage](#sec-3)
- [Architecture, data flow and engineering](#sec-4)
- [Data, API and integration boundaries](#sec-5)
- [Authorization, privacy and security](#sec-6)
- [Environment, operations, release and costs](#sec-7)
- [Testing, performance and technical debt](#sec-8)
- [Documentation and commercial readiness](#sec-9)
- [Findings and priorities](#sec-10)
- [Maturity and deployment decision](#sec-11)
- [Repository roadmap](#sec-12)
- [Verification limits](#sec-13)

<a id="sec-1"></a>

## Executive assessment

The server is the system of record for churches, people, ministry activity and money. It has substantial domain logic and test investment. A church registering an adult, approving membership or issuing a marriage certificate follows purpose-built workflows. Before entrusting it with parish records, the owner needs release-specific evidence of restricted visibility, successful recovery of records and files, and agreement between provider charges and church accounts. Overall server foundation 6/10. Approval for real records is withheld.

The application is a Java 21, Spring Boot 3.5.15 modular monolith built with the Maven wrapper. The deployed unit is a container, although domain modules, adapters and asynchronous consumers have different responsibilities. Controllers bind DTOs; services orchestrate repositories, JPA entities, MapStruct transformations and providers. Cross-package imports and the number of repositories used by workspace cleanup show that module boundaries are conventions. Payments goes further with use cases, domain events and a checkout saga. A separate service deployment per module would add operational work without addressing the current release gates.

<a id="sec-2"></a>

## Repository and technology inventory

See [source, package, route and test inventory](SOURCE_INVENTORY.md). Source lives under src/main/java and src/main/resources, with tests under src/test, load scripts under performance, wrappers at root, deployment under scripts/.github and the backup module under infra/aws. GitHub visibility verified public; detailed HTTP/security and database inventories are retained separately by the owner.

| Measure | Working source census |
| --- | --- |
| Application source files / physical lines | 958 / 70,214 |
| Test-root Java files or client specs | 218 |
| Files with JUnit declarations or client specs | 166 |
| Source and test path/content fingerprint (SHA-256) | dfb07f74e3b1ab079337dd64b368e944496f30593b908535dc9a2d54bc213db1 |

<a id="sec-3"></a>

## Product and workflow coverage

Implementation classes describe the ecosystem. The implementation anchor identifies this repository’s contribution. A listed mobile screen may have a broken or partial API contract. “Implemented” means source supports a core operation, not that all platforms, edge cases or deployments pass.

| Capability | User and workflow | Implementation anchor | Ecosystem implementation class | Boundary or missing verification |
| --- | --- | --- | --- | --- |
| F01 Identity and recovery | Everyone • register, activate, Google exchange, password reset and refresh | `src/main/java/com/anastasia/Anastasia_BackEnd/core/auth/controller/AuthController.java:146` | Implemented | Paired-client contract acceptance is pending. Email delivery is an external dependency. |
| F02 Second factor and device sessions | Account holder • enroll TOTP, verify challenges, regenerate backup codes and revoke sessions | `src/main/java/com/anastasia/Anastasia_BackEnd/core/auth/controller/UserController.java:94` | Partially implemented | Client-specific challenge flows need acceptance. |
| F03 Personal profile and preferences | Account holder • update preferences, avatar and recovery contact | `src/main/java/com/anastasia/Anastasia_BackEnd/core/auth/controller/UserController.java:94` | Implemented | Release-level proof of preference sync on mobile is missing. |
| F04 Tenant onboarding and checkout | Church owner • eligibility, hosted checkout, finalize and automatic sign-in | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/TenantOnboardingBillingController.java:173` | Partially implemented | Provisioning depends on callback ordering, email and provider configuration. |
| F05 Onboarding email verification | Prospective owner • send and verify code | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/OnboardingEmailVerificationController.java:33` | Implemented | Provider delivery and rate limits need environment evidence. |
| F06 Church directory and identity | Public visitors and clergy • discover churches and resolve a church number; admins maintain profiles | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/ChurchController.java:38` | Implemented | Public directory visibility and private image populations require a combined release test. |
| F07 Tenant workspace and subscription lifecycle | Owners and platform staff • create tenant, verify phone, update or unsubscribe | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/TenantController.java:150` | Implemented | Suspension, grace, destructive retention and restore need a rehearsal. |
| F08 Admin assignment and billing contacts | Owner • invite and activate delegated administrators and assign billing contact | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/TenantAdminAssignmentController.java:36` | Implemented | Multi-user delegation differs from a verified multi-tenant switcher. |
| F09 Plans and feature entitlements | Tenant administrator • resolve plan, upgrades and feature overrides | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/TenantEntitlementController.java:61` | Implemented | Each protected server action needs entitlement proof. |
| F10 Complimentary billing and discounts | Platform operator • billing overrides, expiry, plan grants, promotions and redemption | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/PlatformSubscriptionAdminController.java:56` | Implemented | Local billing treatment and provider invoicing must be reconciled. |
| F11 Demo tenants and resets | Platform operator • configure cloned demo template and reset demo content | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/PlatformSubscriptionAdminController.java:56` | Implemented | Demo access has separate retention logic from previously paying workspaces. |
| F12 Platform oversight and support access | Platform operator • overview, payments, priest assignments, support sessions and admin invitations | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/platform/admin/controller/PlatformAdminController.java:149` | Implemented | Support-session evidence and production operator approvals unverified. |
| F13 People access and transfers | Tenant admin • invite people, adjust permissions, approve transfers | `src/main/java/com/anastasia/Anastasia_BackEnd/core/auth/controller/UserController.java:94` | Implemented | Tenant and resource checks need to hold after a role or church changes. |
| F14 Role catalog | Administrator • create, list, update and delete roles | `src/main/java/com/anastasia/Anastasia_BackEnd/core/auth/controller/RoleController.java:30` | Implemented | Absence of a mobile equivalent is consistent with an admin workflow. |
| F15 Adult member registration | Registrar, priest and member • applications, approval, search, counts and lifecycle changes | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/MemberController.java:60` | Implemented | Mobile supplies a subset. Directory visibility is separately gated for launch. |
| F16 Children and guardian records | Registrar, priest and family • register children, search and approve | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/ChildController.java:54` | Implemented | Consent provenance and guardianship changes need operational evidence. |
| F17 Family relationships | Member • manage adult, child and external relationships | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/MemberController.java:60` | Partially implemented | Self relationship CRUD exists; complete household administration and all member routes unverified. |
| F18 Membership cards | Member and registrar • download, verify, choose template and revoke | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/MembershipCardController.java:40` | Implemented | Document access, revocation and offline copies require separate lifecycle decisions. |
| F19 Bulk communications and groups | Registrar • select members and initiate group or communication actions | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/MemberBulkActionController.java:34` | Implemented | Recipient limits and delivery reconciliation unmeasured. |
| F20 Clergy registration and rosters | Priests and administrators • register, manage roster and view assigned families | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/PriestController.java:62` | Implemented | Role-scoped roster differs from general directory. |
| F21 Staff administration | Church administrator • create staff, deactivate and reset credentials | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/staff/controller/StaffController.java:39` | Implemented | Mobile staff role views cover fewer management actions. |
| F22 Group membership and ministries | Leader and participants • invite, request to join, approve, assign managers and view members | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/groups/GroupController.java:55` | Implemented | Actual relationship visibility needs same-tenant negative tests. |
| F23 Event planning and visibility | Organizer and invitees • create, edit, assign managers, filter visible events | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/events/controller/EventController.java:57` | Implemented | Mobile list route alignment incomplete. |
| F24 Calendar and recurrence | Organizer • occurrences, series edits, individual or future changes | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/calendar/controller/CalendarController.java:70` | Implemented | Geez/calendar date logic has named tests; timezone/DST device parity unverified. |
| F25 Attendance and QR | Staff • mark present, absent, QR check-in and report attendance | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/events/controller/EventController.java:57` | Partially implemented | Client check-in acceptance is pending. |
| F26 Appointments | Member and staff • schedule, reschedule, manage assignments, status and participants | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/appointments/controller/AppointmentController.java:53` | Implemented | Mobile focuses on personal list and detail. |
| F27 Role dashboards | Managers, clergy and members • summaries and upcoming work | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/dashboard/controller/DashboardController.java:37` | Partially implemented | Dedicated mobile projections exist but client path and populated sections differ. |
| F28 Notifications and preferences | Recipient • inbox, unread counts, read/archive and delivery preferences | `src/main/java/com/anastasia/Anastasia_BackEnd/core/notification/controller/NotificationController.java:33` | Partially implemented | Verify each client’s inbox projection. Inbox does not establish native push. |
| F29 Email and feedback | Operator and recipient • email delivery, bounce and suppression processing | `src/main/java/com/anastasia/Anastasia_BackEnd/core/notification/controller/SesSnsWebhookController.java:30` | Implemented | SES sender verification, quotas and callback subscription unverified. |
| F30 SMS and WhatsApp | Recipient • optional phone channels with provider tracking | See domain notes | Backend only | Production defaults disable both. Successful submission alone cannot establish delivery. |
| F33 Baptism requests | Member • submit baptism request and list own requests | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/services/controller/MemberServiceRequestController.java:30` | Partially implemented | Attachment handling is incomplete. Other sacrament request pages include placeholders. |
| F34 Marriage case management | Couple and church staff • pairing, applications, draft, submission and documents | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/services/marriage/controller/MarriageCaseController.java:51` | Implemented | Confidential records require stricter access and retention than ordinary rosters. |
| F35 Marriage reviews and impediments | Secretary, confessor, diocese and admin • approvals, holds, corrections and overrides | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/services/marriage/controller/MarriageReviewController.java:79` | Implemented | Role transitions need end-to-end denial evidence. |
| F36 Marriage collaboration | Case participants and authorized staff • notes, reviews and audit history | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/services/marriage/controller/MarriageCaseCollaborationController.java:50` | Implemented | Field-level confidentiality and export boundaries unverified. |
| F37 Marriage ceremony and certificates | Registrar • sequence, prepare, issue, register and amend certificates | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/services/marriage/controller/MarriageCertificateController.java:25` | Implemented | Concurrent numbering and restoration require acceptance tests. |
| F38 Marriage scheduling and payments | Staff • record manual payments, confirm witnesses, assign priest and schedule ceremony | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/services/marriage/controller/MarriageOperationsController.java:25` | Implemented | Manual payment verification is distinct from card settlement. |
| F39 Giving and recurring contributions | Donor • start checkout or subscription with amount and currency | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/payments/web/controller/PaymentController.java:35` | Partially implemented | Web donation flow contains a Stripe placeholder; sandbox settlement unverified. |
| F40 Financial history and fund totals | Finance staff • list payment intents and fund aggregates | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/payments/web/controller/PaymentQueryController.java:28` | Implemented | Reporting period, refund and provider settlement agreement unverified. |
| F41 Chart of accounts and funds | Treasurer • initialize chart, maintain accounts and restricted funds | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/accounting/controller/AccountController.java:46` | Implemented | Accounting front end is feature-gated. |
| F42 Income, expense and transfers | Treasurer • post entries, transfer funds and inspect transactions | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/accounting/controller/TransactionController.java:69` | Implemented | Open/close period, audit-grade reconciliation and legal retention unverified. |
| F43 Reconciliation and accounting IO | Treasurer • reconcile statement, import/export QuickBooks-format data | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/accounting/controller/ImportExportController.java:27` | Implemented | File interchange is evidenced; live QuickBooks sync unverified. |
| F44 Reports and analytics | Treasurer and church admin • financial, attendance and membership reports and exports | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/accounting/controller/ReportController.java:25` | Implemented | Screen exports do not establish a full tenant export. |
| F45 Private image assets | Account owner and staff • request upload, finalize and retrieve authorized URLs | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/controller/ImageAssetController.java:46` | Partially implemented | Unpublished backend revision and web overlay; not every parent view carries an asset ID. |
| F46 Public contact and marketing | Visitors • view product pages and send inquiry | `src/main/java/com/anastasia/Anastasia_BackEnd/modules/publiccontact/controller/PublicContactController.java:30` | Implemented | Support response workflow and delivery SLA unverified. |
| F48 Localization | Users • English and Tigrinya UI, backend messages and locale headers | See domain notes | Partially implemented | Catalog completeness and device translations unverified. |
| F50 Full tenant portability | Owner • export full related records and assets before offboarding | See domain notes | Unable to verify | Accounting and reporting exports are narrower than whole-workspace recovery. |

<a id="sec-4"></a>

## Architecture, data flow and engineering

The request chain validates identity, binds the current tenant, enforces support-access governance, invokes controller method security and passes work to domain services. A recorded user session carries roles and permissions. BCrypt handles password hashes. Google OAuth uses a ticket exchange. Login may require a second-factor challenge. TOTP, backup codes, recovery email, password reset and per-session revocation have implementation evidence in UserController, AuthController and AuthServiceImpl. Refresh verifies stored session state and invalidates old bearer credentials. The forgot-password response is generic; other identity flows require separate enumeration reviews. SessionCreationPolicy.IF_REQUIRED permits OAuth session behavior. CSRF uses a cookie repository with explicit exceptions. A per-origin configuration is required for cookies and browser requests.

TenantFilter compares a supplied tenant to the authenticated principal and clears context in finally. A platform operator path can intentionally execute outside normal tenant scope. Service and repository policies scope reads, lists, exports, relationships and worker jobs. Group membership, priest assignments and family ownership can be narrower than the church. Tenant-aware cache keys and repository methods exist. A shared database with tenant columns does not by itself constrain every future query. The local owner register contains the method-level review. A tenant transfer or support session should be tested before and after revocation; simultaneous membership in several independent workspaces and safe switching were not established.

An image upload begins with a typed and sized intent, then a direct signed upload and metadata check before an opaque identifier is attached to a domain record. The authorized read issues another short-lived URL. S3 can scale transfer separately from the API, but URL expiry affects the UI and a previously issued URL has a residual lifetime. V41 belongs to the audited local revision. The branch used for publishing documentation intentionally bases on the upstream staging revision, which predates V41. This makes the source SHA above essential.

Notifications include inbox persistence, WebSocket delivery, templates, SES and optional SMS/WhatsApp providers. Feedback is accepted through a verified SNS integration; suppression and fair-use controls have migrations. Payment initiation persists a tenant-scoped idempotency key, amount in minor units and an event. The optional outbox relay publishes batches, tracks failure time and schedules retries. Production configuration and the selected provider path determine whether downstream consumers run. An acknowledged webhook, an internal row and a settled payment represent different states.

Spring transactions cover operations such as checkout initiation and family updates. SQL uniqueness helps concurrent retries; it does not establish atomicity with an external payment provider. Inspect lock/isolation behavior and replay results for accounting, cancellation and certificate sequence issuance. Scheduled retention and cleanup make worker context and failure handling particularly important. OutboxRelayJob, TokenCleanupScheduler and TenantWorkspaceLifecycleService are separate background execution paths.
```mermaid
flowchart LR
Request --> Filters[Authentication and tenant context] --> Controller --> Service --> Repository --> DB[(PostgreSQL)]
Service --> Outbox --> Relay --> Consumers
Service --> ObjectStore[Cloud adapters]
```

```mermaid
sequenceDiagram
participant U as Client
participant A as Authentication service
participant D as User and session store
U->>A: Credentials or OAuth exchange
A->>D: Verify identity and challenge policy
opt Second factor required
A-->>U: Challenge
U->>A: Verification response
end
A-->>U: Access token and session, refresh cookie
U->>A: Authenticated request
U->>A: Refresh or revoke session
```

```mermaid
sequenceDiagram
participant U as Client
participant A as API
participant S as Object storage
U->>A: Request upload intent
A-->>U: Short-lived signed PUT
U->>S: Upload image
U->>A: Complete intent
A->>S: Check object metadata
A-->>U: Asset ID and expiring URL
U->>A: Request authorized read
```

<a id="sec-5"></a>

## Data, API and integration boundaries

PostgreSQL 16 is the local Compose engine; the deployed RDS major version is unknown. Flyway applies versioned SQL on startup. Hibernate DDL generation is disabled in the production profile. Local SQL defines tenant, church, adult, child, clergy, staff, user, group, calendar, audience, appointment, notification, payment, ledger and marriage tables plus join/history rows. UUIDs and numeric identities coexist. Payment amounts are integer minor units and account lines use decimal arithmetic. Foreign keys, tenant/idempotency uniqueness and status/time indexes support common lookups. External identifiers and name snapshots can legitimately duplicate information; their reconciliation is a maintenance obligation.

Entity and SQL history must be read together. application.yml:10 supplies DDL placeholders, including lifecycle dates, consent fields, soft-deletion fields and indexes. H2 compatibility and production PostgreSQL are different test surfaces. Gaps in Flyway version numbers alone are not an error. Dev seeders and app-ready listeners are profile/property dependent. Existing schema drift, orphan counts, index selectivity, query plans, pool limits and database isolation settings were not measured. Deletion includes soft status fields as well as later physical batch cleanup. A restore must reconnect files, memberships and ledger history. No customer database or backup was opened.
```mermaid
erDiagram
TENANT ||--o{ CHURCH : scopes
TENANT ||--o{ MEMBER : scopes
CHURCH ||--o{ EVENT : organizes
MEMBER ||--o{ FAMILY_RELATIONSHIP : owns
EVENT ||--o{ ATTENDANCE : records
TENANT ||--o{ PAYMENT_INTENT : scopes
TENANT ||--o{ FUND : defines
TENANT ||--o{ MARRIAGE_CASE : handles
```


Spring MVC has 374 method/path declarations in 51 controllers, including aliases and test helpers. Springdoc is present; production disables API docs. Page/List/HATEOAS, typed DTO and map responses coexist; local controller errors may bypass GlobalExceptionHandler formatting. Stable version prefix does not ensure wire compatibility. Detailed route/policy inventory is local.

<a id="sec-6"></a>

## Authorization, privacy and security

Relationship-aware file handling and scoped repositories are meaningful safeguards. Owner acceptance decisions R02, R04, R09, R10 and R16 are tracked separately. Review includes object authorization, provider authenticity, input validation, secrets and release controls. Neither static inspection nor current dependency declarations establish absence of vulnerabilities.

Database stores consent metadata and role grants. Backups and payment provider obligations outlive an individual app session.

<a id="sec-7"></a>

## Environment, operations, release and costs

Staging and production are defined at repository level. Staging changes trigger CI. A successful eligible staging run can build the matching head SHA, publish multi-architecture GHCR images and upload a digest manifest. Staging deployment consumes build metadata and invokes the SSM host deployment scripts. k6 and smoke workflows provide gates. Manual production promotion reads a selected build manifest, checks prior staging/load success for its SHA and deploys the image digest. A rollback selects a previous image; it cannot unwind a Flyway migration. Backward-compatible schema changes and independent data restoration are required. The historical CI result does not prove a deployment. GitHub default branch is main, development work here uses staging; branch conventions exceed what a local README can prove. Operator access, cost statements and actual deployed settings were unavailable.

| Workflow file | Events / branch evidence | Jobs |
| --- | --- | --- |
| `.github/workflows/backup-dr-evidence.yml` | workflow_dispatch, schedule  | evidence |
| `.github/workflows/build-image.yml` | workflow_run, workflow_dispatch [staging] | build-image, validate-arm64 |
| `.github/workflows/ci.yml` | push, pull_request [main, dev, staging] | compile, unit, integration, api, checkstyle, spotbugs, ci |
| `.github/workflows/dependency-review.yml` | pull_request [main, dev, staging] | dependency-review |
| `.github/workflows/deploy-staging.yml` | workflow_run, workflow_dispatch [staging] | deploy-staging |
| `.github/workflows/k6-load.yml` | workflow_run, workflow_dispatch [staging] | prepare, k6-load, summarize |
| `.github/workflows/promote-production.yml` | workflow_dispatch  | promote-production |
| `.github/workflows/rollback.yml` | workflow_dispatch  | rollback |
| `.github/workflows/security.yml` | push, pull_request, workflow_dispatch, workflow_run [main, dev, staging] | gitleaks, container-security, security |

<a id="sec-8"></a>

## Testing, performance and technical debt

JUnit 5, Mockito, REST Assured, Spring integration tests and PostgreSQL Testcontainers appear in Maven configuration and source. Examples include MobileControllerTenantIsolationIT (other-tenant member/event denials and inbox scope), MemberServiceCacheIT, AuthSecurityTests, EventNegativeTests, TenantSubscriptionStripeWebhookServiceTest, TransactionServiceImplTests and TenantWorkspaceLifecycleServiceUnitTest. Negative cross-tenant tests do not settle same-tenant unrelated access. Unit doubles cannot establish provider settlement, Flyway upgrade or real email delivery. The CI workflow separates compilation, unit, integration, API, Checkstyle and SpotBugs. Security adds Gitleaks and container checks; dependency review is PR-scoped. Local Surefire and JaCoCo files exist without demonstrated provenance for the audited revision. No coverage percentage asserted. GitHub CI and Security succeeded for preceding remote staging d02c9c0 (runs 41156626493 and 41156626359); no passing result assigned to ae373c5.

Evaluate record lookups, report sizes, lifecycle transaction length, tenant-aware cache invalidation and relay concurrency on realistic data. Health checks and console logs establish only basic liveness.

<a id="sec-9"></a>

## Documentation and commercial readiness

Backend README centers on accounting; specialist docs cover CI, backup, billing overrides, S3 migration and authorization. No single source proves a successful paid lifecycle. Distinguish effective price/entitlement from provider settlement. Nondestructive acceptance must include first charge, retry, refund, cancellation and export.

<a id="sec-10"></a>

## Findings and priorities

B = backend, W = web, M = mobile, I = infrastructure. Effort S/M/L is relative. Sensitive findings are referenced by ID for the owner.

| ID and area | Scope | Finding | Evidence | Severity | Confidence | Priority | Blocks | Impact and remediation | Effort / dependency |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| R02 Member visibility | B,M | Owner review required for member visibility. | Restricted owner finding R02 | High | High | P1 | Real records | Obtain the acceptance evidence in the private register before the listed gate. | M / Approved role/relationship matrix |
| R03 Disaster recovery | B,I | Two recovery contracts disagree; a timed restore at either target is unverified. | backup-dr-evidence.md:33; terraform-architecture.md:286 | High | High | P1 | Real records | A backup may be unavailable, incomplete or too slow. Restore a synthetic tenant with files and reconcile ledger and counts. | M / Backup operator and isolated restore environment |
| R04 Image lifecycle | B,W | Owner review required for image lifecycle. | Restricted owner finding R04 | High | High | P1 | Real private files | Obtain the acceptance evidence in the private register before the listed gate. | M / Paired release and object policy |
| R05 Mobile contracts | M,B | Owner review required for mobile contracts. | Restricted owner finding R05 | High | High | P1 | Mobile pilot | Obtain the acceptance evidence in the private register before the listed gate. | M / Versioned API fixtures |
| R08 Release control | W,B | Owner review required for release control. | Restricted owner finding R08 | High | High | P1 | Customer releases | Obtain the acceptance evidence in the private register before the listed gate. | S / Repository and hosting owners |
| R09 Async financial delivery | B | Owner review required for async financial delivery. | Restricted owner finding R09 | High | High | P1 | Charging customers | Obtain the acceptance evidence in the private register before the listed gate. | M / Provider sandbox and release configuration |
| R10 Offboarding and portability | B,W | Owner review required for offboarding and portability. | Restricted owner finding R10 | High | High | P1 | Paying customers | Obtain the acceptance evidence in the private register before the listed gate. | L / Approved retention schedule and backup |
| R11 Infrastructure reproducibility | I,B | Workspace IaC covers backup resources. The broader network, compute, DNS and data plane are described in a design. | infra/aws/backup-dr/main.tf; infrastructure/docs/terraform-architecture.md | High | High | P1 | Production | Rebuilding a failed environment depends on external state and operators. Obtain authoritative plans and exercise clean recovery. | L / Platform owner and state evidence |
| R12 Operational detection | B,I | Console logging and health probes exist; alert routing, provider failure alarms, log retention and actionable dashboards lack live evidence. | logback-spring.xml:4; backup-dr-evidence.yml; design §22 | Medium | Medium | P1 | On-call signoff | Delayed detection or lengthy incident investigation. Demonstrate alarms, escalation and recovery with synthetic failures. | M / Service owner |
| R15 Rate limiting and scaling | B | Owner review required for rate limiting and scaling. | Restricted owner finding R15 | Medium | High | P2 | Scale out | Obtain the acceptance evidence in the private register before the listed gate. | S / Traffic measurements |
| R16 Confidential logging | B | Owner review required for confidential logging. | Restricted owner finding R16 | High | High | P1 | Real communications | Obtain the acceptance evidence in the private register before the listed gate. | S / Notification and operations owners |
| R17 Code ownership and complexity | B,W | Large lifecycle services coordinate many repositories; feature pages combine data, display and orchestration. | TenantWorkspaceLifecycleService:91; largest units in source inventories | Medium | High | P2 | No | Small changes can affect unrelated workflows. Extract tested responsibilities as features change. | M / Regression fixtures |
| R20 Architecture documentation | I,W,B,M | Design, CI and gap-analysis documents describe different points in time and some use machine-local links. | terraform-architecture.md:45; frontend-cicd.md; mobile-gap-analysis.md:60 | Low | High | P3 | No | Reviewers can choose an obsolete operating procedure. Date each authority and tie evidence to a revision. | S / Service owners |
| R21 Commercial verification | B,W | Plan grants and billing overrides are distinct from actual settlement. No revision-matched full paid lifecycle receipt was established. | platform-admin-billing-overrides.md; OnboardingStripeWebhookService:171 | High | Medium | P1 | Paying customers | Access can diverge from what a church was charged. Reconcile discount, expiry, retry, cancellation and restoration with actual provider events. | M / Stripe sandbox and finance owner |
| R24 Migration reproducibility | B | Several Flyway scripts substitute substantial DDL supplied by profile configuration. A SQL-only review misses constraints and columns. | application.yml:10–95; db/migration/V10__members_children_feature_overrides.sql | Medium | High | P2 | Schema change signoff | Profile changes can alter fresh schema creation. Compare upgraded and fresh PostgreSQL schemas under release settings. | M / Baseline database fixture |

<a id="sec-11"></a>

## Maturity and deployment decision

| Area | Maturity / 10 | Confidence | Basis | Next evidence |
| --- | --- | --- | --- | --- |
| Backend engineering | 6 | High | Transactional services, mapped DTOs and domain tests coexist with large cross-domain lifecycle classes. | Split high-risk transitions behind characterization tests. |
| Database architecture | 6 | High | Versioned relational migrations, keys and payment uniqueness; configuration injects DDL. | Compare actual constraints, index plans and restore integrity with the intended schema. |
| Multi-tenancy | 5 | High | Principal comparison, scoped repositories and cross-tenant tests; relationship enforcement is uneven. | Demonstrate cross-tenant, same-tenant unrelated, delegated and revoked access across domains. |
| Authentication | 6 | High | BCrypt, verified challenges, rotating session workflows and OAuth; clients differ. | Exercise sign-in and revocation on all supported clients and provider failure modes. |
| Automated testing | 6 | High | Substantial API, unit and integration suites; important flows rely on mocks or have no matched run. | Capture exact-revision negative, replay and device acceptance results. |
| Disaster recovery | 3 | High | Restore runbook and backup module exist; targets conflict and restore results unavailable. | Agree objectives and complete timed database-plus-files restoration. |

| Use | Decision | Conditions |
| --- | --- | --- |
| Internal development | Ready | Existing workspace supports inspection and iteration. A fresh mobile checkout lacks the observed overlay. |
| Demonstration | Conditionally ready | Use synthetic churches, identify mock features and rehearse a supported path. |
| Controlled testing | Conditionally ready | Isolated synthetic fixtures, provider test mode and paired source revisions. |
| Pilot churches | Not ready | A real-data pilot needs relationship authorization, restore and consent acceptance first. |
| Real customer data | Not ready | Close privacy, release, retention and recovery gates. |
| Paying customers | Not ready | Reconcile renewals, discounts, cancellation, reporting and recovery. |
| Public commercial launch | Not ready | Demonstrate operations, support, legal/technical alignment and supported-client workflows. |
| Large-scale adoption | Not ready | Capacity unknown; measure before assigning service levels. |

<a id="sec-12"></a>

## Repository roadmap

1. Establish role and relationship denial coverage, callback replay and ledger reconciliation.
2. Rehearse database and asset restore, migration rollback compatibility and operator alert delivery.
3. Bound expensive queries, simplify lifecycle orchestration under tests and maintain versioned contracts.

<a id="sec-13"></a>

## Verification limits

Static audit dated 2026-12-07. Branch settings and release metadata are time-specific. No new test runs, builds, deployment, provisioning, DB access, billing transactions or customer-record reads. Evidence in the source inventory identifies concrete files. Review is partial for line-by-line business logic, transitive licensing, every ownership predicate and production telemetry. App stores, cloud resources, third-party settings, restore time and actual costs were not verified.

## Data integrity and environment-specific behavior

AccountRepository requests a pessimistic write lock when resolving an account for update. TransactionServiceImpl constructs debit and credit lines, validates journal entries and handles fees and net/gross settlement. Payment migration V5 defines tenant-scoped uniqueness for idempotency keys. This combination supports retry safety locally. Release acceptance still needs reordered provider callbacks, partial failures and parallel postings with an independent reconciliation. TenantBillingOverrideService validates temporary end dates, percentage ranges and overlap windows; measure concurrent creation as well as sequential validation. See TransactionServiceImpl.java:210, AccountRepository.java:34, TenantBillingOverrideService.java:206 and V5__payments.sql:39.

The production profile configures PostgreSQL JDBC batching, a simple process-local cache, lazy initialization and Flyway-managed schema. Local Compose includes PostgreSQL 16 and optional infrastructure services. Cloud DB version, Hikari pool sizing and effective isolation level were unavailable. The default Spring health endpoint and console logs need an independent operator exercise to demonstrate actual service recovery.
