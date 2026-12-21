# Parakh (Healthcare Navigator) Backend — Security Audit

- **Repository:** `C:\Users\HP\parakh\backend`
- **Branch:** `feat/mubashshira-post-merge-updates` (originally audited on `feat/mubashshira-backend` commit `be145b3`)
- **Scope:** Static source-code and configuration security review across authentication, authorization, facility isolation, audit logging, query construction, validation, error handling, data exposure, pending routes, and concurrency.
- **Note:** Initial audit findings below are preserved verbatim as the baseline; see the **Remediation Status Update (2026-12-21)** table immediately below for current verification status.

---

## Remediation Status Update (2026-12-21)

| ID | Status | Evidence in Current Branch (`feat/mubashshira-post-merge-updates`) |
| --- | --- | --- |
| **SEC-01** | **FIXED** | `JWT_SECRET` has no fallback in `application.yml`; `JwtAuthFilter.validateAndBuildKey` rejects blank, short, placeholder, and low-entropy secrets (`ApplicationConfigTest`, `JwtSecretValidationTest`). |
| **SEC-02** | **FIXED** | `SecurityConfig` uses deny-by-default `.anyRequest().authenticated()` with explicit public GET allowlist (incl. `/api/v1/specialties`, `/api/v1/procedures`, `/api/v1/doctors`) and `POST /api/v1/compare` (`SecurityAuthorizationMvcTest`). |
| **SEC-03** | **OPEN (Ilma)** | `/api/v1/auth/**` login/registration/token-issuance controller is not yet implemented in this branch. |
| **SEC-04** | **OPEN (Team Decision)** | `JwtAuthFilter` now returns safe `503 SERVICE_UNAVAILABLE` on DB failures (`JwtAuthFilterTest`), but required `exp`/`iss`/`aud` claims and revocation await alignment with Ilma's auth module. |
| **SEC-05** | **FIXED** | Removed `OR al.user_id = ?` from `AuditService.listForAdmin(Long facilityId, boolean verify)` (`AuditServiceTest`). |
| **SEC-06** | **FIXED** | `AuditService.verifyChain()` now validates in bounded keyset-paginated batches (default `500`, `WHERE al.id > ? ORDER BY al.id ASC LIMIT ?`) with package-private `verifyChain(int batchSize)` (`AuditServiceTest`). |
| **SEC-07** | **PARTIALLY FIXED** | `FacilityRepository` now batches `IN (...)` clauses at `500` IDs; pushing full geo-filtering and pagination to SQL remains a future scalability task. |
| **SEC-08** | **FIXED** | `GlobalExceptionHandler` handles `ResponseStatusException` (fixes `DoctorController`), `405`, `415`, `404`, `409`, `503`, and logs unexpected `500` errors server-side without leaking internals. |
| **SEC-09** | **PARTIALLY FIXED** | `AdminService.createService` and `updateService` catch `DuplicateKeyException` and return `409 CONFLICT` (`AdminServiceTest`). Optimistic locking (`version`) not yet added (requires schema change). |
| **SEC-10** | **FIXED** | DB credential defaults moved exclusively to `application-local.yml` (`ApplicationConfigTest`). |
| **SEC-11** | **FIXED** | `FacilityService.search` computes `long fromLong = (long) page * size` before casting (`FacilityServiceTest`). |
| **SEC-12** | **FIXED** | `AdminRepository.updateService` and `deleteService` enforce `WHERE id = ? AND facility_id = ?` and return affected row counts (`AdminServiceTest`). |
| **SEC-14** | **FIXED** | `FacilityRepository` and `CatalogRepository` escape `\`, `%`, and `_` with `ESCAPE '\'` (`FacilityServiceTest`, `CatalogServiceTest`). |
| **SEC-15** | **PARTIALLY FIXED** | Added `@Size(max = 500)` on `AdminFacilityUpdateRequest.address` and length caps on `q`/`specialty`/`procedureCode` in `FacilityService` and `CatalogService`. |
| **SEC-16** | **FIXED** | `CompareService` computes overflow-safe midpoint and even-count median (`CompareServiceTest`). |
| **SEC-17** | **MITIGATED** | Under deny-by-default `.anyRequest().authenticated()`, `/swagger-ui.html` and `/v3/api-docs` now return `401` when unauthenticated (`SecurityAuthorizationMvcTest`). |
| **PR #5 Hardening** | **FIXED** | `DoctorRepository` uses `Locale.ROOT` and reuses `GeoUtils.distanceKm`; `DoctorController` rejects `NaN`/`Infinity`; `PlanController` and `PlanResourceController` use `PlanInputParser` + `ApiException` so invalid `Long`/`LocalDate`/`OffsetDateTime`/`Boolean` inputs return `400 VALIDATION_ERROR` and missing/unowned resources return `404 NOT_FOUND` in the standard envelope (`DoctorRepositoryTest`, `PlanValidationMvcTest`). |

---

## Executive Summary

| Severity | Count | Summary |
| --- | --- | --- |
| **Critical** | 0 | No confirmed directly exploitable SQL injection, RCE, or admin-route auth bypass in currently implemented endpoints. |
| **High** | 3 | Known hardcoded fallback `JWT_SECRET`, default-open `.anyRequest().permitAll()` with pending private routes, missing authentication/token-issuance implementation. |
| **Medium** | 7 | Missing JWT claim requirements (`exp`/`iss`/`aud`) & revocation, `AuditService#listForAdmin` cross-facility historical leakage on reassignment, unbounded global `audit_log` verification (DoS), unpaginated in-memory `FacilityRepository#findFiltered` (DoS / parameter limit), unhandled `DataIntegrityViolationException` on concurrent service writes & missing optimistic locking, catch-all exception handler masking 4xx errors without logging, default DB password fallback in `application.yml`. |
| **Low** | 12 | `page * size` integer overflow (`500`), defense-in-depth `facility_id` omitted in SQL `UPDATE`/`DELETE`, `403` vs `404` service ID enumeration, unescaped `LIKE` wildcards, missing `@Size`/length bounds (`address` & query params), `CompareService` `low + high` overflow edge case, `PUT /admin/services/{id}` preserving `synthetic`, public Swagger UI exposure, missing method-level security & DB-level `audit_log` immutability, cache eviction before TX commit / global advisory lock contention, missing security event logging / rate limiting, non-root container / `COPY data`. |

> *Total cataloged items: 0 Critical, 3 High, 7 Medium, 12 Low (22 findings).*

### Positive Security Controls Observed

- **No SQL injection found:** Every dynamic SQL parameter across `FacilityRepository`, `AdminRepository`, `AuditService`, and `JwtAuthFilter` uses JDBC `?` bind variables. `.formatted(...)` only interpolates `"?"` placeholders and a hardcoded boolean clause (`" AND sp.available = TRUE"` or `""`).
- **Live DB-backed RBAC & facility binding:** `JwtAuthFilter` resolves `role` and `facility_id` fresh from PostgreSQL on every authenticated request; JWT-embedded role/facility claims are ignored.
- **No password hash exposure:** `users.password_hash` is never selected, mapped, or returned anywhere in the inspected codebase.
- **Generic error responses:** `GlobalExceptionHandler` and `SecurityConfig` handlers do not expose stack traces, SQL queries, or internal exception messages.
- **Strict coordinate, weight, and ownership checks:** `GeoUtils` rejects `NaN`, `Infinity`, partial pairs, and out-of-range coordinates; `CompareService` enforces 2–3 distinct positive IDs and valid weight sums; `AdminService` validates own-facility assignment and service ownership.
- **Canonical hash-chained audit logging:** `AuditService` uses PostgreSQL transaction advisory lock `pg_advisory_xact_lock(72409131)` to prevent chain forks and canonical JSON serialization so `JSONB` key reordering does not break SHA-256 verification.

---

## Detailed Findings

### SEC-01 — Known Hardcoded Fallback `JWT_SECRET`
- **Severity:** High
- **Audit Area:** 1. JWT verification and authentication failure handling
- **Location:** `backend/src/main/resources/application.yml:33`, `JwtAuthFilter.java:33-36`
- **Problem:** `app.jwt-secret` defaults to the committed string `change-me-in-env-at-least-32-characters` (39 UTF-8 bytes). Because it satisfies JJWT's 256-bit minimum key length, the application starts normally without failing when `JWT_SECRET` is omitted or misconfigured.
- **Realistic Impact:** If a staging or production deployment forgets to set `JWT_SECRET`, anyone with access to the repository can sign arbitrary HS256 JWTs for any `ADMIN` user ID or email and gain full access to `/api/v1/admin/**`.
- **Recommended Correction:** Remove the fallback default from `application.yml` (use `${JWT_SECRET}` with no default in non-local profiles), add startup validation rejecting known placeholder values and secrets shorter than 32 bytes, and move local defaults into an `application-local.yml` profile.
- **Existing Test Coverage:** No. (`AdminSecurityMvcTest` overrides `app.jwt-secret` via `@TestPropertySource`.)
- **Suggested Test Case:** Add a Spring context/configuration test verifying application startup fails when `JWT_SECRET` is missing, shorter than 32 bytes, or set to the placeholder value in the `prod` profile.

---

### SEC-02 — Default-Open Authorization Model & Unsecured Pending Routes
- **Severity:** High
- **Audit Area:** 2. Role-based authorization / 11. Missing authentication & pending routes
- **Location:** `SecurityConfig.java:20-21, 52-55`
- **Problem:** `SecurityConfig` configures `.requestMatchers("/api/v1/admin/**").hasRole("ADMIN").anyRequest().permitAll()`. A source comment confirms `/me/**`, `/plans/**`, and `/bill-checks/{id}` are left open until auth protection is completed.
- **Realistic Impact:** Any newly merged endpoint outside `/api/v1/admin/**` (including sensitive patient health profiles, treatment plans, expenses, or uploaded bill checks) will be publicly accessible without authentication by default if `SecurityConfig` is not updated in lockstep.
- **Recommended Correction:** Flip to a deny-by-default policy (`.anyRequest().authenticated()`) with an explicit allowlist for intended public endpoints (`/api/v1/health`, `/api/v1/facilities/**`, `/api/v1/compare`, and future `/api/v1/auth/**`).
- **Existing Test Coverage:** Partial. (`AdminSecurityMvcTest` tests `/api/v1/admin/**` rejection and public `/api/v1/facilities/not-a-number` access, not fail-closed behavior for unknown/new routes.)
- **Suggested Test Case:** Verify with MockMvc that an arbitrary un-allowlisted route returns `401 UNAUTHORIZED` when unauthenticated while `/api/v1/facilities`, `/api/v1/compare`, and `/api/v1/health` remain accessible.

---

### SEC-03 — Missing Authentication / Token-Issuance Implementation
- **Severity:** High
- **Audit Area:** 11. Missing authentication functionality
- **Location:** Repository-wide (`backend/src/main/java`); unused `PasswordEncoder` bean in `SecurityConfig.java:61-63`
- **Problem:** There is no login, registration, logout, or token-refresh controller in this branch, and the `BCryptPasswordEncoder` bean is unused.
- **Realistic Impact:** Admin accounts cannot authenticate through a controlled server endpoint with password verification, expiration policy, or login audit/rate limiting. Teams testing or deploying this branch must mint JWTs out-of-band using the shared `JWT_SECRET`, increasing the chance of leaked secrets, overly long-lived tokens, or non-expiring tokens.
- **Recommended Correction:** Implement `/api/v1/auth/**` with BCrypt verification, short-lived access tokens (`exp`, `iat`, `iss`, `sub`), rate limiting on login attempts, and explicit handling of account lock/disablement before production deployment.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Once implemented, test valid login, wrong password (`401`), inactive/disabled user, `exp` claim presence, and brute-force throttling.

---

### SEC-04 — JWT Validation Does Not Require `exp`, `iss`, or `aud` Claims and Has No Revocation
- **Severity:** Medium
- **Audit Area:** 1. JWT verification and authentication failure handling
- **Location:** `JwtAuthFilter.java:47-51`
- **Problem:** `Jwts.parser().verifyWith(key).build().parseSignedClaims(token)` validates `exp` only if the claim is present; it does not enforce that `exp`, `iss`, or `aud` exist and match expected values. There is also no token revocation list or token-version check.
- **Realistic Impact:** A JWT minted without an `exp` claim never expires unless the signing key is rotated or the user row is deleted. Tokens generated for another environment/service sharing the same secret would also be accepted. Individual compromised tokens cannot be revoked immediately.
- **Recommended Correction:** Configure `.requireIssuer(...)`, `.requireAudience(...)` (if used), and explicitly reject tokens missing `exp` (or `claims.getExpiration() == null`) or exceeding a maximum TTL. Consider a `token_version` column on `users` if immediate revocation is needed.
- **Existing Test Coverage:** No. (Notably, `AdminSecurityMvcTest#tokenFor` creates tokens with only `sub` and no `exp`.)
- **Suggested Test Case:** MockMvc tests asserting `401` for: (a) expired JWT, (b) JWT without `exp`, (c) wrong signing key, (d) wrong `iss`/`aud`, (e) deleted user ID, and (f) email-based `sub` lookup.

---

### SEC-05 — Cross-Facility Historical Audit Leakage via `OR al.user_id = ?`
- **Severity:** Medium
- **Audit Area:** 5. Audit-log access and historical facility reassignment
- **Location:** `AuditService.java:70-89` (`listForAdmin`)
- **Problem:** The scoping query returns rows matching:
  ```sql
  WHERE (al.entity = 'facility' AND al.entity_id = ?)
     OR (al.entity = 'service_price' AND al.payload->>'facilityId' = ?)
     OR al.user_id = ?
  ```
- **Realistic Impact:** If an `ADMIN` user is ever reassigned from Facility A to Facility B, the `OR al.user_id = ?` clause continues exposing all historical `before`/`after` facility details and pricing snapshots from Facility A to that user after revocation of Facility A access. (No leak occurs if admin accounts are strictly bound to a single facility forever, though that invariant is not enforced by schema or code.)
- **Recommended Correction:** Remove `OR al.user_id = ?` so audit visibility strictly reflects the admin's *currently assigned* `facility_id` (or store `facility_id` as a dedicated indexed column on `audit_log` and filter solely on `al.facility_id = ?`).
- **Existing Test Coverage:** No. (`AuditServiceTest` only tests hash-chain math and `record()`, not `listForAdmin()`.)
- **Suggested Test Case:** Integration test verifying an admin reassigned from facility 1 to facility 2 cannot see facility 1's historical `facility` or `service_price` audit records via `GET /api/v1/admin/audit`.

---

### SEC-06 — Unbounded Global `audit_log` Read in `verifyChain()` (DoS Risk)
- **Severity:** Medium
- **Audit Area:** 5. Audit-log access / 12. Concurrency & scalability
- **Location:** `AuditController.java:27`, `AuditService.java:71, 108-116`
- **Problem:** `verify` defaults to `true`, and `verifyChain()` executes `SELECT ... FROM audit_log ORDER BY al.id ASC` with no limit, streaming, caching, or rate limit, loading every row and full JSONB payload into memory and re-canonicalizing/hashing all of them on every request.
- **Realistic Impact:** As `audit_log` grows across all facilities, repeated `GET /api/v1/admin/audit` calls (even by one compromised/automated admin account) can exhaust JVM heap memory or saturate CPU/database I/O.
- **Recommended Correction:** Default `verify` to `false` or run periodic background verification with a cached verification checkpoint; if on-demand verification is needed, stream rows via `JdbcTemplate.query(..., RowCallbackHandler)` in bounded batches and apply rate limiting.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Test streaming verification logic over a large synthetic batch and verify constant memory usage and correct tamper detection.

---

### SEC-07 — Unbounded In-Memory Loading & `IN (...)` Clause in Facility Discovery
- **Severity:** Medium
- **Audit Area:** 6. Query construction / 7. Input validation / DoS resilience
- **Location:** `FacilityRepository.java:32-94, 125-144, 219-247`; `FacilityService.java:101-145`
- **Problem:** Public endpoint `GET /api/v1/facilities` loads **all** SQL-filtered rows from `facilities` into memory without `LIMIT`, passes all resulting `facilityIds` into `IN (?, ?, ...)` queries for `facility_specialties` and `service_prices`, then filters `radiusKm`/`maxCost`, sorts, and paginates in Java.
- **Realistic Impact:** On larger datasets, unauthenticated traffic can cause high DB/JVM memory usage. Beyond PostgreSQL's bind-parameter limit (~65,535 parameters in modern pgjdbc / 32,767 in older configurations), `IN (...)` queries fail with a database error (`500 INTERNAL`).
- **Recommended Correction:** Push distance bounding-box pre-filtering, `maxCost`, sorting, and `LIMIT`/`OFFSET` pagination into PostgreSQL (or PostGIS), or batch `IN (...)` queries and cap maximum candidate rows. Add rate limiting on public search endpoints.
- **Existing Test Coverage:** No. (`FacilityServiceTest` mocks `FacilityRepository` with 3 rows.)
- **Suggested Test Case:** Repository integration test verifying SQL-level pagination or safe handling when result counts exceed large batch thresholds.

---

### SEC-08 — Catch-All Exception Handler Masks 4xx Errors & Drops Error Logs
- **Severity:** Medium
- **Audit Area:** 9. Exception handling and information leakage / 10. Logging
- **Location:** `GlobalExceptionHandler.java:48-51`
- **Problem:** `@ExceptionHandler(Exception.class)` swallows every unhandled exception without logging it and returns `500 INTERNAL` — including standard Spring MVC 4xx exceptions (`HttpRequestMethodNotSupportedException`, `NoResourceFoundException`, `HttpMediaTypeNotSupportedException`) and `DataIntegrityViolationException`.
- **Realistic Impact:** Wrong HTTP methods (`405`), unknown paths (`404`), and unsupported media types (`415`) show up as `500` errors, polluting alerts and hiding real outages. Genuine server failures (`500`) leave no stack trace or correlation ID in application logs, hindering incident response and security forensics.
- **Recommended Correction:** Add specific handlers for `HttpRequestMethodNotSupportedException` (`405`), `NoResourceFoundException` (`404`), `HttpMediaTypeNotSupportedException` (`415`), and `DataIntegrityViolationException` (`409` where appropriate). Log unexpected `500` exceptions at `ERROR` level (without returning stack traces to clients).
- **Existing Test Coverage:** No. (`AdminSecurityMvcTest` only tests `400`, `401`, `403`, and `200`.)
- **Suggested Test Case:** MockMvc tests asserting `405` on wrong HTTP method, `404` on unknown path, and `500` (without leaking internal exception messages) on a simulated unexpected runtime failure.

---

### SEC-09 — Concurrent Write Race Conditions (`DataIntegrityViolationException` & Lost Updates)
- **Severity:** Medium
- **Audit Area:** 12. Concurrency and data-integrity risks
- **Location:** `AdminService.java:55-109, 131-137, 151-195, 177-183`; `V1__schema.sql:11-24, 53-64`
- **Problem:**
  1. **Check-then-insert/update TOCTOU:** `existsServiceKey(...)` followed by `insertService(...)` / `updateService(...)` can race under concurrent requests for the same `(facility_id, procedure_id, room_category)`. The DB `UNIQUE` constraint blocks duplicate rows, but the unhandled `DataIntegrityViolationException` bubbles out as `500 INTERNAL` instead of `409 CONFLICT`.
  2. **Lost updates:** Neither `facilities` nor `service_prices` has a `version` column or `If-Match`/`ETag` check; concurrent edits from two admins of the same facility silently overwrite each other.
- **Realistic Impact:** Concurrent service creation produces unexpected `500` errors; concurrent profile/price updates can silently lose an admin's changes (even though both writes appear in `audit_log`).
- **Recommended Correction:** Catch `DuplicateKeyException` / `DataIntegrityViolationException` on service create/update and translate to `409 CONFLICT`. Add optimistic locking (`version INT NOT NULL DEFAULT 0` + `WHERE id = ? AND version = ?`) on `facilities` and `service_prices` if multi-admin concurrent editing is expected.
- **Existing Test Coverage:** No. (`AdminServiceTest` mocks `existsServiceKey` returning `true` synchronously.)
- **Suggested Test Case:** Integration test issuing two simultaneous `POST /api/v1/admin/services` calls for the same key and asserting one returns `200` and the other returns `409 CONFLICT`.

---

### SEC-10 — Default Database Credential Fallback in `application.yml`
- **Severity:** Medium
- **Audit Area:** 10. Sensitive configuration hygiene
- **Location:** `backend/src/main/resources/application.yml:9-11`
- **Problem:** `spring.datasource.username` and `password` default to `parakh` / `parakh` and URL defaults to `localhost:5432/parakh`.
- **Realistic Impact:** Risk is lower than the hardcoded `JWT_SECRET` (likely fails to connect in cloud prod), but fallback defaults mask missing environment variable configuration and encourage weak local credentials if reused.
- **Recommended Correction:** Keep local defaults exclusively in `application-local.yml` and require explicit `DATABASE_URL`, `DB_USER`, and `DB_PASSWORD` in production.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Startup smoke check in the `prod` profile ensuring missing DB environment variables fail fast.

---

### SEC-11 — `page * size` Integer Overflow in `FacilityService#search`
- **Severity:** Low
- **Audit Area:** 7. Input validation and malformed requests
- **Location:** `FacilityService.java:65-72, 143-145`
- **Problem:** `page` is only checked for `page < 0` (no upper bound) and `size` for `1..100`. Computing `int from = Math.min(page * size, summaries.size())` overflows signed 32-bit `int` when `page * size > Integer.MAX_VALUE` (e.g., `page=21474837&size=100` becomes negative), causing `summaries.subList(from, to)` to throw `IndexOutOfBoundsException` (`500 INTERNAL`).
- **Realistic Impact:** Unauthenticated callers can deterministically trigger `500` errors and pollute logs (no data exposure or crash).
- **Recommended Correction:** Use `long from = Math.min((long) page * size, summaries.size())` and `long to = Math.min(from + size, summaries.size())` before casting to `int`, and/or enforce a reasonable max `page` bound.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Unit test calling `service.search(..., page = 21474837, size = 100)` asserting an empty `PageResponse` with no exception.

---

### SEC-12 — Defense-in-Depth: `AdminRepository` Mutations Lack `facility_id` in SQL `WHERE`
- **Severity:** Low
- **Audit Area:** 3. Facility-level data isolation / 4. Admin service ownership checks
- **Location:** `AdminRepository.java:196-216` (`updateService`, `deleteService`)
- **Problem:** SQL updates/deletes use `WHERE id = ?` without `AND facility_id = ?`. Currently protected by `AdminService`'s pre-check (`if (!before.facilityId().equals(facilityId))`), so this is **not** directly exploitable in normal flow.
- **Realistic Impact:** A future refactor calling `AdminRepository` directly—or a rare concurrent change of row ownership—would bypass isolation.
- **Recommended Correction:** Pass `facilityId` into `AdminRepository#updateService` / `deleteService`, append `AND facility_id = ?`, and assert affected row count equals `1` (throwing `403`/`404` otherwise).
- **Existing Test Coverage:** Service-level only (`AdminServiceTest#updateAndDeleteServiceForbidOtherFacility`).
- **Suggested Test Case:** Repository integration test verifying `updateService`/`deleteService` with a mismatched `facilityId` modifies `0` rows.

---

### SEC-13 — `403` vs `404` Response Difference Enables Service ID Enumeration
- **Severity:** Low
- **Audit Area:** 4. Admin service ownership checks
- **Location:** `AdminService.java:160-166, 202-208`
- **Problem:** `PUT`/`DELETE /api/v1/admin/services/{id}` returns `404 NOT_FOUND` when `id` does not exist and `403 FORBIDDEN` when `id` exists under another facility.
- **Realistic Impact:** An authenticated `ADMIN` can enumerate which `service_prices.id` values exist in other hospitals (without seeing any details or prices).
- **Recommended Correction:** If enumeration resistance is desired, return `404 NOT_FOUND` for both non-existent and non-owned service IDs. (Tradeoff: slightly less explicit error feedback for misconfigured clients.)
- **Existing Test Coverage:** `AdminServiceTest#updateAndDeleteServiceForbidOtherFacility` currently asserts `403`.
- **Suggested Test Case:** Update or add a test matching whichever policy (`404` vs `403`) the team selects.

---

### SEC-14 — Unescaped SQL `LIKE` Wildcards in Facility Search
- **Severity:** Low
- **Audit Area:** 6. SQL injection and unsafe query construction
- **Location:** `FacilityRepository.java:84-90`
- **Problem:** `q` is embedded into `"%" + query.toLowerCase() + "%"` without escaping `%`, `_`, or `\`. (Not SQL injection because it is bound with `?`.)
- **Realistic Impact:** Queries containing wildcard characters bypass literal substring intent and may trigger broad scans across `name`, `city`, and `address`.
- **Recommended Correction:** Escape `\`, `%`, and `_` in `query` and add `ESCAPE '\'` to the `LIKE` clauses, plus cap `q` length (e.g., max 100 chars).
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Verify searching for `"100%"` or `"____"` matches only literal characters and does not return unrelated facilities.

---

### SEC-15 — Missing Length / Size Bounds on Text Fields & Query Parameters
- **Severity:** Low
- **Audit Area:** 7. Input validation
- **Location:** `AdminDtos.java:40` (`address`), `AdminDtos.java:61-62` (`procedureCode`, `roomCategory`), `CompareDtos.java:28`, `FacilityController.java:31-39`
- **Problem:** `AdminFacilityUpdateRequest.address` has no `@Size` constraint (DB column is `TEXT`), and `q`, `specialty`, `procedureCode`, and `roomCategory` have no max-length limits.
- **Realistic Impact:** An authenticated admin could store oversized `address` text that is duplicated into every subsequent `audit_log` `before`/`after` JSONB snapshot; anonymous callers can send very long query parameters.
- **Recommended Correction:** Add `@Size(max = 500)` on `address`, reasonable `@Size` limits on code/name fields (matching DB schema `VARCHAR(40)`/`VARCHAR(12)`), and cap `q` length in `FacilityService`.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** MockMvc test asserting `400 VALIDATION_ERROR` when `address` exceeds the configured max length.

---

### SEC-16 — Theoretical `long` Overflow in `CompareService#buildCost`
- **Severity:** Low
- **Audit Area:** 7. Input validation & arithmetic safety
- **Location:** `CompareService.java:214` (`Math.round((low + high) / 2.0)`)
- **Problem:** `AdminDtos` allows `priceLow`/`priceHigh` up to `Long.MAX_VALUE`. Adding two huge values overflows signed `long` before dividing by `2.0`.
- **Realistic Impact:** Negligible in realistic INR pricing, but would produce a corrupted negative `mid` value if extreme values were ever inserted.
- **Recommended Correction:** Compute `low + (high - low) / 2` (or `((double) low + (double) high) / 2.0`), and consider a sensible business max on `priceLow`/`priceHigh` (e.g., `100_000_000` INR).
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Unit test with large `priceLow`/`priceHigh` verifying midpoint never becomes negative.

---

### SEC-17 — Publicly Accessible Swagger UI / OpenAPI Specification
- **Severity:** Low
- **Audit Area:** 8. Public access to Swagger and API documentation
- **Location:** `backend/src/main/resources/application.yml:36-38`, `SecurityConfig.java:52-55`
- **Problem:** `/swagger-ui.html` and `/v3/api-docs` are exposed without authentication because `.anyRequest().permitAll()` applies globally.
- **Realistic Impact:** Discloses full API surface (including internal admin paths and schemas), assisting reconnaissance. Does not directly bypass authentication.
- **Recommended Correction:** Disable Swagger UI and OpenAPI endpoints in the `prod` profile (`springdoc.swagger-ui.enabled: false`, `springdoc.api-docs.enabled: false`) or restrict them to authorized internal users.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Smoke test in the `prod` profile confirming `/swagger-ui.html` and `/v3/api-docs` are disabled or return `401`/`403`.

---

### SEC-18 — Missing Method-Level Security & Database-Level Audit Immutability
- **Severity:** Low
- **Audit Area:** 2. Role-based authorization / 5. Audit-log integrity
- **Location:** `SecurityConfig.java`, `AdminController.java`, `AuditController.java`, `V1__schema.sql:172-182`
- **Problem:** `@EnableMethodSecurity` / `@PreAuthorize("hasRole('ADMIN')")` is not used on admin controllers, and `audit_log` has no DB trigger or role-level restriction preventing `UPDATE`/`DELETE`.
- **Realistic Impact:** Moving an admin handler outside `/api/v1/admin/**` would silently drop its RBAC check; direct DB access could rewrite/truncate `audit_log` (detectable by hash chain unless recomputed from scratch, not prevented).
- **Recommended Correction:** Enable `@EnableMethodSecurity` and annotate admin controllers with `@PreAuthorize("hasRole('ADMIN')")` as defense-in-depth. Add a PostgreSQL trigger rejecting `UPDATE`/`DELETE` on `audit_log` (and restrict runtime DB user privileges accordingly).
- **Existing Test Coverage:** No.
- **Suggested Test Case:** DB migration test confirming `UPDATE`/`DELETE` on `audit_log` fails with a trigger error.

---

### SEC-19 — Cache Eviction Inside Transaction & Global Advisory Lock Contention
- **Severity:** Low
- **Audit Area:** 12. Concurrency and data-integrity risks
- **Location:** `AdminService.java:107, 146, 193, 217`; `AuditService.java:52`
- **Problem:** `evictEstimatesCache()` calls `cache.clear()` **before** the `@Transactional` method commits. `pg_advisory_xact_lock(72409131)` serializes every admin write across all facilities for the remainder of the transaction.
- **Realistic Impact:** Once `@Cacheable("estimates")` is added, a concurrent reader could reload pre-commit stale data into the cache between `cache.clear()` and DB commit, and rollbacks needlessly flush the cache. Global advisory locking also limits multi-hospital write throughput (though preserving hash-chain integrity).
- **Recommended Correction:** Trigger cache eviction via `TransactionSynchronizationManager.registerSynchronization(... afterCommit ...)` (or `@TransactionalEventListener(phase = AFTER_COMMIT)`). Keep audit transactions short.
- **Existing Test Coverage:** `AdminServiceTest` verifies `estimatesCache.clear()` is invoked synchronously in unit tests, not transaction commit timing.
- **Suggested Test Case:** Integration test verifying cache is not evicted when an admin mutation rolls back (e.g., on `AuditService` failure).

---

### SEC-20 — No Security Event Logging & Missing Rate Limiting
- **Severity:** Low
- **Audit Area:** 10. Logging / 1. Auth failure handling
- **Location:** `JwtAuthFilter.java:61-63`, `SecurityConfig.java:41-50`, repo-wide
- **Problem:** Failed JWT verifications, `401`/`403` denials, and unexpected `500` errors emit no structured application logs. No rate limiting exists on public or admin endpoints.
- **Realistic Impact:** Token-tampering attempts, authorization probing, and DoS spikes are invisible in app logs (relying solely on external platform logs) and unthrottled.
- **Recommended Correction:** Log sanitized warnings for invalid/expired JWTs, `403` denials, and admin mutations (never log raw tokens or secrets). Add rate limiting at the reverse proxy or via Bucket4j/Spring Filter for expensive or auth-sensitive routes.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Assert an `ERROR`/`WARN` log event is emitted without leaking the raw `Authorization` header on a malformed JWT request.

---

### SEC-21 — `PUT /api/v1/admin/services/{id}` Preserves `synthetic` Flag
- **Severity:** Low
- **Audit Area:** 4. Admin service data integrity
- **Location:** `AdminRepository.java:184, 205-208`
- **Problem:** `insertService` sets `synthetic = FALSE`, whereas `updateService` leaves `synthetic` unchanged.
- **Realistic Impact:** When an admin replaces a seeded synthetic price with real hospital pricing via `PUT`, the UI continues displaying it as synthetic (accuracy/trust issue rather than security bypass).
- **Recommended Correction:** Confirm product intent; if admin edits represent real prices, set `synthetic = FALSE` in `updateService`.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** Integration test verifying `synthetic` behavior when updating an initially synthetic row.

---

### SEC-22 — Runtime Container Runs as `root` & Bundles `data/` Directory
- **Severity:** Low
- **Audit Area:** 10. Deployment hardening & exposure
- **Location:** `backend/Dockerfile:9-15`
- **Problem:** The final `eclipse-temurin:21-jre` stage has no non-root `USER` directive and executes `COPY data /app/data`.
- **Realistic Impact:** Running the JVM as `root` widens blast radius in the event of a future container/runtime vulnerability. Bundling `data/` is safe only while it contains strictly public/synthetic CSVs (as documented).
- **Recommended Correction:** Create and switch to a non-root user in the final image (`USER appuser`), and ensure `.dockerignore` / CI checks guarantee no real patient files or `.env` files are copied into `data/`.
- **Existing Test Coverage:** No.
- **Suggested Test Case:** CI check verifying `id -u` in the built container is non-zero and checking image contents exclude secrets/`.env`.

---

## Prioritized Remediation Plan Before Deployment

1. **P0 — Blockers before any production deployment**
   - **SEC-01:** Remove hardcoded `JWT_SECRET` fallback and fail fast on missing/weak/placeholder secrets.
   - **SEC-03:** Implement proper authentication/login/token-issuance endpoints with BCrypt verification and short-lived `exp` tokens.
   - **SEC-02:** Switch `SecurityConfig` to deny-by-default (`.anyRequest().authenticated()`) with an explicit public allowlist before adding `/me/**`, `/plans/**`, or `/bill-checks/{id}`.
   - **SEC-10:** Remove default `DB_USER`/`DB_PASSWORD` fallbacks from non-local profiles.

2. **P1 — Fix before public/multi-hospital pilot**
   - **SEC-04:** Enforce required `exp` (and `iss`/`aud` if applicable) in `JwtAuthFilter`, plus a `401`/error-handling strategy for DB errors during token resolution.
   - **SEC-05:** Remove `OR al.user_id = ?` from `AuditService#listForAdmin` (or store/filter by `audit_log.facility_id`).
   - **SEC-06:** Stream or offload `AuditService#verifyChain()` and change `verify` default or cache checkpoint results.
   - **SEC-07:** Move filtering, sorting, and pagination for `GET /api/v1/facilities` into SQL and avoid unbounded `IN (...)` lists.
   - **SEC-08:** Add proper `404`/`405`/`415`/`409` handlers and `ERROR`-level logging for `500`s in `GlobalExceptionHandler`.
   - **SEC-09:** Map `DataIntegrityViolationException` to `409 CONFLICT` on service create/update and consider optimistic locking (`version`).

3. **P2 — Hardening & polish**
   - **SEC-11:** Fix `page * size` integer overflow in `FacilityService#search`.
   - **SEC-12:** Add `AND facility_id = ?` to `AdminRepository#updateService` and `deleteService`.
   - **SEC-17:** Disable Swagger UI / OpenAPI docs in production profile.
   - **SEC-18:** Enable `@EnableMethodSecurity` and add DB-level immutability trigger on `audit_log`.
   - **SEC-19:** Move cache eviction to `afterCommit`.
   - **SEC-20:** Add sanitized security event logging and rate limiting.
   - **SEC-14, SEC-15, SEC-16, SEC-13, SEC-21, SEC-22:** Escape `LIKE` wildcards, add `@Size`/length bounds, avoid `low + high` overflow, decide `403` vs `404` ownership response, decide `synthetic` update behavior, run Docker image as non-root.
