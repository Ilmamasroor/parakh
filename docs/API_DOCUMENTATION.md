# Parakh (Healthcare Navigator) Backend — API Documentation

> **Source of truth:** Extracted directly from the repository implementation at `backend/` on branch `feat/mubashshira-post-merge-updates` (after merging PR #5 and PR #7). No endpoints, fields, status codes, or security rules were assumed or invented.

## 1. Overview & Configuration

| Property | Value |
| --- | --- |
| Application | `parakh` (`com.neuralknights:parakh:0.1.0`) |
| Stack | Java 21, Spring Boot 3.5.15, Spring Web, Spring Validation, Spring Security, Spring Data JPA (Hibernate `ddl-auto: validate`), Flyway, PostgreSQL, Caffeine Cache, JJWT 0.12.6, SpringDoc OpenAPI 2.8.9, Spring AI 1.1.8 (Groq via OpenAI-compatible client) |
| Base Path | `/api/v1` |
| Default Server Port | `8080` (`PORT` env var) |
| OpenAPI / Swagger UI | `/swagger-ui.html` (configured via `springdoc.swagger-ui.path`; publicly accessible under current security rules) |
| Data Access Pattern | `JdbcTemplate` repositories (`FacilityRepository`, `AdminRepository`, `AuditService`, `JwtAuthFilter`) — no JPA `@Entity` classes exist yet |
| Schema Migration | Flyway `backend/src/main/resources/db/migration/V1__schema.sql` (20 tables total; 9 used by implemented endpoints) |
| Caching | Caffeine (`maximumSize=5000,expireAfterWrite=24h`); `@EnableCaching` on `ParakhApplication` |
| CORS Origin | `app.cors-origin` (`CORS_ORIGIN`, default `http://localhost:5173`; comma-separated allowed) |
| JWT Secret | `app.jwt-secret` (`JWT_SECRET`, default placeholder `change-me-in-env-at-least-32-characters`) |

---

## 2. API Endpoint Summary

| Area | Method | Exact URL | Auth Required | Required Role | Facility Scope | Handler |
| --- | --- | --- | --- | --- | --- | --- |
| 1. Facility Discovery (`/discover`) | `GET` | `/api/v1/facilities` | No | Public | N/A | `FacilityController#search` |
| 2. Facility Details (`/facility/:id`) | `GET` | `/api/v1/facilities/{id}` | No | Public | N/A | `FacilityController#getById` |
| 2. Facility Details (`/facility/:id`) | `GET` | `/api/v1/facilities/{id}/services` | No | Public | N/A | `FacilityController#getServices` |
| 3. Facility Comparison (`/compare`) | `POST` | `/api/v1/compare` | No | Public | N/A | `CompareController#compare` |
| 4. Admin Portal (`/admin`) | — | *No dedicated `/api/v1/admin` endpoint* | — | — | — | Dashboard data is served by `GET /api/v1/admin/facility` |
| 5. Admin Services (`/admin/services`) | `GET` | `/api/v1/admin/services` | Yes (JWT) | `ADMIN` | Own `facility_id` | `AdminController#listServices` |
| 5. Admin Services (`/admin/services`) | `POST` | `/api/v1/admin/services` | Yes (JWT) | `ADMIN` | Own `facility_id` | `AdminController#createService` |
| 5. Admin Services (`/admin/services`) | `PUT` | `/api/v1/admin/services/{id}` | Yes (JWT) | `ADMIN` | Own `facility_id` + row ownership | `AdminController#updateService` |
| 5. Admin Services (`/admin/services`) | `DELETE` | `/api/v1/admin/services/{id}` | Yes (JWT) | `ADMIN` | Own `facility_id` + row ownership | `AdminController#deleteService` |
| 6. Admin Facility (`/admin/facility`) | `GET` | `/api/v1/admin/facility` | Yes (JWT) | `ADMIN` | Own `facility_id` | `AdminController#getFacility` |
| 6. Admin Facility (`/admin/facility`) | `PUT` | `/api/v1/admin/facility` | Yes (JWT) | `ADMIN` | Own `facility_id` | `AdminController#updateFacility` |
| 7. Audit Logging | `GET` | `/api/v1/admin/audit` | Yes (JWT) | `ADMIN` | Own `facility_id` | `AuditController#getAudit` |
| 8. Public Catalog | `GET` | `/api/v1/specialties` | No | Public | N/A | `CatalogController#listSpecialties` |
| 8. Public Catalog | `GET` | `/api/v1/procedures` | No | Public | N/A | `CatalogController#listProcedures` |
| 9. Doctors (PR #5) | `GET` | `/api/v1/doctors` | No | Public | N/A | `DoctorController#getDoctors` |
| 10. Care Plans (PR #5) | `GET / POST` | `/api/v1/plans` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanController` |
| 10. Care Plans (PR #5) | `GET / PATCH / DELETE` | `/api/v1/plans/{id}` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanController` |
| 10. Care Plans (PR #5) | `POST` | `/api/v1/plans/{id}/items` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanResourceController` |
| 10. Care Plans (PR #5) | `PATCH / DELETE` | `/api/v1/plans/{id}/items/{itemId}` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanResourceController` |
| 10. Care Plans (PR #5) | `POST` | `/api/v1/plans/{id}/expenses` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanResourceController` |
| 10. Care Plans (PR #5) | `DELETE` | `/api/v1/plans/{id}/expenses/{expenseId}` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanResourceController` |
| 10. Care Plans (PR #5) | `POST` | `/api/v1/plans/{id}/reminders` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanResourceController` |
| 10. Care Plans (PR #5) | `PATCH / DELETE` | `/api/v1/plans/{id}/reminders/{reminderId}` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanResourceController` |
| 10. Care Plans (PR #5) | `GET` | `/api/v1/reminders/upcoming` | Yes (JWT) | Authenticated user | Own `user_id` | `PlanResourceController` |
| Other (Health Check) | `GET` | `/api/v1/health` | No | Public | N/A | `HealthController#health` |

Total implemented endpoints: **29** (15 across core/catalog/doctors/admin/audit/health + 14 across Care Plans & reminders merged from PR #5).

---

## 3. Authentication, Authorization & Security

Defined in `SecurityConfig.java`, `JwtAuthFilter.java`, and `AuthenticatedUser.java`.

### 3.1 Filter Chain & Route Rules

- **Session policy:** `STATELESS` (`SessionCreationPolicy.STATELESS`).
- **CSRF:** Disabled.
- **CORS:** Allows origins from `app.cors-origin` (split on `,`), methods `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`, and all headers (`*`). Applies to `/**`.
- **Route authorization (deny-by-default):**
  - `GET`: `/api/v1/health`, `/api/v1/facilities`, `/api/v1/facilities/*`, `/api/v1/facilities/*/services`, `/api/v1/specialties`, `/api/v1/procedures`, `/api/v1/doctors` → `permitAll()`.
  - `POST`: `/api/v1/compare` → `permitAll()`.
  - `/api/v1/admin/**` → `hasRole("ADMIN")` (requires Spring authority `ROLE_ADMIN`).
  - All other requests (`.anyRequest()`) → `authenticated()` (including `/api/v1/plans/**`, `/api/v1/reminders/**`, `/swagger-ui.html`, `/v3/api-docs`, and unallowlisted routes/methods).
  - **JWT-protected APIs:** All `/api/v1/admin/**` endpoints (`GET/PUT /api/v1/admin/facility`, `GET/POST /api/v1/admin/services`, `PUT/DELETE /api/v1/admin/services/{id}`, `GET /api/v1/admin/audit`) and all `/api/v1/plans/**` + `/api/v1/reminders/upcoming` endpoints.
- **Security error handlers:**
  - Missing/invalid authentication on `/api/v1/admin/**` → `401 Unauthorized`:
    ```json
    {
      "error": {
        "code": "UNAUTHORIZED",
        "message": "Authentication required"
      }
    }
    ```
  - Valid JWT without `ADMIN` role on `/api/v1/admin/**` → `403 Forbidden`:
    ```json
    {
      "error": {
        "code": "FORBIDDEN",
        "message": "Admin access required"
      }
    }
    ```

### 3.2 JWT Validation & User Resolution (`JwtAuthFilter`)

1. Reads `Authorization` header; proceeds only if it starts with `"Bearer "` and extracted token is non-empty and no authentication is already set in `SecurityContextHolder`.
2. Verifies HMAC-SHA signature using `Keys.hmacShaKeyFor(app.jwt-secret.getBytes(UTF_8))`.
3. Reads the JWT **`sub` (subject)** claim:
   - If `sub` contains `@`: queries `SELECT id, email, role, facility_id FROM users WHERE LOWER(email) = LOWER(?)`.
   - Otherwise: parses `sub` as a `long` and queries `SELECT id, email, role, facility_id FROM users WHERE id = ?`.
4. **Live database resolution:** `role` and `facility_id` are loaded fresh from PostgreSQL on every request. Any `role` or `facilityId` claims embedded inside the JWT are ignored.
5. Places `AuthenticatedUser(id, email, role, facilityId)` as the principal with granted authority `ROLE_<role>`.
6. If the token is invalid, expired, malformed, `sub` is blank/non-numeric (when missing `@`), or no matching row exists in `users`, the filter clears `SecurityContextHolder` and continues the chain (public routes still succeed; protected routes respond `401`). If a database failure (`DataAccessException`) occurs during user resolution, the filter clears `SecurityContextHolder`, logs only the exception class name (never tokens, secrets, or SQL details), and responds `503 SERVICE_UNAVAILABLE` with `{ "error": { "code": "SERVICE_UNAVAILABLE", "message": "Authentication service temporarily unavailable" } }`.

### 3.3 Facility-Level Access & Admin Authorization

Authorization is enforced in **two layers**:

1. **Role check (Spring Security):** `/api/v1/admin/**` requires `ROLE_ADMIN`. A `PATIENT` user receives `403 FORBIDDEN` (`"Admin access required"`).
2. **Facility assignment & ownership check (Service / Controller):**
   - `AdminService#requireFacilityId` and `AuditController#getAudit` both verify:
     - `admin != null` (otherwise `401 UNAUTHORIZED`, `"Authentication required"`).
     - `admin.facilityId() != null` (otherwise `403 FORBIDDEN`, `"No facility is assigned to this admin account"`).
   - **No endpoint accepts a target `facilityId` from the admin request body/query/path:** facility updates and service listing/creation always operate on `admin.facilityId()` from the DB `users` record.
   - **Cross-facility protection on service mutations (`PUT`/`DELETE /api/v1/admin/services/{id}`):** After loading the target `service_prices` row, `AdminService` checks `before.facilityId().equals(facilityId)`. If it belongs to another facility, it throws `403 FORBIDDEN` (`"You can only manage services for your own facility"`).
   - **Audit scoping (`GET /api/v1/admin/audit`):** Strictly returns entries matching `(entity = 'facility' AND entity_id = admin.facilityId()) OR (entity = 'service_price' AND payload->>'facilityId' = String.valueOf(admin.facilityId()))`. (The former `OR user_id = admin.id()` clause was removed to prevent cross-facility historical leakage on admin reassignment.)

---

## 4. Common Conventions & Error Handling

### 4.1 Data Conventions

- **Money:** Integer Indian Rupees (`long` / PostgreSQL `BIGINT`).
- **Timestamps:** ISO-8601 `OffsetDateTime` (from PostgreSQL `TIMESTAMPTZ`).
- **Coordinates & Distance (`GeoUtils`):**
  - `lat` and `lng` are optional together; supplying only one returns `400 VALIDATION_ERROR` with `field` set to the missing parameter (`"lat"` or `"lng"`).
  - `lat` must be finite, non-NaN, and in `[-90, 90]`; `lng` must be finite, non-NaN, and in `[-180, 180]`.
  - Distance uses the Haversine formula with Earth radius `6371.0 km`, rounded to **1 decimal place** (`Math.round(km * 10.0) / 10.0`).
- **Localization (`LocalizedText`):**
  - Reads optional `Accept-Language` header.
  - Considers Hindi active if the **first** comma-separated token (trimmed, lowercased) equals `"hi"` or starts with `"hi-"` or `"hi_"`.
  - Falls back to English (`name_en`) if Hindi is not active or `name_hi` is `null`/blank.
- **Pagination Envelope (`PageResponse<T>`):**
  ```json
  {
    "items": [],
    "page": 0,
    "size": 20,
    "total": 0
  }
  ```

### 4.2 Global Error Envelope (`GlobalExceptionHandler`)

All handled errors return:

```json
{
  "error": {
    "code": "STRING",
    "message": "Human-readable message",
    "field": "optionalFieldName"
  }
}
```

`field` is omitted when `null`.

| Exception / Trigger | HTTP Status | `error.code` | `error.message` | `error.field` |
| --- | --- | --- | --- | --- |
| `ApiException` | Custom status | Custom code | Custom message | Optional field |
| `MethodArgumentNotValidException` (`@Valid` failure) | `400 Bad Request` | `VALIDATION_ERROR` | `"<field> <defaultMessage>"` (first field error only) or `"Invalid request"` | First failing field name |
| `MethodArgumentTypeMismatchException` (e.g., non-numeric `{id}`) | `400 Bad Request` | `VALIDATION_ERROR` | `"<paramName> has an invalid value"` | Parameter name |
| `MissingServletRequestParameterException` | `400 Bad Request` | `VALIDATION_ERROR` | `"<paramName> is required"` | Parameter name |
| `HttpMessageNotReadableException` (invalid JSON body) | `400 Bad Request` | `VALIDATION_ERROR` | `"Malformed request body"` | Omitted |
| `ResponseStatusException` | Exception status | Mapped (`VALIDATION_ERROR` / `UNAUTHORIZED` / `FORBIDDEN` / `NOT_FOUND` / `CONFLICT` / status name) | Exception reason or HTTP reason phrase | Omitted |
| `HttpRequestMethodNotSupportedException` | `405 Method Not Allowed` | `METHOD_NOT_ALLOWED` | `"HTTP method not supported for this endpoint"` | Omitted |
| `HttpMediaTypeNotSupportedException` | `415 Unsupported Media Type` | `UNSUPPORTED_MEDIA_TYPE` | `"Unsupported content type"` | Omitted |
| `NoResourceFoundException` | `404 Not Found` | `NOT_FOUND` | `"Resource not found"` | Omitted |
| `DataIntegrityViolationException` | `409 Conflict` | `CONFLICT` | `"Request conflicts with existing data"` | Omitted |
| `DataAccessException` | `503 Service Unavailable` | `SERVICE_UNAVAILABLE` | `"Service temporarily unavailable. Please try again."` | Omitted |
| Unauthenticated protected request (`SecurityConfig`) | `401 Unauthorized` | `UNAUTHORIZED` | `"Authentication required"` | Omitted |
| Wrong role on `/api/v1/admin/**` (`SecurityConfig`) | `403 Forbidden` | `FORBIDDEN` | `"Admin access required"` | Omitted |
| DB failure in `JwtAuthFilter` | `503 Service Unavailable` | `SERVICE_UNAVAILABLE` | `"Authentication service temporarily unavailable"` | Omitted |
| Any other uncaught `Exception` (logged server-side) | `500 Internal Server Error` | `INTERNAL` | `"Something went wrong. Please try again."` | Omitted |

> **Note:** Spring MVC exceptions not explicitly listed above (such as `HttpRequestMethodNotSupportedException` for wrong HTTP method or `NoResourceFoundException` for unknown path) fall through to `@ExceptionHandler(Exception.class)` and return `500 INTERNAL`.

---

## 5. Endpoint Reference

### Area 1: Facility Discovery (`/discover`)

#### `GET /api/v1/facilities`

- **Purpose:** Search, filter, sort, and paginate healthcare facilities for the Discover map/list screen. Optionally computes distance from a user coordinate and aggregates available price range for a specific procedure.
- **Authentication:** None (public).
- **Roles / Permissions:** Public.
- **Path variables:** None.
- **Request headers:** None used (`Accept-Language` is **not** read by this endpoint).
- **Request body:** None.

##### Query Parameters

| Parameter | Type | Required | Default | Rules & Behavior |
| --- | --- | --- | --- | --- |
| `lat` | `Double` | No | `null` | Must be provided together with `lng`; finite, `-90 ≤ lat ≤ 90`. |
| `lng` | `Double` | No | `null` | Must be provided together with `lat`; finite, `-180 ≤ lng ≤ 180`. |
| `radiusKm` | `Double` | No | `null` | Requires `lat` and `lng`; finite, `> 0`. Filters `distanceKm <= radiusKm` (in memory). |
| `specialty` | `String` | No | `null` | Trimmed and uppercased; blank treated as `null`. Matches `EXISTS (facility_specialties ⋈ specialties WHERE UPPER(s.code) = ?)`. Unknown codes are not rejected — they return an empty page. |
| `category` | `String` | No | `null` | Trimmed and uppercased; blank treated as `null`. Must be one of `GOVT`, `TRUST`, `PRIVATE_STANDARD`, `PRIVATE_PREMIUM`. |
| `type` | `String` | No | `null` | Trimmed and uppercased; blank treated as `null`. Must be one of `HOSPITAL`, `CLINIC`, `DIAGNOSTIC`. |
| `pmjay` | `Boolean` | No | `null` | Exact filter on `facilities.pmjay_empanelled`. |
| `emergency` | `Boolean` | No | `null` | Exact filter on `facilities.has_emergency`. |
| `procedureCode` | `String` | No | `null` | Trimmed and uppercased; blank treated as `null`. Case-insensitive lookup in `procedures`; unknown code returns `404`. Filters to facilities with at least one `service_prices` row for that procedure where `available = TRUE`, and populates `priceLow`/`priceHigh`. |
| `maxCost` | `Long` | No | `null` | Must be `≥ 0`. Requires `procedureCode`. Filters on `priceLow != null && priceLow <= maxCost`. |
| `q` | `String` | No | `null` | Trimmed; blank treated as `null`. Case-insensitive substring `LIKE %q%` against `facilities.name`, `facilities.city`, or `COALESCE(facilities.address, '')`. |
| `sort` | `String` | No | `distance` if `lat`/`lng` present, else `name` | Trimmed and lowercased. Allowed: `distance`, `rating`, `name`, `price`. |
| `page` | `int` | No | `0` | Zero-based page index; must be `≥ 0`. |
| `size` | `int` | No | `20` | Page size; must be between `1` and `100` inclusive. |

##### Sorting, Filtering & Pagination Behavior

- **Filtering:**
  - SQL filters: `specialty`, `category`, `type`, `pmjay`, `emergency`, `procedureCode` (requiring `sp.available = TRUE`), and `q`.
  - In-memory filters (applied after SQL load and Haversine/price computation): `radiusKm` (`distanceKm <= radiusKm`) and `maxCost` (`priceLow <= maxCost`).
- **Sorting:**
  - `distance` (requires `lat` & `lng`): `distanceKm` asc (nulls last), then `name` asc (case-insensitive).
  - `rating`: `rating` desc (nulls last), then `name` asc (case-insensitive).
  - `price` (requires `procedureCode`): `priceLow` asc (nulls last), then `distanceKm` asc (nulls last), then `name` asc (case-insensitive).
  - `name`: `name` asc (case-insensitive).
- **Pagination:** Sliced in memory via `summaries.subList(from, to)`. `total` is the count after all filters. If `page * size >= total`, returns `items: []` with the computed `total`.
- **Price aggregation:** For a given `procedureCode`, `priceLow = MIN(sp.price_low_inr)` and `priceHigh = MAX(sp.price_high_inr)` across all room categories where `sp.available = TRUE`.

##### Success Response (`200 OK`)

`PageResponse<FacilitySummary>`. **`FacilitySummary` is annotated with `@JsonInclude(NON_NULL)`**, so `distanceKm`, `rating`, `priceLow`, and `priceHigh` are omitted from JSON when `null`.

| Field | Type | Nullable / Omitted | Description |
| --- | --- | --- | --- |
| `items` | `FacilitySummary[]` | No | Current page of facilities |
| `page` | `int` | No | Requested page index |
| `size` | `int` | No | Requested page size |
| `total` | `long` | No | Total matching facilities after all filters |
| `items[].id` | `Long` | No | Facility ID (`facilities.id`) |
| `items[].name` | `String` | No | Facility name |
| `items[].type` | `String` | No | `HOSPITAL`, `CLINIC`, or `DIAGNOSTIC` |
| `items[].category` | `String` | No | `GOVT`, `TRUST`, `PRIVATE_STANDARD`, or `PRIVATE_PREMIUM` |
| `items[].city` | `String` | No | City name |
| `items[].lat` | `double` | No | Latitude |
| `items[].lng` | `double` | No | Longitude |
| `items[].distanceKm` | `Double` | Omitted if no `lat`/`lng` | Haversine distance in km (1 decimal place) |
| `items[].specialties` | `String[]` | No (empty list if none) | Specialty codes sorted ascending (e.g., `["GENMED", "ORTHO"]`) |
| `items[].pmjayEmpanelled` | `boolean` | No | Whether PM-JAY empanelled |
| `items[].pmjaySynthetic` | `boolean` | No | Always hardcoded to `true` per schema comment |
| `items[].hasEmergency` | `boolean` | No | Whether facility has emergency services |
| `items[].rating` | `BigDecimal` | Omitted if `null` | Rating (`NUMERIC(2,1)`) |
| `items[].source` | `String` | No | Data source (schema default `'OSM'`) |
| `items[].priceLow` | `Long` | Omitted if no `procedureCode` (or no available price row) | Minimum available `price_low_inr` for `procedureCode` |
| `items[].priceHigh` | `Long` | Omitted if no `procedureCode` (or no available price row) | Maximum available `price_high_inr` for `procedureCode` |

Example request:
```http
GET /api/v1/facilities?lat=23.52&lng=77.81&radiusKm=10&specialty=ORTHO&procedureCode=KNEE_REPLACEMENT&maxCost=180000&sort=price&page=0&size=20
```

Example response (`200 OK`):
```json
{
  "items": [
    {
      "id": 41,
      "name": "District Hospital Vidisha",
      "type": "HOSPITAL",
      "category": "GOVT",
      "city": "Vidisha",
      "lat": 23.525,
      "lng": 77.808,
      "distanceKm": 0.6,
      "specialties": ["GENMED", "ORTHO"],
      "pmjayEmpanelled": true,
      "pmjaySynthetic": true,
      "hasEmergency": true,
      "rating": 3.6,
      "source": "OSM",
      "priceLow": 60000,
      "priceHigh": 90000
    }
  ],
  "page": 0,
  "size": 20,
  "total": 1
}
```

##### Error Responses

| Status | `error.code` | Trigger / `error.field` |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Only one of `lat`/`lng` provided (`lat` or `lng`); out-of-range/NaN/infinite coordinates (`lat`/`lng`) |
| `400` | `VALIDATION_ERROR` | `radiusKm` given without `lat`/`lng`, or `radiusKm <= 0`/NaN/infinite (`radiusKm`) |
| `400` | `VALIDATION_ERROR` | `page < 0` (`page`) or `size < 1` or `size > 100` (`size`) |
| `400` | `VALIDATION_ERROR` | Invalid `category` (`category`) or invalid `type` (`type`) |
| `400` | `VALIDATION_ERROR` | `maxCost < 0` (`maxCost`) or `maxCost` given without `procedureCode` (`procedureCode`) |
| `400` | `VALIDATION_ERROR` | Invalid `sort` value, `sort=distance` without `lat`/`lng`, or `sort=price` without `procedureCode` (`sort`) |
| `400` | `VALIDATION_ERROR` | Type mismatch on query parameter (e.g., `page=abc`) |
| `404` | `NOT_FOUND` | Unknown `procedureCode` (`"Unknown procedure code: <CODE>"`, field `procedureCode`) |

---

### Area 2: Facility Details (`/facility/:id`)

#### `GET /api/v1/facilities/{id}`

- **Purpose:** Retrieve full details for a single facility, including its specialties, optional distance from caller coordinates, and its associated doctors.
- **Authentication:** None (public).
- **Roles / Permissions:** Public.
- **Request headers:** None used (`Accept-Language` is **not** read).
- **Request body:** None.

##### Path Variables & Query Parameters

| Parameter | Location | Type | Required | Rules & Behavior |
| --- | --- | --- | --- | --- |
| `id` | Path | `long` | Yes | Must be positive (`> 0`). Non-numeric returns `400 VALIDATION_ERROR` with field `id`. |
| `lat` | Query | `Double` | No | Must be provided together with `lng`; finite, `-90 ≤ lat ≤ 90`. |
| `lng` | Query | `Double` | No | Must be provided together with `lat`; finite, `-180 ≤ lng ≤ 180`. |

##### Success Response (`200 OK`)

`FacilityDetail`. Note that `@JsonInclude(NON_NULL)` is applied **only** to `distanceKm` (on both `FacilityDetail` and `DoctorDto`); other `null` fields (such as `phone`, `address`, `rating`, `consultFee`) serialize explicitly as `null`.

| Field | Type | Nullable / Omitted | Description |
| --- | --- | --- | --- |
| `id` | `Long` | No | Facility ID |
| `name` | `String` | No | Facility name |
| `type` | `String` | No | `HOSPITAL`, `CLINIC`, or `DIAGNOSTIC` |
| `category` | `String` | No | `GOVT`, `TRUST`, `PRIVATE_STANDARD`, or `PRIVATE_PREMIUM` |
| `city` | `String` | No | City |
| `lat` | `double` | No | Latitude |
| `lng` | `double` | No | Longitude |
| `distanceKm` | `Double` | Omitted if no `lat`/`lng` | Haversine distance in km (1 decimal place) |
| `specialties` | `String[]` | No | Specialty codes sorted ascending |
| `pmjayEmpanelled` | `boolean` | No | PM-JAY empanelment flag |
| `pmjaySynthetic` | `boolean` | No | Always hardcoded to `true` |
| `hasEmergency` | `boolean` | No | Emergency availability |
| `rating` | `BigDecimal` | Nullable (`null` serialized) | Rating (`NUMERIC(2,1)`) |
| `source` | `String` | No | Data source |
| `address` | `String` | Nullable (`null` serialized) | Street address |
| `phone` | `String` | Always `null` | `phone` column does not exist in `V1__schema.sql` |
| `doctors` | `DoctorDto[]` | No (empty list if none) | Ordered by `specialty` code asc, then doctor `name` asc |
| `doctors[].id` | `Long` | No | Doctor ID |
| `doctors[].name` | `String` | No | Doctor name (synthetic per schema) |
| `doctors[].specialty` | `String` | No | Specialty code (`specialties.code`) |
| `doctors[].qualification` | `String` | Nullable | Qualification |
| `doctors[].facilityId` | `Long` | No | Facility ID |
| `doctors[].facilityName` | `String` | No | Facility name |
| `doctors[].distanceKm` | `Double` | Omitted if no `lat`/`lng` | Same computed distance as parent facility |
| `doctors[].opdDays` | `String` | Nullable | e.g., `"Mon,Wed,Fri"` |
| `doctors[].opdTime` | `String` | Nullable | e.g., `"10:00-14:00"` |
| `doctors[].consultFee` | `Long` | Nullable | Consultation fee in INR (`consult_fee_inr`) |
| `doctors[].languages` | `String` | Nullable | Spoken languages string |
| `doctors[].synthetic` | `boolean` | No | Synthetic data flag |

Example response (`200 OK`, with `lat`/`lng` supplied):
```json
{
  "id": 41,
  "name": "District Hospital Vidisha",
  "type": "HOSPITAL",
  "category": "GOVT",
  "city": "Vidisha",
  "lat": 23.525,
  "lng": 77.808,
  "distanceKm": 0.6,
  "specialties": ["GENMED", "ORTHO"],
  "pmjayEmpanelled": true,
  "pmjaySynthetic": true,
  "hasEmergency": true,
  "rating": 3.6,
  "source": "OSM",
  "address": "Station Road",
  "phone": null,
  "doctors": [
    {
      "id": 5,
      "name": "Dr. A. Sharma",
      "specialty": "ORTHO",
      "qualification": "MS Ortho",
      "facilityId": 41,
      "facilityName": "District Hospital Vidisha",
      "distanceKm": 0.6,
      "opdDays": "Mon,Wed,Fri",
      "opdTime": "10:00-14:00",
      "consultFee": 300,
      "languages": "Hindi, English",
      "synthetic": true
    }
  ]
}
```

##### Error Responses

| Status | `error.code` | Trigger / `error.field` |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Non-numeric `{id}` or `id <= 0` (`"id must be a positive number"`, field `id`) |
| `400` | `VALIDATION_ERROR` | Invalid or partial `lat`/`lng` (`lat` or `lng`) |
| `404` | `NOT_FOUND` | Facility does not exist (`"Facility not found: <id>"`, field `id`) |

---

#### `GET /api/v1/facilities/{id}/services`

- **Purpose:** Retrieve the full list of published service prices for a facility (both available and unavailable rows).
- **Authentication:** None (public).
- **Roles / Permissions:** Public.
- **Request body:** None.
- **Pagination / Filtering:** Not paginated; returns a top-level JSON array. Returns **all** rows in `service_prices` for the facility, including rows with `available = false`.
- **Sorting:** Always ordered by `procedures.name_en ASC, service_prices.room_category ASC` (even when Hindi is requested).

##### Path Variables & Headers

| Name | Location | Type | Required | Rules & Behavior |
| --- | --- | --- | --- | --- |
| `id` | Path | `long` | Yes | Must be `> 0`; facility must exist in `facilities`. |
| `Accept-Language` | Header | `String` | No | Returns `procedures.name_hi` when primary tag is `hi`, `hi-*`, or `hi_` (and non-blank); otherwise `procedures.name_en`. |

##### Success Response (`200 OK`)

`FacilityServiceDto[]`. Note that unlike `AdminServiceResponse`, this public DTO does **not** include `id` or `updatedAt`.

| Field | Type | Description |
| --- | --- | --- |
| `[].procedureCode` | `String` | Procedure code (`procedures.code`) |
| `[].name` | `String` | Localized procedure name (`name_hi` if Hindi and non-blank, else `name_en`) |
| `[].roomCategory` | `String` | `NA`, `GENERAL`, `SEMI_PRIVATE`, or `PRIVATE` |
| `[].priceLow` | `long` | Low price in INR |
| `[].priceHigh` | `long` | High price in INR |
| `[].available` | `boolean` | Availability flag |
| `[].synthetic` | `boolean` | Whether row is synthetic |

Example response (`200 OK`, with `Accept-Language: hi`):
```json
[
  {
    "procedureCode": "MRI_KNEE",
    "name": "घुटने का एमआरआई",
    "roomCategory": "NA",
    "priceLow": 6500,
    "priceHigh": 8000,
    "available": true,
    "synthetic": true
  }
]
```

##### Error Responses

| Status | `error.code` | Trigger / `error.field` |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Non-numeric `{id}` or `id <= 0` (`field: "id"`) |
| `404` | `NOT_FOUND` | Facility does not exist (`"Facility not found: <id>"`, `field: "id"`) |

---

### Area 3: Facility Comparison (`/compare`)

#### `POST /api/v1/compare`

- **Purpose:** Compare 2 or 3 distinct facilities for a specific procedure using weighted scoring across cost, distance, specialty match, PM-JAY empanelment, and rating. Returns ranked results with cost estimate details and a localized explanation string (`reason`).
- **Authentication:** None (public).
- **Roles / Permissions:** Public.
- **Path variables / Query params:** None.
- **Headers:** Optional `Accept-Language` (localizes `cost.label` and `reason` in English or Hindi).

##### Request Body (`CompareRequest`)

| Field | Type | Required | Validation Rules |
| --- | --- | --- | --- |
| `facilityIds` | `Long[]` | Yes (`@NotNull`) | Must contain **2 to 3** items; every element must be non-null and `> 0`; all IDs must be **distinct**. |
| `procedureCode` | `String` | Yes (`@NotBlank`) | Trimmed and uppercased; must exist in `procedures` (case-insensitive lookup; else `404`). |
| `lat` | `Double` | No | Must be provided together with `lng`; finite, `-90 ≤ lat ≤ 90`. |
| `lng` | `Double` | No | Must be provided together with `lat`; finite, `-180 ≤ lng ≤ 180`. |
| `weights` | `CompareWeights` | No | If `null`/omitted, defaults to `{ cost: 0.4, distance: 0.2, specialty: 0.15, pmjay: 0.15, rating: 0.1 }`. **If provided, all 5 fields are required**, each finite, non-NaN, in `[0, 1]`, and `cost + distance + specialty + pmjay + rating` must equal `1.0 ± 0.01`. |

Example request:
```json
{
  "facilityIds": [41, 57, 63],
  "procedureCode": "KNEE_REPLACEMENT",
  "lat": 23.52,
  "lng": 77.81,
  "weights": {
    "cost": 0.4,
    "distance": 0.2,
    "specialty": 0.15,
    "pmjay": 0.15,
    "rating": 0.1
  }
}
```

##### Cost Estimation, Scoring & Ranking Logic (`CompareService`)

1. **Cost estimation (`cost` field):**
   - **Primary (available `service_prices` exist for facility + procedure):**
     - `low = MIN(price_low_inr)`, `high = MAX(price_high_inr)`, `mid = Math.round((low + high) / 2.0)`.
     - `confidence = "MEDIUM"`, `method = "STATISTICAL"`.
     - `sources = [...benchmarkSources, { "name": "Synthetic hospital prices", "year": 2026, "url": null }]`.
   - **Fallback (no available `service_prices`, but `benchmark_rates` exist for procedure):**
     - `median = median(benchmark_rates.rate_inr)`.
     - `low = Math.round(median * 0.75)`, `mid = median`, `high = Math.round(median * 1.25)`.
     - `confidence = "LOW"`, `method = "STATISTICAL"`.
     - `sources = benchmarkSources` (from `benchmark_rates`).
   - **No data:** `cost = null` (serialized explicitly as `null`).
   - **`label`:** `"सांकेतिक अनुमान"` if Hindi, else `"Indicative estimate"`.
2. **Factor normalization (all in `[0, 1]`):**
   - `costNorm`: If `cost == null` → `0.0`. If `maxMid == minMid` (within `1e-9`) → `1.0`. Else `clamp01((maxMid - cost.mid) / (maxMid - minMid))`.
   - `distNorm`: If `lat`/`lng` not provided → `0.5`. Else same lower-is-better formula against `minDist`/`maxDist` (missing fallback `0.5`).
   - `specNorm`: `1.0` if `procedure.specialtyCode == null` or facility has that specialty code; else `0.0`.
   - `pmjayNorm`: `1.0` if `pmjayEmpanelled` is `true`; else `0.0`.
   - `ratingNorm`: `0.5` if `rating == null`; else `clamp01(rating / 5.0)`.
3. **Score & Ranking:**
   - `rawScore = w.cost * costNorm + w.distance * distNorm + w.specialty * specNorm + w.pmjay * pmjayNorm + w.rating * ratingNorm`.
   - `score = Math.round(rawScore * 100.0) / 100.0`.
   - Sorted by: `rawScore` desc (unrounded), then `cost.mid` asc (`null` → `Long.MAX_VALUE`), then `distanceKm` asc (`null` → `Double.MAX_VALUE`), then `facilityId` asc.
   - `rank`: 1-based position (`1`, `2`, `3`).
4. **Reason generation:**
   - Builds candidate factor labels (cost, distance if location provided, specialty match, PM-JAY, rating if present) and sorts by weighted contribution descending.
   - Combines the top 2 factors with `" and "` (Hindi: `" और "`) if the 2nd factor contribution `> 0`.
   - If only 1 factor (or 2nd contribution is `0`) and not PM-JAY empanelled, appends `" but no PM-JAY"` (Hindi: `" लेकिन PM-JAY उपलब्ध नहीं"`).
   - If no factors apply, returns `"Limited data available for comparison"` (Hindi: `"तुलना के लिए सीमित डेटा उपलब्ध"`).

##### Success Response (`200 OK`)

`CompareResponse`. Only `results[].distanceKm` has `@JsonInclude(NON_NULL)`; `cost` and `rating` serialize explicitly as `null` when absent.

| Field | Type | Nullable / Omitted | Description |
| --- | --- | --- | --- |
| `results` | `CompareResultItem[]` | No | Ranked facilities (`rank` 1..N) |
| `results[].rank` | `int` | No | 1-based rank |
| `results[].facilityId` | `Long` | No | Facility ID |
| `results[].name` | `String` | No | Facility name |
| `results[].score` | `double` | No | Weighted score rounded to 2 decimal places |
| `results[].cost` | `CostDto` | Nullable | Cost estimate object or `null` |
| `results[].cost.low` | `long` | — | Low cost in INR |
| `results[].cost.mid` | `long` | — | Midpoint / median cost in INR |
| `results[].cost.high` | `long` | — | High cost in INR |
| `results[].cost.confidence` | `String` | — | `"MEDIUM"` (service price) or `"LOW"` (benchmark fallback) |
| `results[].cost.method` | `String` | — | Always `"STATISTICAL"` |
| `results[].cost.label` | `String` | — | `"Indicative estimate"` (or `"सांकेतिक अनुमान"` in Hindi) |
| `results[].cost.sources` | `SourceDto[]` | — | Array of `{ name, year, url }` |
| `results[].distanceKm` | `Double` | Omitted if no `lat`/`lng` | Haversine distance in km (1 decimal place) |
| `results[].pmjayEmpanelled` | `boolean` | No | PM-JAY empanelment flag |
| `results[].rating` | `BigDecimal` | Nullable | Facility rating |
| `results[].reason` | `String` | No | Localized one-line explanation of ranking |

Example response (`200 OK`, `Accept-Language: en`, assuming `service_prices` and a `PM-JAY HBP` row in `benchmark_rates`):
```json
{
  "results": [
    {
      "rank": 1,
      "facilityId": 41,
      "name": "District Hospital Vidisha",
      "score": 0.97,
      "cost": {
        "low": 60000,
        "mid": 75000,
        "high": 90000,
        "confidence": "MEDIUM",
        "method": "STATISTICAL",
        "label": "Indicative estimate",
        "sources": [
          {
            "name": "PM-JAY HBP",
            "year": 2024,
            "url": null
          },
          {
            "name": "Synthetic hospital prices",
            "year": 2026,
            "url": null
          }
        ]
      },
      "distanceKm": 0.6,
      "pmjayEmpanelled": true,
      "rating": 3.6,
      "reason": "Lowest cost and closest option"
    },
    {
      "rank": 2,
      "facilityId": 63,
      "name": "Lake City Hospital",
      "score": 0.39,
      "cost": {
        "low": 180000,
        "mid": 220000,
        "high": 260000,
        "confidence": "MEDIUM",
        "method": "STATISTICAL",
        "label": "Indicative estimate",
        "sources": [
          {
            "name": "PM-JAY HBP",
            "year": 2024,
            "url": null
          },
          {
            "name": "Synthetic hospital prices",
            "year": 2026,
            "url": null
          }
        ]
      },
      "distanceKm": 49.7,
      "pmjayEmpanelled": true,
      "rating": 4.4,
      "reason": "Has matching specialty and accepts PM-JAY"
    },
    {
      "rank": 3,
      "facilityId": 57,
      "name": "Sample Ortho Care",
      "score": 0.31,
      "cost": {
        "low": 150000,
        "mid": 190000,
        "high": 230000,
        "confidence": "MEDIUM",
        "method": "STATISTICAL",
        "label": "Indicative estimate",
        "sources": [
          {
            "name": "PM-JAY HBP",
            "year": 2024,
            "url": null
          },
          {
            "name": "Synthetic hospital prices",
            "year": 2026,
            "url": null
          }
        ]
      },
      "distanceKm": 49.8,
      "pmjayEmpanelled": false,
      "rating": 4.1,
      "reason": "Has matching specialty and competitive cost"
    }
  ]
}
```

*(Computed from the `CompareServiceTest` fixtures; `sources` omits `PM-JAY HBP` if `benchmark_rates` has no rows for the procedure.)*

##### Error Responses

| Status | `error.code` | Trigger / `error.field` |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Malformed JSON or literal `null` body (`HttpMessageNotReadableException`; `CompareService`'s `req == null` check is unreachable over HTTP) |
| `400` | `VALIDATION_ERROR` | `facilityIds` null, size `< 2` or `> 3`, contains null/`<= 0`, or contains duplicates (`field: "facilityIds"`) |
| `400` | `VALIDATION_ERROR` | `procedureCode` blank (`field: "procedureCode"`) |
| `400` | `VALIDATION_ERROR` | Invalid or partial `lat`/`lng` (`field: "lat"` or `"lng"`) |
| `400` | `VALIDATION_ERROR` | Any weight field missing/null/NaN/infinite/outside `[0,1]`, or sum outside `1.0 ± 0.01` (`field: "weights"`) |
| `404` | `NOT_FOUND` | Unknown `procedureCode` (`field: "procedureCode"`) |
| `404` | `NOT_FOUND` | Any ID in `facilityIds` not found in `facilities` (`field: "facilityIds"`) |

---

### Area 4: Admin Portal (`/admin`)

> **Important:** There is **no** dedicated `GET /api/v1/admin` or `GET /api/v1/admin/dashboard` endpoint in the backend implementation.

As documented in `AdminController.java` and `AdminService.java`, the Admin Portal (`/admin`) composes its dashboard view from the existing admin endpoints below (all requiring JWT auth with role `ADMIN` and an assigned `facility_id`):

- **Dashboard header & KPIs (`serviceCount`, `lastPriceUpdate`, specialties, facility metadata):** `GET /api/v1/admin/facility`
- **Service pricing table:** `GET /api/v1/admin/services`
- **Recent audit log & integrity badge:** `GET /api/v1/admin/audit?verify=true`

---

### Area 5: Admin Services (`/admin/services`)

All endpoints under `/api/v1/admin/services` require:
- **Authentication:** `Authorization: Bearer <jwt>`
- **Role:** `ADMIN` (`ROLE_ADMIN`)
- **Facility scope:** Admin's `users.facility_id` must be non-null; `PUT` and `DELETE` additionally verify that the target row's `service_prices.facility_id` equals `admin.facilityId()`.

#### `GET /api/v1/admin/services`

- **Purpose:** List all `service_prices` rows belonging to the authenticated admin's assigned facility.
- **Headers:** Optional `Accept-Language` (localizes `procedureName` to Hindi when primary tag is `hi`/`hi-*`/`hi_`).
- **Query params / Path vars / Request body:** None.
- **Pagination / Filtering:** Not paginated; no filter query params. Ordered by `procedures.code ASC, service_prices.room_category ASC`.

##### Success Response (`200 OK`)

`AdminServiceResponse[]`.

| Field | Type | Description |
| --- | --- | --- |
| `[].id` | `Long` | `service_prices.id` |
| `[].procedureCode` | `String` | `procedures.code` |
| `[].procedureName` | `String` | Localized procedure name (`name_hi` if Hindi & non-blank, else `name_en`) |
| `[].roomCategory` | `String` | `NA`, `GENERAL`, `SEMI_PRIVATE`, or `PRIVATE` |
| `[].priceLow` | `long` | Low price in INR |
| `[].priceHigh` | `long` | High price in INR |
| `[].available` | `boolean` | Availability flag |
| `[].synthetic` | `boolean` | Whether row is synthetic |
| `[].updatedAt` | `OffsetDateTime` | Last update timestamp (ISO-8601) |

Example response (`200 OK`):
```json
[
  {
    "id": 912,
    "procedureCode": "MRI_KNEE",
    "procedureName": "MRI, knee",
    "roomCategory": "NA",
    "priceLow": 6000,
    "priceHigh": 7500,
    "available": true,
    "synthetic": false,
    "updatedAt": "2026-12-21T02:15:30Z"
  }
]
```

##### Error Responses

| Status | `error.code` | Trigger |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | Missing/invalid JWT or user not found |
| `403` | `FORBIDDEN` | User role is not `ADMIN`, or admin has `facility_id = null` |

---

#### `POST /api/v1/admin/services`

- **Purpose:** Add a new service price entry for the authenticated admin's facility.
- **Headers:** `Content-Type: application/json`; optional `Accept-Language` (localizes `procedureName` in response).
- **Side effects (`@Transactional`):**
  - Inserts into `service_prices` with **`synthetic = FALSE`** and `updated_at = now()`.
  - Records hash-chained audit entry (`action = "CREATE"`, `entity = "service_price"`, `entity_id = <new id>`, `payload = { "facilityId": <facilityId>, "after": { ... } }`).
  - Clears the `"estimates"` Caffeine cache if present.

##### Request Body (`AdminServiceRequest`)

| Field | Type | Required | Validation Rules |
| --- | --- | --- | --- |
| `procedureCode` | `String` | Yes (`@NotBlank`) | Trimmed and uppercased; must exist in `procedures` (case-insensitive; else `404`). |
| `roomCategory` | `String` | No | Blank/`null` defaults to `"NA"`. Otherwise trimmed, uppercased, and must be one of `NA`, `GENERAL`, `SEMI_PRIVATE`, `PRIVATE`. |
| `priceLow` | `Long` | Yes (`@NotNull`) | Must be `≥ 0` (`@Min(0)` and service check). |
| `priceHigh` | `Long` | Yes (`@NotNull`) | Must be `≥ 0` (`@Min(0)`) and **`≥ priceLow`**. |
| `available` | `Boolean` | No | Defaults to `true` when `null`. |

Example request:
```json
{
  "procedureCode": "MRI_KNEE",
  "roomCategory": "NA",
  "priceLow": 6000,
  "priceHigh": 7500,
  "available": true
}
```

##### Success Response (`200 OK`)

Returns `AdminServiceResponse` (same schema as `GET /api/v1/admin/services` item). Note: returns HTTP **`200 OK`**, not `201 Created` (no `@ResponseStatus` annotation on controller method).

##### Error Responses

| Status | `error.code` | Trigger / `error.field` |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | `@Valid` failures (`procedureCode`, `priceLow`, `priceHigh`), malformed JSON, invalid `roomCategory` (`roomCategory`), or `priceHigh < priceLow` (`priceHigh`) |
| `401` | `UNAUTHORIZED` | Missing/invalid JWT or user not found |
| `403` | `FORBIDDEN` | Non-`ADMIN` role or `facility_id = null` |
| `404` | `NOT_FOUND` | Unknown `procedureCode` (`field: "procedureCode"`) |
| `409` | `CONFLICT` | Duplicate `(facility_id, procedure_id, room_category)` (`"Service already exists for <CODE> (<ROOM>). Use PUT to update."`, `field: "procedureCode"`) |

---

#### `PUT /api/v1/admin/services/{id}`

- **Purpose:** Update an existing service price row belonging to the authenticated admin's facility.
- **Path variable:** `id` (`long`, must be `> 0`).
- **Headers:** `Content-Type: application/json`; optional `Accept-Language`.
- **Request body:** Same `AdminServiceRequest` schema and validation rules as `POST`, except when `available` is `null` the existing `before.available()` value is **preserved**. Validation order: `@Valid` runs first, then `requireFacilityId`, `id > 0`, row existence (`404`), and facility ownership (`403`), followed by `roomCategory`, `priceHigh >= priceLow`, `procedureCode` existence (`404`), and uniqueness (`409`).
- **Side effects (`@Transactional`):**
  - Updates `procedure_id`, `room_category`, `price_low_inr`, `price_high_inr`, `available`, and sets `updated_at = now()`. (Does **not** alter the existing `synthetic` column.)
  - Records hash-chained audit entry (`action = "UPDATE"`, `entity = "service_price"`, `entity_id = id`, `payload = { "facilityId": <facilityId>, "before": { ... }, "after": { ... } }`).
  - Clears the `"estimates"` Caffeine cache if present.

##### Success Response (`200 OK`)

Returns updated `AdminServiceResponse`.

##### Error Responses

| Status | `error.code` | Trigger / `error.field` |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Non-numeric or `<= 0` `id` (`id`); `@Valid` errors; malformed JSON; invalid `roomCategory` (`roomCategory`); `priceHigh < priceLow` (`priceHigh`) |
| `401` | `UNAUTHORIZED` | Missing/invalid JWT or user not found |
| `403` | `FORBIDDEN` | Non-`ADMIN` role, `facility_id = null`, or service row belongs to a different facility (`"You can only manage services for your own facility"`) |
| `404` | `NOT_FOUND` | Service ID not found (`field: "id"`) or unknown `procedureCode` (`field: "procedureCode"`) |
| `409` | `CONFLICT` | Another row with `id <> {id}` already uses `(facility_id, procedure_id, room_category)` (`field: "procedureCode"`) |

---

#### `DELETE /api/v1/admin/services/{id}`

- **Purpose:** Delete an existing service price row belonging to the authenticated admin's facility.
- **Path variable:** `id` (`long`, must be `> 0`).
- **Request body:** None.
- **Side effects (`@Transactional`):**
  - Deletes row from `service_prices`.
  - Records hash-chained audit entry (`action = "DELETE"`, `entity = "service_price"`, `entity_id = id`, `payload = { "facilityId": <facilityId>, "before": { ... } }`).
  - Clears the `"estimates"` Caffeine cache if present.

##### Success Response (`204 No Content`)

Empty response body.

##### Error Responses

| Status | `error.code` | Trigger / `error.field` |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Non-numeric or `<= 0` `id` (`field: "id"`) |
| `401` | `UNAUTHORIZED` | Missing/invalid JWT or user not found |
| `403` | `FORBIDDEN` | Non-`ADMIN` role, `facility_id = null`, or service row belongs to a different facility |
| `404` | `NOT_FOUND` | Service ID not found (`field: "id"`) |

---

### Area 6: Admin Facility (`/admin/facility`)

Both endpoints require JWT authentication with role `ADMIN` and a non-null `users.facility_id`.

#### `GET /api/v1/admin/facility`

- **Purpose:** Retrieve the authenticated admin's assigned facility profile along with dashboard metrics (`serviceCount`, `lastPriceUpdate`).
- **Path variables / Query params / Request body:** None.

##### Success Response (`200 OK`)

`AdminFacilityResponse`. Nullable fields (`address`, `rating`, `lastPriceUpdate`) serialize explicitly as `null`.

| Field | Type | Nullable | Description |
| --- | --- | --- | --- |
| `id` | `Long` | No | Assigned facility ID |
| `name` | `String` | No | Facility name |
| `type` | `String` | No | `HOSPITAL`, `CLINIC`, or `DIAGNOSTIC` |
| `category` | `String` | No | `GOVT`, `TRUST`, `PRIVATE_STANDARD`, or `PRIVATE_PREMIUM` |
| `city` | `String` | No | City |
| `address` | `String` | Nullable | Street address |
| `lat` | `double` | No | Latitude |
| `lng` | `double` | No | Longitude |
| `pmjayEmpanelled` | `boolean` | No | PM-JAY empanelment flag |
| `pmjaySynthetic` | `boolean` | No | Always hardcoded to `true` |
| `hasEmergency` | `boolean` | No | Emergency service flag |
| `rating` | `BigDecimal` | Nullable | Facility rating (`NUMERIC(2,1)`) |
| `source` | `String` | No | Data source |
| `specialties` | `String[]` | No | Assigned specialty codes sorted ascending |
| `serviceCount` | `long` | No | Total rows in `service_prices` for this facility (includes unavailable rows) |
| `lastPriceUpdate` | `OffsetDateTime` | Nullable | `MAX(updated_at)` across `service_prices` for this facility (`null` if no services) |

Example response (`200 OK`):
```json
{
  "id": 41,
  "name": "District Hospital Vidisha",
  "type": "HOSPITAL",
  "category": "GOVT",
  "city": "Vidisha",
  "address": "Station Road",
  "lat": 23.525,
  "lng": 77.808,
  "pmjayEmpanelled": true,
  "pmjaySynthetic": true,
  "hasEmergency": true,
  "rating": 3.6,
  "source": "OSM",
  "specialties": ["GENMED", "ORTHO"],
  "serviceCount": 12,
  "lastPriceUpdate": "2026-12-21T02:15:30Z"
}
```

##### Error Responses

| Status | `error.code` | Trigger |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | Missing/invalid JWT or user not found |
| `403` | `FORBIDDEN` | Non-`ADMIN` role or `facility_id = null` |
| `404` | `NOT_FOUND` | Assigned `facility_id` does not exist in `facilities` |

---

#### `PUT /api/v1/admin/facility`

- **Purpose:** Update the profile (and optionally specialties) of the authenticated admin's assigned facility. (`rating` and `source` are **not** editable.)
- **Side effects (`@Transactional`):**
  - Updates `facilities` row for `admin.facilityId()`.
  - If `specialties` is non-null (including empty array `[]`), deletes existing `facility_specialties` rows for the facility and inserts the new deduplicated set. If `specialties` is `null`/omitted, existing specialties are **preserved**.
  - Records hash-chained audit entry (`action = "UPDATE"`, `entity = "facility"`, `entity_id = facilityId`, `payload = { "facilityId": <facilityId>, "before": { ... }, "after": { ... } }`).
  - Clears the `"estimates"` Caffeine cache if present.

##### Request Body (`AdminFacilityUpdateRequest`)

| Field | Type | Required | Validation Rules |
| --- | --- | --- | --- |
| `name` | `String` | Yes (`@NotBlank`) | Trimmed; max 200 characters (`@Size(max = 200)`). |
| `type` | `String` | Yes (`@NotBlank`) | Trimmed, uppercased; must be one of `HOSPITAL`, `CLINIC`, `DIAGNOSTIC`. |
| `category` | `String` | Yes (`@NotBlank`) | Trimmed, uppercased; must be one of `GOVT`, `TRUST`, `PRIVATE_STANDARD`, `PRIVATE_PREMIUM`. |
| `city` | `String` | Yes (`@NotBlank`) | Trimmed; max 60 characters (`@Size(max = 60)`). |
| `address` | `String` | No | Trimmed; blank values are stored as `null`. Max 500 characters (`@Size(max = 500)`). |
| `lat` | `Double` | Yes (`@NotNull`) | Finite, non-NaN, `-90 ≤ lat ≤ 90`. |
| `lng` | `Double` | Yes (`@NotNull`) | Finite, non-NaN, `-180 ≤ lng ≤ 180`. |
| `pmjayEmpanelled` | `Boolean` | Yes (`@NotNull`) | Non-null boolean. |
| `hasEmergency` | `Boolean` | Yes (`@NotNull`) | Non-null boolean. |
| `specialties` | `String[]` | No | If `null`/omitted, preserves existing specialties. If provided, entries must not be `null` or blank; trimmed, uppercased, deduplicated (preserving order), and every code must exist in `specialties` table. |

Example request:
```json
{
  "name": "District Hospital Vidisha",
  "type": "HOSPITAL",
  "category": "GOVT",
  "city": "Vidisha",
  "address": "Station Road, Vidisha",
  "lat": 23.525,
  "lng": 77.808,
  "pmjayEmpanelled": true,
  "hasEmergency": true,
  "specialties": ["GENMED", "ORTHO"]
}
```

##### Success Response (`200 OK`)

Returns updated `AdminFacilityResponse`.

##### Error Responses

| Status | `error.code` | Trigger / `error.field` |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | `@Valid` failures, malformed JSON, invalid `type`/`category`, invalid `lat`/`lng`, blank specialty code (`specialties`), or unknown specialty code (`"Unknown specialty code: <CODE>"`, `field: "specialties"`) |
| `401` | `UNAUTHORIZED` | Missing/invalid JWT or user not found |
| `403` | `FORBIDDEN` | Non-`ADMIN` role or `facility_id = null` |
| `404` | `NOT_FOUND` | Assigned `facility_id` does not exist in `facilities` |

---

### Area 7: Audit Logging

#### `GET /api/v1/admin/audit`

- **Purpose:** Retrieve recent tamper-evident, SHA-256 hash-chained audit entries strictly scoped to the authenticated admin's currently assigned facility, and optionally verify the cryptographic integrity of the entire audit chain in bounded batches.
- **Authentication:** `Authorization: Bearer <jwt>`
- **Role:** `ADMIN` (`ROLE_ADMIN`)
- **Facility scope:** Admin's `users.facility_id` must be non-null.
  - Returned items match:
    ```sql
    (al.entity = 'facility' AND al.entity_id = :facilityId)
    OR (al.entity = 'service_price' AND al.payload->>'facilityId' = :facilityIdAsString)
    ```
  - **Global chain verification:** When `verify=true`, `AuditService#verifyChain` validates the entire `audit_log` chain in bounded keyset-paginated batches (default batch size `500`, `WHERE al.id > ? ORDER BY al.id ASC LIMIT ?`) so memory usage stays constant regardless of table size.
- **Pagination / Sorting / Filtering:** No pagination or filter parameters. Fixed `ORDER BY al.id DESC LIMIT 200`.

##### Query Parameters

| Parameter | Type | Required | Default | Rules & Behavior |
| --- | --- | --- | --- | --- |
| `verify` | `boolean` | No | `true` | When `true`, computes and returns `chainValid`. When `false`, skips verification and omits `chainValid` from JSON (`@JsonInclude(NON_NULL)`). |

##### Hash-Chain Mechanics (`AuditService`)

- **Genesis hash:** `"0".repeat(64)` (64 zeros) for the first row.
- **Write serialization:** Acquires PostgreSQL transaction-scoped advisory lock `pg_advisory_xact_lock(72409131)` before reading the latest hash and inserting, preventing concurrent appends from forking `prev_hash`.
- **Canonical JSON:** Serializes `payload` via Jackson with `ORDER_MAP_ENTRIES_BY_KEYS` and `SORT_PROPERTIES_ALPHABETICALLY` (and top-level `TreeMap`) so PostgreSQL `JSONB` key reordering does not break hash verification.
- **Hash formula (UTF-8, lowercase hex SHA-256):**
  ```text
  SHA-256(prevHash + "|" + action + "|" + entity + "|" + entityId + "|" + canonicalPayload)
  ```
- **Writers in current codebase:**
  - `AdminService#updateMyFacility` → `action="UPDATE"`, `entity="facility"`, `entity_id=facilityId`, `payload={ facilityId, before, after }`
  - `AdminService#createService` → `action="CREATE"`, `entity="service_price"`, `entity_id=serviceId`, `payload={ facilityId, after }`
  - `AdminService#updateService` → `action="UPDATE"`, `entity="service_price"`, `entity_id=serviceId`, `payload={ facilityId, before, after }`
  - `AdminService#deleteService` → `action="DELETE"`, `entity="service_price"`, `entity_id=serviceId`, `payload={ facilityId, before }`

##### Success Response (`200 OK`)

`AuditResponse`.

| Field | Type | Nullable / Omitted | Description |
| --- | --- | --- | --- |
| `chainValid` | `Boolean` | Omitted when `verify=false` | `true` if global hash chain passes verification, `false` if broken/tampered |
| `items` | `AuditItemDto[]` | No | Up to 200 most recent scoped audit rows (`id DESC`) |
| `items[].id` | `Long` | No | `audit_log.id` |
| `items[].action` | `String` | No | `CREATE`, `UPDATE`, or `DELETE` |
| `items[].entity` | `String` | No | `"facility"` or `"service_price"` |
| `items[].entityId` | `Long` | No | Target row ID |
| `items[].by` | `String` | Nullable | Actor email (`users.email` via `LEFT JOIN`; `null` if user deleted) |
| `items[].at` | `OffsetDateTime` | No | Creation timestamp (`audit_log.created_at`) |
| `items[].payload` | `Map<String, Object>` | No | Parsed JSONB snapshot (empty object `{}` on JSON parse failure) |
| `items[].hash` | `String` | No | Trimmed 64-char hex SHA-256 hash |
| `items[].prevHash` | `String` | No | Trimmed 64-char hex hash of previous row (or 64 zeros for genesis) |

Example response (`200 OK`, `GET /api/v1/admin/audit?verify=true`):
```json
{
  "chainValid": true,
  "items": [
    {
      "id": 2,
      "action": "UPDATE",
      "entity": "service_price",
      "entityId": 912,
      "by": "admin@demo.local",
      "at": "2026-12-21T02:20:00Z",
      "payload": {
        "after": {
          "available": true,
          "priceHigh": 8000,
          "priceLow": 6500,
          "procedureCode": "MRI_KNEE",
          "roomCategory": "NA"
        },
        "before": {
          "available": true,
          "priceHigh": 7500,
          "priceLow": 6000,
          "procedureCode": "MRI_KNEE",
          "roomCategory": "NA"
        },
        "facilityId": 41
      },
      "hash": "<64-char-sha256-hex>",
      "prevHash": "<64-char-previous-sha256-hex>"
    }
  ]
}
```

##### Error Responses

| Status | `error.code` | Trigger |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Non-boolean `verify` parameter (`field: "verify"`) |
| `401` | `UNAUTHORIZED` | Missing/invalid JWT or user not found |
| `403` | `FORBIDDEN` | Non-`ADMIN` role or `facility_id = null` |

---

### Area 8: Public Catalog (`/specialties`, `/procedures`)

#### `GET /api/v1/specialties`

- **Purpose:** Return all specialties from the database ordered by `code ASC`.
- **Authentication:** None (public).
- **Success Response (`200 OK`):** JSON array of `{ code, nameEn, nameHi }` (`[]` when empty).

#### `GET /api/v1/procedures?specialty=&q=`

- **Purpose:** Search and filter procedures from the database ordered by `p.code ASC`.
- **Authentication:** None (public).
- **Query Parameters:**
  - `specialty` (optional, max 40 chars): Trimmed and uppercased (`Locale.ROOT`), case-insensitive exact match on `specialties.code`.
  - `q` (optional, max 100 chars): Trimmed, escaped parameterized `LIKE` search (`ESCAPE '\'`) across `p.code`, `p.name_en`, and `p.name_hi`.
- **Success Response (`200 OK`):** JSON array of `{ code, nameEn, nameHi, specialty, type, typicalStayDays }`.
- **Error Responses:** `400 VALIDATION_ERROR` when `specialty` (> 40 chars) or `q` (> 100 chars) exceeds max length.

---

### Area 9: Doctors (Merged via PR #5)

#### `GET /api/v1/doctors?specialty=&facilityId=&lat=&lng=`

- **Purpose:** Return doctors matching optional specialty and facility filters; computes Haversine `distanceKm` and sorts nearest-first when `lat` and `lng` are both supplied.
- **Authentication:** None (public; explicitly allowlisted in `SecurityConfig`).
- **Controller:** `com.neuralknights.parakh.doctor.DoctorController#getDoctors`.
- **Query Parameters:**
  - `specialty` (optional): Case-insensitive exact match on `specialties.code`.
  - `facilityId` (optional, `Long`): Exact match on `doctors.facility_id`.
  - `lat`, `lng` (optional pair): Must be provided together; `lat ∈ [-90, 90]`, `lng ∈ [-180, 180]`.
- **Success Response (`200 OK`):** `{ "items": [{ id, name, specialty, qualification, facilityId, facilityName, distanceKm, opdDays, opdTime, consultFee, languages, synthetic }] }`.
- **Error Responses:** `400 VALIDATION_ERROR` for partial, `NaN`/`Infinity`, or out-of-range coordinates (translated via `GlobalExceptionHandler` from `ResponseStatusException`). Specialty filtering normalizes with `Locale.ROOT`; distance calculations reuse `GeoUtils.distanceKm(...)`.

---

### Area 10: Care Plans & Reminders (Merged via PR #5)

All routes under `/api/v1/plans/**` and `/api/v1/reminders/upcoming` require a valid JWT (`authenticated()`) and strictly scope database access to `user.id()` from the Spring Security context (`PlanController`, `PlanResourceController`).

- `POST /api/v1/plans` — Create a care plan (`201 Created`).
- `GET /api/v1/plans` — List the authenticated user's plans with aggregated `spent`.
- `GET /api/v1/plans/{id}` — Retrieve a single owned plan with `items`, `expenses`, and `reminders` (`404` if missing or owned by another user).
- `PATCH /api/v1/plans/{id}` — Update owned plan `title` / `budget`.
- `DELETE /api/v1/plans/{id}` — Delete owned plan (`204 No Content`).
- `POST /api/v1/plans/{id}/items`, `PATCH /api/v1/plans/{id}/items/{itemId}`, `DELETE /api/v1/plans/{id}/items/{itemId}` — Manage checklist items on an owned plan.
- `POST /api/v1/plans/{id}/expenses`, `DELETE /api/v1/plans/{id}/expenses/{expenseId}` — Manage expenses (`TREATMENT`, `MEDICINE`, `TEST`, `TRAVEL`, `STAY`, `OTHER`).
- `POST /api/v1/plans/{id}/reminders`, `PATCH /api/v1/plans/{id}/reminders/{reminderId}`, `DELETE /api/v1/plans/{id}/reminders/{reminderId}` — Manage reminders on an owned plan.
- `GET /api/v1/reminders/upcoming` — Return up to 5 undone reminders across the authenticated user's plans ordered by `remind_at ASC`.

> **Error & validation behavior:** All `400` and `404` responses use the standard `{ "error": { "code", "message", "field"? } }` envelope via `ApiException` and `GlobalExceptionHandler`. Invalid `Long` (`estimateId`, `budget`, `amount`), `LocalDate` (`dueDate`, `spentOn`), `OffsetDateTime` (`remindAt`), `Boolean` (`done`), or blank/non-string values return `400 VALIDATION_ERROR` (never `500`). Expense `category` values are trimmed and uppercased using `Locale.ROOT`.

---

### Other Implemented Endpoints

#### `GET /api/v1/health`

- **Controller:** `HealthController#health`
- **Purpose:** Warm-up ping (documented as used on first load by frontend / Render health check).
- **Authentication:** None (public).
- **Success Response (`200 OK`):**
  ```json
  {
    "status": "UP",
    "db": "UP",
    "model": "STATISTICAL",
    "llm": "UP"
  }
  ```
- **Caveat:** Values are currently **hardcoded** (`// TODO(Ilma): report real db / model / llm status`).

---

## 6. Database & Service Dependencies

### 6.1 Endpoint-to-Dependency Matrix

| Endpoint(s) | Services / Filters | Repositories | DB Tables (R = Read, W = Write) | Other Dependencies |
| --- | --- | --- | --- | --- |
| `GET /api/v1/facilities` | `FacilityService`, `GeoUtils` | `FacilityRepository` | `facilities` (R), `facility_specialties` (R), `specialties` (R), `procedures` (R), `service_prices` (R) | — |
| `GET /api/v1/facilities/{id}` | `FacilityService`, `GeoUtils` | `FacilityRepository` | `facilities` (R), `facility_specialties` (R), `specialties` (R), `doctors` (R) | — |
| `GET /api/v1/facilities/{id}/services` | `FacilityService`, `LocalizedText` | `FacilityRepository` | `facilities` (R), `service_prices` (R), `procedures` (R) | — |
| `POST /api/v1/compare` | `CompareService`, `GeoUtils`, `LocalizedText` | `FacilityRepository` | `procedures` (R), `specialties` (R), `facilities` (R), `facility_specialties` (R), `service_prices` (R), `benchmark_rates` (R) | — |
| `GET /api/v1/admin/facility` | `JwtAuthFilter`, `AdminService` | `AdminRepository` | `users` (R), `facilities` (R), `facility_specialties` (R), `specialties` (R), `service_prices` (R) | JWT HMAC key |
| `PUT /api/v1/admin/facility` | `JwtAuthFilter`, `AdminService`, `AuditService`, `GeoUtils` | `AdminRepository` | `users` (R), `facilities` (R/W), `specialties` (R), `facility_specialties` (R/W), `service_prices` (R), `audit_log` (R/W) | JWT HMAC key, `pg_advisory_xact_lock`, Caffeine cache `"estimates"` (clear) |
| `GET /api/v1/admin/services` | `JwtAuthFilter`, `AdminService`, `LocalizedText` | `AdminRepository` | `users` (R), `service_prices` (R), `procedures` (R) | JWT HMAC key |
| `POST /api/v1/admin/services` | `JwtAuthFilter`, `AdminService`, `AuditService`, `LocalizedText` | `AdminRepository` | `users` (R), `procedures` (R), `service_prices` (R/W), `audit_log` (R/W) | JWT HMAC key, `pg_advisory_xact_lock`, Caffeine cache `"estimates"` (clear) |
| `PUT /api/v1/admin/services/{id}` | `JwtAuthFilter`, `AdminService`, `AuditService`, `LocalizedText` | `AdminRepository` | `users` (R), `procedures` (R), `service_prices` (R/W), `audit_log` (R/W) | JWT HMAC key, `pg_advisory_xact_lock`, Caffeine cache `"estimates"` (clear) |
| `DELETE /api/v1/admin/services/{id}` | `JwtAuthFilter`, `AdminService`, `AuditService` | `AdminRepository` | `users` (R), `service_prices` (R/W), `procedures` (R, via `findServiceById`), `audit_log` (R/W) | JWT HMAC key, `pg_advisory_xact_lock`, Caffeine cache `"estimates"` (clear) |
| `GET /api/v1/admin/audit` | `JwtAuthFilter`, `AuditService` | Direct `JdbcTemplate` | `users` (R), `audit_log` (R) | JWT HMAC key |
| `GET /api/v1/health` | — | — | None | Hardcoded response |

### 6.2 Schema Coverage (`V1__schema.sql`)

- **Actively used (9 tables):** `specialties`, `facilities`, `facility_specialties`, `procedures`, `benchmark_rates`, `service_prices`, `users`, `audit_log`, `doctors`.
- **Present in schema but not yet used by backend code (11 tables):** `health_profiles`, `estimates`, `plans`, `plan_items`, `expenses`, `reminders`, `chat_sessions`, `chat_messages`, `bill_checks`, `bill_check_items`, `estimate_reviews`.

---

## 7. Implemented vs. Pending / Incomplete Integration

| Item | Status | Evidence in Code |
| --- | --- | --- |
| Facility Discovery (`GET /api/v1/facilities`) | Implemented | `FacilityController`, `FacilityService`, `FacilityRepository` |
| Facility Details & Services (`GET /api/v1/facilities/{id}`, `/{id}/services`) | Implemented | `FacilityController`, `FacilityService`, `FacilityRepository` |
| Facility Comparison (`POST /api/v1/compare`) | Implemented | `CompareController`, `CompareService` (uses `STATISTICAL` method only) |
| Admin Facility (`GET/PUT /api/v1/admin/facility`) | Implemented | `AdminController`, `AdminService`, `AdminRepository` |
| Admin Services CRUD (`GET/POST /api/v1/admin/services`, `PUT/DELETE /{id}`) | Implemented | `AdminController`, `AdminService`, `AdminRepository` |
| Tamper-Evident Audit Log (`GET /api/v1/admin/audit`) | Implemented | `AuditController`, `AuditService` |
| JWT verification filter & `/api/v1/admin/**` RBAC | Implemented | `SecurityConfig`, `JwtAuthFilter`, `AuthenticatedUser` |
| Auth / Login / Registration endpoints (JWT issuance) | **Not implemented** | No auth controller exists in `backend/src/main/java` |
| Auth protection for `/me/**`, `/plans/**`, `/bill-checks/{id}` | **Pending** | Comment in `SecurityConfig`: *"other endpoints stay open until Ilma finishes auth protection..."* |
| Dedicated `/api/v1/admin` dashboard endpoint | **Not implemented** | Dashboard fields come from `GET /api/v1/admin/facility` |
| ML cost model integration & `@Cacheable("estimates")` | **Not implemented** | `CompareService` always returns `method: "STATISTICAL"`; `AdminService` clears `"estimates"` cache but nothing populates it yet |
| Real health checks (`db`, `model`, `llm`) | **Pending** | `HealthController` returns hardcoded `"UP"` / `"STATISTICAL"` with `TODO(Ilma)` |
| Assistant / LLM API endpoints | **Not implemented** | `LlmService.java` exists (Groq OpenAI-compatible client) but is not referenced by any controller |
| Facility phone number | **Missing in schema** | `FacilityService#getById` returns `phone: null` (`// phone column is not present in V1__schema.sql`) |
| Non-synthetic PM-JAY status flag | **Hardcoded synthetic** | `pmjaySynthetic` is hardcoded to `true` in `FacilityService` and `AdminService` |
| Database seed loader / `V2__seed.sql` | **Not present in backend** | Only `V1__schema.sql` exists; `data/benchmark_rates.csv` currently contains only the header row |
| Patient feature APIs (estimates, plans, expenses, reminders, bill checks, reviews, health profiles, chat) | **Not implemented** | Tables exist in `V1__schema.sql`, no controllers/services yet |

---

## 8. Assumptions, Subtle Behaviors & Areas Needing Confirmation

1. **`POST /api/v1/admin/services` status code:** Returns `200 OK` rather than `201 Created`. Confirm whether frontend/API contract expects `200` or `201`.
2. **`maxCost` filtering basis:** `GET /api/v1/facilities` compares `maxCost` against `priceLow` (`item.priceLow() <= maxCost`), not `priceHigh` or midpoint. Confirm this matches product intent.
3. **In-memory filtering & pagination:** `GET /api/v1/facilities` loads all SQL-filtered facilities into memory, filters `radiusKm`/`maxCost`, sorts, and slices in Java. Acceptable for small datasets, but worth revisiting if facility count grows significantly.
4. **SQL `LIKE` wildcards in `q`:** `FacilityRepository#findFiltered` embeds `q` inside `"%" + query.toLowerCase() + "%"` without escaping `%` or `_`.
5. **Global audit verification cost:** `GET /api/v1/admin/audit?verify=true` loads the **entire** `audit_log` table into memory without an advisory lock. Confirm whether concurrent reads during writes or table growth require optimization later.
6. **Audit scoping OR clause:** `AuditService#listForAdmin` returns rows matching the admin's `facility_id` **OR** `al.user_id = adminUserId`. If an admin were ever reassigned to a different facility, they would still see their own historical actions on the previous facility.
7. **`GET /api/v1/facilities/{id}/services` vs `GET /api/v1/facilities`:** The discovery endpoint requires `available = TRUE` for `procedureCode` filtering and price aggregation, whereas `/{id}/services` returns **both** available and unavailable services and sorts by `name_en` even when `Accept-Language: hi` is sent.
8. **`PUT /api/v1/admin/services/{id}` synthetic flag:** `POST` sets `synthetic = FALSE`, while `PUT` leaves `synthetic` unchanged. Confirm whether an admin editing a synthetic seeded price should flip `synthetic` to `FALSE`.
9. **Compare `cost: null` interaction:** If one facility in `POST /api/v1/compare` has no service price and no benchmark rates (`cost == null`) while others have costs, its `costNorm` is `0.0` while `minMid`/`maxMid` exclude it; if `facilityIds` has all `cost == null`, `minMid = maxMid = 0` but `costNorm` is still `0.0`.
10. **Unhandled Spring MVC exceptions:** `GlobalExceptionHandler` does not declare handlers for `405 Method Not Allowed` or `404` unmapped routes, so they return `500 INTERNAL`.
11. **JWT secret length & token claims:** `JwtAuthFilter` uses `Keys.hmacShaKeyFor(...)` with the UTF-8 bytes of `app.jwt-secret`, which requires at least 32 bytes for HS256. Confirm the exact `sub` format (numeric `user.id` vs `email`) and token expiration policy once the auth module is merged.
12. **Swagger UI exposure:** Because `.anyRequest().permitAll()` is active, `/swagger-ui.html` and `/v3/api-docs` are public. Confirm whether that is intended for production.
13. **Case sensitivity of `specialtyMatch` in comparison:** `CompareService` checks `specs.contains(procedure.specialtyCode().toUpperCase())` without uppercasing the facility's `specialties.code` values loaded from the database (unlike `FacilityRepository#findFiltered`, which uses `UPPER(s.code)`). This relies on `specialties.code` being stored in uppercase.

---

## 9. Files Inspected

| Category | Files |
| --- | --- |
| Controllers | `FacilityController.java`, `CompareController.java`, `AdminController.java`, `AuditController.java`, `HealthController.java` |
| DTOs | `FacilityDtos.java`, `CompareDtos.java`, `AdminDtos.java`, `AuditDtos.java` |
| Services | `FacilityService.java`, `CompareService.java`, `AdminService.java`, `AuditService.java`, `LlmService.java` |
| Repositories | `FacilityRepository.java`, `AdminRepository.java` |
| Security & Common | `SecurityConfig.java`, `JwtAuthFilter.java`, `AuthenticatedUser.java`, `GlobalExceptionHandler.java`, `ApiException.java`, `GeoUtils.java`, `LocalizedText.java`, `PageResponse.java`, `ParakhApplication.java` |
| Config & Schema | `backend/pom.xml`, `backend/.env.example`, `backend/src/main/resources/application.yml`, `backend/src/main/resources/db/migration/V1__schema.sql` |
| Tests (cross-check) | `AdminSecurityMvcTest.java`, `AdminServiceTest.java`, `AuditServiceTest.java`, `CompareServiceTest.java`, `FacilityServiceTest.java` |
| Reference Data & Docs | `data/specialties.csv`, `data/procedures.csv`, `data/benchmark_rates.csv`, `README.md`, `docs/design-pack.md` (partial) |
