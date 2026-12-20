# Parakh — Design Pack

Dec 20, 2026 · Team Neural Knights · HACKxCRAFT Round 2

## AI context

Every team member pastes the block below into their AI coding tool (Claude Code `CLAUDE.md`, Cursor rules, or the first message of a ChatGPT/Claude chat) before writing code, so all five AI assistants build the same product the same way. `The app's working name is Parakh; if the team picks another, change it everywhere`.

```markdown
# Parakh — project context for AI assistants

## What we are building
A web app (installable on phones as a PWA) that helps families in Tier 2/3 Indian towns plan medical treatment:
1. Where to go: symptom → medical specialty (never a diagnosis) → nearby hospitals on a map.
2. What it will really cost: ML cost ranges with confidence + source, itemized, PLUS "true cost" (travel, attendant stay, lost wages, medicines, follow-ups).
3. Whether a bill is fair: OCR a hospital estimate/bill → compare each item to public CGHS and PM-JAY (Ayushman Bharat) rates → flag overcharges.
4. Planning: treatment plan, budget, expense tracker, reminders.
Two interfaces: Patient app and Hospital Admin portal.
Hackathon: HACKxCRAFT Round 2, team Neural Knights. Deadline 22 Dec 2026, 01:00 IST (hard stop 02:00).

## Hard rules (judged — never break)
- Never diagnose. The assistant suggests a SPECIALTY and says "consult a qualified doctor".
- Red-flag symptoms (chest pain, breathlessness, stroke signs, heavy bleeding, unconsciousness, suicidal thoughts) → stop the chat, show 108 + nearest emergency hospital.
- Every cost is labelled "Indicative estimate" with a range, a confidence level and its data source.
- Synthetic or public data only. No real patient data.
- Health profile only with explicit consent; user can delete it.
- English and Hindi in all patient-facing text (i18n keys, no hard-coded strings).

## Stack
- Frontend: React 18 + Vite + TypeScript, Tailwind CSS, React Router, TanStack Query, Leaflet + OpenStreetMap, i18next (en, hi), vite-plugin-pwa, Tesseract.js (OCR in the browser).
- Backend: Java 21, Spring Boot 3, Spring Web, Spring Data JPA, Spring Security (JWT, roles PATIENT/ADMIN), PostgreSQL 16, Flyway, springdoc-openapi.
- LLM: Spring AI (OpenAI starter) pointed at Groq's OpenAI-compatible API, called only from the backend. Key in env var GROQ_API_KEY, never in the frontend.
- ML: trained offline in Python by Fatima (scikit-learn quantile regression, q=0.1/0.5/0.9), exported as /data/cost_quantiles.csv and loaded by the backend. No Python at runtime.
- Hosting: Vercel (frontend), Render (backend), Neon (PostgreSQL).

## Repo layout (monorepo)
/frontend   React app (patient + admin routes)
/backend    Spring Boot API (loads the cost model table, package ml)
/data       CSV seeds: cghs_rates, pmjay_packages, facilities, service_prices
/ml         Fatima's training notebook (offline only)
/docs       design docs, API contract

## Conventions
- API base path /api/v1, JSON, camelCase fields, money as integer rupees (INR), dates ISO-8601.
- Errors: { "error": { "code": "STRING", "message": "..." } } with proper HTTP status.
- Frontend calls only the backend, never Groq directly.
- Every cost response includes: low, mid, high, confidence (LOW/MEDIUM/HIGH), sources[].
- One branch per person: feat/<name>-<area>. PRs into main; Ilma merges.
- Mock data first: frontend builds against /frontend/src/mocks until the real endpoint is ready.
- Keep components small, typed props, no any.
```

## Product requirements

The product answers three questions for a Tier 2/3 family before treatment: where to go, what it will really cost, and whether the bill is fair. It must cover every core requirement (A–F) of the problem statement and win on cost truth.

### Problem

Patients in small towns cannot find the right specialist, compare hospitals, or predict the total cost of treatment. Prices are opaque, government rates (CGHS, PM-JAY) are unknown to most families, and travel, stay and lost wages are never counted.

### Users

| User | Goal | Example |
| --- | --- | --- |
| Patient or family member | Find the right care and know the full cost | Ramesh, 52, Vidisha, knee pain, Hindi speaker |
| Hospital administrator | Publish services, prices and availability | Admin of a 100-bed private hospital in Bhopal |
| Judge (demo audience) | See real AI, real data, clear value | HACKxCRAFT panel |

### Scope for the deadline

| Area | Feature | Brief section | Priority |
| --- | --- | --- | --- |
| Assistant | Hindi/English chat, symptom → specialty, red-flag emergency stop | A | Must |
| Cost | ML cost range + confidence + sources, itemized breakdown | B | Must |
| Cost | True cost add-ons: travel, attendant stay, lost wages, medicines, follow-ups | B | Must (differentiator) |
| Discovery | Map of facilities, filters: specialty, distance, cost band, PM-JAY | C | Must |
| Compare | Up to 3 hospitals side by side, ranked, with a “why” explanation | D | Must |
| Planning | Plan, budget, expense tracker, reminders, consented profile | E | Must |
| Admin | Hospital admin portal: services, prices, availability | F | Must |
| Bill check | OCR an estimate/bill → compare to CGHS/PM-JAY → flag overcharges | Advanced | Must (differentiator) |
| PM-JAY | Show empanelled hospitals and estimated out-of-pocket under the scheme | Advanced | Should |
| Reports | LLM summary of a synthetic medical report | Advanced | Could |
| Voice | Hindi voice input (Web Speech API) | A | Could |
| Audit | Hash-chained log of admin price changes | Advanced | Could |

Out of scope: online booking, payments, real patient data, diagnosis, telemedicine, blockchain.

### Acceptance criteria

- [ ] “Ghutne mein dard hai” returns Orthopaedics, a safety note and no diagnosis, in Hindi.
- [ ] “Seene mein dard” (chest pain) shows 108 and the nearest emergency facility instead of chat.
- [ ] A knee replacement estimate for Bhopal shows low/mid/high, confidence, itemized lines and at least one source.
- [ ] Adding home town Vidisha + 1 attendant + 5 days adds travel, stay and lost wages to a true total.
- [ ] The map lists orthopaedic facilities within the chosen radius, filterable by PM-JAY.
- [ ] Comparing 3 hospitals shows a rank and a one-line reason for each.
- [ ] Uploading a sample bill flags each item priced above its benchmark range.
- [ ] A patient can save a plan with budget, add an expense and see an upcoming reminder.
- [ ] An admin can add a service price; the patient estimate reflects it.
- [ ] Every money figure is labelled “Indicative estimate”.

### Success metrics for the demo

- Full Ramesh journey (chat → map → estimate → true cost → compare → bill check → plan) in under 4 minutes.
- Cost model error reported honestly on a held-out synthetic set (MAE in rupees and interval coverage %).
- Zero console errors and no blank screens during the recorded demo.

## System architecture

Three deployable parts: a React app on Vercel, a Spring Boot API on Render (with the ML cost model and Spring AI inside it) and PostgreSQL on Neon. The browser does the OCR; only the backend holds keys and talks to the LLM, the ML model and the database.

```mermaid
flowchart TB
  subgraph Client["Client · Vercel"]
    PA["Patient app (PWA)<br/>React · Hindi/English · Leaflet · Tesseract.js OCR"]
    AP["Hospital admin portal<br/>same React app, ADMIN role"]
  end
  subgraph BE["Backend · Spring Boot 3 · Render"]
    M1["Auth · Facilities · Estimates · True cost · Compare"]
    M2["Bill check · Assistant · Plans · Admin · Audit log"]
    CM["Cost model table<br/>(trained offline in Python by Fatima)"]
    SAI["Spring AI ChatClient"]
  end
  DB[("PostgreSQL · Neon")]
  LLM["Groq LLM<br/>chat, red-flag check, bill line mapping"]
  Client -- "HTTPS · JSON · JWT" --> BE
  BE -- "JPA + Flyway" --> DB
  SAI -- "server-side key" --> LLM
```

*Diagram: One backend serves the ML cost table and the LLM client; Python stays offline (system architecture · 3 tiers, 3 deployables)*

The patient app and the admin portal are one React codebase split by role; every arrow below the client starts at the backend.

### Components

| Component | Responsibility | Tech | Owner |
| --- | --- | --- | --- |
| Patient app | Chat, map, estimate, true cost, compare, bill check, plans | React, Vite, TypeScript, Tailwind, Leaflet, Tesseract.js, i18next | Muneeba, Mubashshira, Shariba |
| Admin portal | Facility profile, services and prices | Same React app, ADMIN routes | Shariba |
| Backend API | Auth, business logic, caching, LLM and ML calls, audit | Java 21, Spring Boot 3, JPA, Security, Flyway, Spring AI | Ilma |
| ML cost model | Cost range prediction, model metrics | scikit-learn notebook → CSV loaded by Java | Fatima |
| Database | Facilities, catalog, rates, prices, users, plans, audit | PostgreSQL 16 (Neon) | Ilma, Zuha |
| LLM | Chat replies, red-flag check, bill line mapping | Groq API (OpenAI-compatible) | Ilma |
| Maps | Tiles and facility locations | OpenStreetMap tiles; facilities cached from Overpass | Zuha, Mubashshira |

### Key decisions

| Decision | Choice | Reason |
| --- | --- | --- |
| Web vs native | Responsive web + PWA | One codebase, installable on phones, fits 33 hours |
| Backend language | Spring Boot | Team lead’s strongest stack; clean modules for 10 features |
| ML trained in Python, served by Java | Offline notebook exports a quantile table | Fatima already knows scikit-learn; no Python server to deploy; the app still works on the SQL fallback if the table is late |
| LLM client | Spring AI ChatClient | Typed Java records from LLM output; provider is a config change; fits the Spring stack |
| OCR location | In the browser (Tesseract.js) | Bills never leave the phone; no server OCR setup |
| LLM role | Explain and map only | Numbers come from data and the model, so answers stay checkable |
| Facilities data | Pre-cached from OpenStreetMap | Avoids live API limits during the demo |
| Blockchain | Not used | No marks for it; conflicts with deleting health data; hash-chained audit log covers tamper evidence |

## System flows

Four flows carry the demo. The assistant flow branches on safety; the other three run straight through, so they are numbered steps.

### 1. Assistant: symptom to specialty

*Diagram: A red-flag symptom skips the chat and shows 108 first (assistant flow · 1 decision, 7 steps)*

```mermaid
flowchart LR
  A["User message"] --> B["Remove name, phone"]
  B --> C{"Red flag?<br/>keywords en+hi, then LLM"}
  C -- yes --> E["Show 108 + nearest ER"]
  C -- no --> D["LLM: suggest specialty<br/>(Groq down: keyword map)"]
  D --> F["No-diagnosis check"]
  F --> G["Reply + specialty chips"]
  G --> H["Map filtered by specialty"]
```

The red-flag check runs before any normal answer, so an emergency never waits for the LLM; if Groq fails, a keyword-to-specialty map still answers.

### 2. Cost estimate and true cost

1. Patient picks a procedure (or a specialty chip from chat), city, hospital category and room type.
2. Frontend calls POST /api/v1/estimates.
3. Backend checks the 24 h cache; on a miss it looks up the cost model table (trained by Fatima) for low, mid, high and confidence.
4. Backend adds itemized lines (procedure, consumables, room × days, tests, medicines, follow-ups) and sources (CGHS, PM-JAY, synthetic hospital data).
5. Patient opens “Add true cost”: home town, travel mode, attendants, days, daily wage.
6. Backend computes travel, stay and lost wages, each with its formula, and returns the true total; if the facility accepts PM-JAY, it also returns the estimated out-of-pocket amount.
7. Patient saves it into a treatment plan as the budget.

### 3. Bill check

1. Patient uploads a photo or PDF of an estimate or bill.
2. Tesseract.js reads the text in the browser; the patient corrects any wrong line or amount.
3. Frontend sends the line items (text + amount) and the facility category to POST /api/v1/bill-checks.
4. Backend asks the LLM (JSON mode) to map each line to a catalog code; unmatched lines become UNKNOWN.
5. Backend compares each amount with the benchmark range for that category: FAIR, HIGH or VERY\_HIGH.
6. Frontend shows a table with the benchmark range, the status and a suggested question to ask the hospital.

### 4. Admin price update

1. Admin logs in (role ADMIN) and opens Services.
2. Admin adds or edits a price range for a service.
3. Backend validates it, saves it and writes an audit row (previous hash + new hash).
4. The estimate cache for that facility is cleared, so the next patient estimate uses the new price.

## Data model

PostgreSQL, normalized to third normal form: every fact lives in one table and other tables point to it by id. Arrows in the boxes are foreign keys.

```mermaid
erDiagram
  specialties ||--o{ facility_specialties : ""
  facilities ||--o{ facility_specialties : ""
  specialties ||--o{ procedures : ""
  procedures ||--o{ benchmark_rates : ""
  facilities ||--o{ service_prices : ""
  procedures ||--o{ service_prices : ""
  facilities |o--o{ users : "admins"
  users ||--o| health_profiles : ""
  users ||--o{ estimates : ""
  procedures ||--o{ estimates : ""
  users ||--o{ plans : ""
  estimates |o--o{ plans : ""
  plans ||--o{ plan_items : ""
  plans ||--o{ expenses : ""
  plans ||--o{ reminders : ""
  users |o--o{ chat_sessions : ""
  chat_sessions ||--o{ chat_messages : ""
  users |o--o{ bill_checks : ""
  facilities |o--o{ bill_checks : ""
  bill_checks ||--o{ bill_check_items : ""
  procedures |o--o{ bill_check_items : ""
  users |o--o{ audit_log : ""
  estimates ||--o| estimate_reviews : ""
  users |o--o{ estimate_reviews : ""
  facilities ||--o{ doctors : ""
  specialties ||--o{ doctors : ""
```

*Diagram: 19 tables in three groups; facilities and users are the hubs (data model · 19 tables, 3 groups)*

The catalog group is loaded once from /data CSVs; the other two groups are written by the app. Admins edit only service\_prices for their own facility, and every edit adds an audit\_log row.

### Normalization notes

- Specialties are a table, not a text column, so one specialty name (in English and Hindi) is stored once and joined to facilities and procedures.
- Prices are per facility × procedure in service\_prices; benchmark rates are per procedure in benchmark\_rates. Neither is copied into estimates: an estimate stores only its inputs and the computed range at that time.
- Money is BIGINT rupees (no decimals). Enums are VARCHAR with CHECK constraints so Flyway scripts stay simple.
- Deleting a user cascades to health\_profiles, plans and their children, estimates and their reviews, chat\_sessions and bill\_checks (the delete-my-data rule). audit\_log keeps the row but sets user\_id to NULL.

### Schema (V1\_\_schema.sql)

```sql
CREATE TABLE specialties (
  id BIGSERIAL PRIMARY KEY,
  code VARCHAR(40) UNIQUE NOT NULL,
  name_en VARCHAR(80) NOT NULL,
  name_hi VARCHAR(80) NOT NULL
);

CREATE TABLE facilities (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(200) NOT NULL,
  type VARCHAR(20) NOT NULL CHECK (type IN ('HOSPITAL','CLINIC','DIAGNOSTIC')),
  category VARCHAR(20) NOT NULL CHECK (category IN ('GOVT','TRUST','PRIVATE_STANDARD','PRIVATE_PREMIUM')),
  city VARCHAR(60) NOT NULL,
  address TEXT,
  lat DOUBLE PRECISION NOT NULL,
  lng DOUBLE PRECISION NOT NULL,
  pmjay_empanelled BOOLEAN NOT NULL DEFAULT FALSE,  -- synthetic, labelled in UI
  has_emergency BOOLEAN NOT NULL DEFAULT FALSE,
  rating NUMERIC(2,1),
  source VARCHAR(20) NOT NULL DEFAULT 'OSM'
);

CREATE TABLE facility_specialties (
  facility_id BIGINT REFERENCES facilities(id) ON DELETE CASCADE,
  specialty_id BIGINT REFERENCES specialties(id),
  PRIMARY KEY (facility_id, specialty_id)
);

CREATE TABLE procedures (
  id BIGSERIAL PRIMARY KEY,
  code VARCHAR(40) UNIQUE NOT NULL,
  name_en VARCHAR(120) NOT NULL,
  name_hi VARCHAR(120) NOT NULL,
  specialty_id BIGINT REFERENCES specialties(id),
  type VARCHAR(12) NOT NULL CHECK (type IN ('CONSULT','TEST','PROCEDURE')),
  typical_stay_days INT NOT NULL DEFAULT 0
);

CREATE TABLE benchmark_rates (
  id BIGSERIAL PRIMARY KEY,
  procedure_id BIGINT NOT NULL REFERENCES procedures(id),
  scheme VARCHAR(10) NOT NULL CHECK (scheme IN ('CGHS','PMJAY')),
  rate_inr BIGINT NOT NULL,
  source_name VARCHAR(120) NOT NULL,
  source_url TEXT,
  source_year INT,
  UNIQUE (procedure_id, scheme)
);

CREATE TABLE service_prices (
  id BIGSERIAL PRIMARY KEY,
  facility_id BIGINT NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
  procedure_id BIGINT NOT NULL REFERENCES procedures(id),
  room_category VARCHAR(12) NOT NULL DEFAULT 'NA' CHECK (room_category IN ('NA','GENERAL','SEMI_PRIVATE','PRIVATE')),
  price_low_inr BIGINT NOT NULL,
  price_high_inr BIGINT NOT NULL CHECK (price_high_inr >= price_low_inr),
  available BOOLEAN NOT NULL DEFAULT TRUE,
  synthetic BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (facility_id, procedure_id, room_category)
);

CREATE TABLE users (
  id BIGSERIAL PRIMARY KEY,
  email VARCHAR(160) UNIQUE NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role VARCHAR(10) NOT NULL CHECK (role IN ('PATIENT','ADMIN')),
  facility_id BIGINT REFERENCES facilities(id),  -- set for ADMIN only
  language VARCHAR(2) NOT NULL DEFAULT 'en',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE health_profiles (
  user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  age_band VARCHAR(10),
  home_city VARCHAR(60),
  has_pmjay_card BOOLEAN,
  conditions_note TEXT,  -- free text, optional
  consent_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE estimates (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  procedure_id BIGINT NOT NULL REFERENCES procedures(id),
  facility_id BIGINT REFERENCES facilities(id),
  city_tier SMALLINT NOT NULL,
  hospital_category VARCHAR(20) NOT NULL,
  room_category VARCHAR(12) NOT NULL,
  stay_days INT NOT NULL,
  low_inr BIGINT NOT NULL, mid_inr BIGINT NOT NULL, high_inr BIGINT NOT NULL,
  confidence VARCHAR(6) NOT NULL CHECK (confidence IN ('LOW','MEDIUM','HIGH')),
  method VARCHAR(12) NOT NULL CHECK (method IN ('ML','STATISTICAL')),
  true_cost_inr BIGINT,       -- null until the true-cost step
  true_cost_inputs JSONB,     -- travel mode, attendants, days, wage
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE plans (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  estimate_id BIGINT REFERENCES estimates(id) ON DELETE SET NULL,
  title VARCHAR(120) NOT NULL,
  budget_inr BIGINT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE plan_items (
  id BIGSERIAL PRIMARY KEY,
  plan_id BIGINT NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
  title VARCHAR(160) NOT NULL,
  due_date DATE,
  done BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE expenses (
  id BIGSERIAL PRIMARY KEY,
  plan_id BIGINT NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
  category VARCHAR(20) NOT NULL CHECK (category IN ('TREATMENT','MEDICINE','TEST','TRAVEL','STAY','OTHER')),
  amount_inr BIGINT NOT NULL,
  spent_on DATE NOT NULL,
  note VARCHAR(200)
);

CREATE TABLE reminders (
  id BIGSERIAL PRIMARY KEY,
  plan_id BIGINT NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
  title VARCHAR(160) NOT NULL,
  remind_at TIMESTAMPTZ NOT NULL,
  done BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE chat_sessions (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  language VARCHAR(2) NOT NULL DEFAULT 'en',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE chat_messages (
  id BIGSERIAL PRIMARY KEY,
  session_id BIGINT NOT NULL REFERENCES chat_sessions(id) ON DELETE CASCADE,
  sender VARCHAR(10) NOT NULL CHECK (sender IN ('USER','ASSISTANT')),
  content TEXT NOT NULL,  -- stored after name/phone stripping
  emergency BOOLEAN NOT NULL DEFAULT FALSE,
  specialty_codes VARCHAR(200),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE bill_checks (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  facility_id BIGINT REFERENCES facilities(id),
  hospital_category VARCHAR(20) NOT NULL,
  total_billed_inr BIGINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE bill_check_items (
  id BIGSERIAL PRIMARY KEY,
  bill_check_id BIGINT NOT NULL REFERENCES bill_checks(id) ON DELETE CASCADE,
  line_text VARCHAR(300) NOT NULL,
  amount_inr BIGINT NOT NULL,
  procedure_id BIGINT REFERENCES procedures(id),  -- null = UNKNOWN
  benchmark_low_inr BIGINT, benchmark_high_inr BIGINT,
  status VARCHAR(10) NOT NULL CHECK (status IN ('FAIR','HIGH','VERY_HIGH','UNKNOWN'))
);

CREATE TABLE audit_log (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
  action VARCHAR(10) NOT NULL CHECK (action IN ('CREATE','UPDATE','DELETE')),
  entity VARCHAR(40) NOT NULL,
  entity_id BIGINT NOT NULL,
  payload JSONB NOT NULL,
  prev_hash CHAR(64) NOT NULL,
  hash CHAR(64) NOT NULL UNIQUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE estimate_reviews (
  id BIGSERIAL PRIMARY KEY,
  estimate_id BIGINT NOT NULL UNIQUE REFERENCES estimates(id) ON DELETE CASCADE,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  actual_total_inr BIGINT CHECK (actual_total_inr > 0),
  rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
  within_range BOOLEAN,
  error_pct NUMERIC(6,2),
  comment VARCHAR(300),
  synthetic BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_service_prices_proc ON service_prices (procedure_id, facility_id);
CREATE INDEX idx_facilities_city ON facilities (city);
CREATE INDEX idx_estimates_user ON estimates (user_id);
CREATE INDEX idx_messages_session ON chat_messages (session_id);
```

## UI wireframes and screen specs

Mobile-first, one column, large tap targets, the 108 button always one tap away. These are layout sketches; Shariba’s design system (colours, Inter, spacing) is applied on top.

*Diagram: Four core screens; every cost shows a range, confidence and source (low-fidelity wireframes · 4 of 11 screens)*

The estimate screen is the one judges should remember: a range instead of a single price, a confidence level, the source, then what the family will really spend.

### Screen specs

| Screen | Route | Must show | Empty / loading / error | Owner |
| --- | --- | --- | --- | --- |
| Home | / | Search box, 4 tiles, next reminder, 108 bar, EN/हि toggle | No plan yet: hide reminder card | Muneeba |
| Assistant | /assistant | Chat bubbles, specialty chips, voice button, “not a diagnosis” line | Typing dots; LLM down: keyword answer + note | Muneeba |
| Emergency | overlay on any screen | 108 call button, 3 nearest facilities with emergency, directions | No location: ask city, still show 108 | Muneeba |
| Discover | /discover | Map + list, filters (specialty, distance, category, PM-JAY) | Skeleton list; no results: widen distance | Mubashshira |
| Facility detail | /facility/:id | Specialties, services with price ranges, PM-JAY flag, “synthetic” label | Missing prices: “not listed” | Mubashshira |
| Compare | /compare | 2–3 facilities side by side, preference sliders, rank + one-line reason | Fewer than 2 picked: prompt to add | Mubashshira |
| Estimate + true cost | /estimate | Inputs, range, confidence, sources, itemised lines, true-cost form, PM-JAY out-of-pocket, track record line | Model fallback: “statistical estimate” tag | Muneeba |
| Bill check | /bill-check | Upload, editable OCR lines, status per line, questions to ask | OCR unreadable: type lines by hand | Shariba |
| Plans | /plans, /plans/:id | Budget vs spent bar, steps, expenses, reminders, “How did our estimate do?” review card | No plans: “start from an estimate” | Muneeba |
| Profile | /profile | Consent toggle, home city, PM-JAY card yes/no, delete my data | Delete asks once to confirm | Muneeba |
| Admin: services | /admin/services | Facility profile, price table with edit, availability toggles, audit trail | Save error: keep form, show message | Shariba |

### Shared rules

- Every money value uses one `<Money>` component (₹, Indian grouping, “L” for lakh on small screens).
- Every estimate uses one `<CostRange>` component that always renders range + confidence + source + “Indicative estimate”; no screen prints a single bare price.
- Hindi strings can be 30% longer: no fixed-width buttons.
- Admin portal is desktop-first but must work at 360 px.

## Security, privacy and responsible AI

The app holds health-related data, so privacy and AI safety are built in from the first commit, not added at the end. Judges are told to look for this explicitly.

### Security

| Area | Control |
| --- | --- |
| Authentication | Email + password (BCrypt), JWT access token 1 h; roles PATIENT and ADMIN |
| Authorization | Admin endpoints under /api/v1/admin/\*\* need ADMIN; patients only read/write their own plans, expenses and profile |
| Secrets | GROQ\_API\_KEY, DB URL and JWT secret only in environment variables; never in Git or the frontend |
| Transport | HTTPS on Vercel and Render; CORS allows only the frontend origin |
| Input | Bean Validation on every request body; file uploads limited to 5 MB images/PDF; OCR runs in the browser so raw bills never reach the server |
| Abuse | Rate limit chat to 20 requests/min per user (Bucket4j or a simple in-memory counter) |
| Audit | Every admin price change written to an append-only audit table with a SHA-256 hash of the previous row (tamper-evident) |

### Privacy (DPDP Act aligned)

- Health profile is optional and created only after an explicit consent checkbox; consent time is stored.
- “Delete my data” removes profile, plans, expenses and chat history.
- Chat messages sent to the LLM carry no name, phone or email; the backend strips them.
- All demo data is synthetic and labelled so in the UI footer.

### Responsible AI

- The assistant suggests a specialty, never a diagnosis; a system prompt and a post-check both enforce it.
- Red-flag symptoms are detected by a keyword + LLM check BEFORE the normal answer; emergency card wins.
- Every cost shows a range, confidence and source; no single “exact” price.
- The ranking explains itself in plain words (“40% cheaper, accepts PM-JAY, 12 km closer”).
- The LLM never grades or decides cost numbers; numbers come from data and the ML model, the LLM only explains.
- Known limits are shown: synthetic prices, partial coverage of facilities, model error range.

## Architecture validation

The design has six likely failure points; each has a fix that is cheap enough to build before the deadline. The biggest demo risk is free-tier cold starts, not load.

| Bottleneck or risk | Why it hurts | Fix | Owner |
| --- | --- | --- | --- |
| Render free tier sleeps after \~15 min idle | First request takes 30–60 s; the demo looks broken | Ping /health every 10 min before and during judging; record the video against a warm server; keep a local backup run | Ilma |
| LLM latency and rate limits | Chat replies can take 2–5 s or fail at peak | Stream replies; cache answers for repeated demo questions; fall back to a rule-based specialty map when Groq errors | Ilma |
| Cost model table late or missing | No ML ranges if Fatima’s exams come first | Fatima delivers about Mon 6 PM (free from 4 PM); the loader is built and tested on a dummy CSV first; until then, and if it never arrives, the SQL percentile fallback runs, labelled STATISTICAL. Backend caches estimates by (procedure, city, category, room) for 24 h; fallback = CGHS/PM-JAY median ± 25% labelled LOW confidence | Fatima, Ilma |
| OCR quality on phone photos | Wrong numbers mean wrong overcharge flags | Use clean synthetic bills for the demo; let the user edit extracted lines before checking; flag only when ± confidence is clear | Shariba |
| Overpass (OpenStreetMap) API limits | Live map queries can be slow or refused | Pre-download facilities for Bhopal, Vidisha, Sehore once into /data/facilities.csv; serve from our DB | Zuha |
| Synthetic price data credibility | Judges may ask “are these real prices?” | Anchor synthetic prices to CGHS/PM-JAY rates with documented multipliers per hospital category; show the source and the label “synthetic” | Zuha |

### Integration risks inside the team

- Five people, one day: the API contract is frozen at kickoff; changes go through Ilma only.
- Frontend never waits for backend: every screen ships first against mock JSON in /frontend/src/mocks.
- Merge conflicts: one owner per folder; shared files (routes, i18n keys) edited only by Muneeba and Ilma.
- Feature freeze Monday 18:00; after that only fixes.

## Load test plan

The prototype targets 50 concurrent users with p95 under 800 ms for data endpoints; chat and estimates are allowed to be slower because they call the LLM or the ML model. Run the test once on Monday afternoon after deployment, and put the result table in the final presentation under “Scalability”.

### Targets

| Endpoint group | Example | Target p95 | Target error rate |
| --- | --- | --- | --- |
| Discovery | GET /api/v1/facilities?specialty=ortho&lat=&lng=&radiusKm=25 | < 500 ms | < 1% |
| Comparison | GET /api/v1/compare?facilityIds=1,2,3&procedure=knee-replacement | < 800 ms | < 1% |
| Cost estimate | POST /api/v1/estimates | < 1.5 s (cached < 300 ms) | < 1% |
| Bill check | POST /api/v1/bill-checks | < 2 s | < 2% |
| Chat | POST /api/v1/chat | < 5 s to full reply | < 5% (fallback answers count as success) |

### How to run it (k6, 20 minutes)

1. Install k6 and write one script with three scenarios: discovery, estimate, chat.
2. Ramp 0 → 50 virtual users over 2 minutes, hold 5 minutes, ramp down 1 minute.
3. Run against the deployed backend after warming it with /health.
4. Record p50, p95, error rate and requests/second per scenario; screenshot the k6 summary.
5. Repeat once with the estimate cache on, to show the cache effect.

### Scaling story for judges

- Stateless Spring Boot → add instances behind a load balancer.
- PostgreSQL indexes on (specialty, city), and a PostGIS or bounding-box query for distance.
- Estimate cache (Redis in production) absorbs repeated queries.
- LLM calls are the cost and latency driver: cached common answers and a smaller model for routing.

## Monthly cloud cost estimate

The hackathon prototype runs for ₹0 a month on free tiers. A small production pilot (one district, about 10,000 monthly users) would cost roughly ₹5,500–9,000 a month, most of it LLM calls and an always-on server. Figures are approximate, from memory of typical published plans, and must be checked against current pricing before quoting them in the presentation.

| Component | Prototype (now) | Pilot, \~10k users/month (approximate) |
| --- | --- | --- |
| Frontend hosting | Vercel free | Vercel Pro, \~$20 |
| Backend (Spring Boot) | Render free (sleeps) | Render small always-on instance, \~$7–25 |
| Database (PostgreSQL) | Neon free | Neon paid tier, \~$19 |
| LLM (chat, bill structuring, summaries) | Groq free tier | Usage-based, \~$20–40 at \~30k short chats |
| Maps | OpenStreetMap tiles + our cached facilities | Same, or a paid tile provider if traffic grows |
| OCR | Tesseract.js in the browser, free | Same (runs on the user’s phone) |
| Total | ₹0 | \~$65–105 ≈ ₹5,500–9,000 |

Cost levers: cache common chat answers, use a smaller LLM for routing, keep OCR on the device, and use OpenStreetMap instead of a paid maps API.

## Frontend AI build prompt

Muneeba, Mubashshira and Shariba paste the AI context above, then this prompt, then the line for their own screens. It produces the shell, routes, mocks and design system so all three build in one consistent app.

```markdown
Build the frontend for Parakh inside /frontend.

Setup
- React 18 + Vite + TypeScript, Tailwind CSS, React Router v6, TanStack Query, i18next (en, hi with a toggle in the header), vite-plugin-pwa (installable, offline shell), Leaflet + react-leaflet with OpenStreetMap tiles, Tesseract.js.
- Folder layout: src/app (router, providers), src/pages/patient, src/pages/admin, src/components, src/features/<feature>, src/api (typed fetch client, base URL from VITE_API_URL), src/mocks (JSON per endpoint, switch with VITE_USE_MOCKS=true), src/i18n/en.json + hi.json.
- Design system: primary #0F766E (teal), accent #F59E0B (amber) for warnings/overcharges, danger #DC2626 for emergency only, neutral slate greys; Inter font; 8 px spacing grid; rounded-xl cards; large tap targets (min 44 px) for low-literacy, mobile-first users.
- Every money value uses one <Money> component: INR format (₹1,60,000), and every estimate uses <EstimateRange low mid high confidence sources> with the label "Indicative estimate".
- Global <EmergencyBanner> that can be triggered from anywhere: "Call 108" button + nearest emergency facility.

Patient routes
/                 Home: search bar "Describe your problem" + 4 tiles (Ask, Find care, Estimate cost, Check a bill)
/assistant        Chat with the AI assistant, Hindi/English, mic button (Web Speech API, optional), specialty chips that link to /discover
/discover         Map + list of facilities, filters: specialty, distance, cost band, PM-JAY accepted, type (hospital, clinic, lab)
/facility/:id     Facility detail: services, price ranges, PM-JAY, distance, "Add to compare"
/compare          Up to 3 facilities side by side, ranked, each with a "Why this" line
/estimate         Procedure picker + city + hospital category + room type → range, confidence, itemized lines, sources; "Add true cost" panel (home town, attendants, days, daily wage)
/bill-check       Upload image/PDF → Tesseract.js extracts text → editable line items → send to API → table with Fair / High / Very high per line and benchmark range
/plans, /plans/:id Treatment plans: budget vs spent, steps (consult, test, procedure, follow-up), expenses, reminders
/profile          Consent checkbox, basic health profile, "Delete my data"
/login, /register

Admin routes (role ADMIN)
/admin            Dashboard: my facility, number of services, last price update
/admin/services   Table of services with price min/max, room category, PM-JAY package code; add/edit/delete
/admin/facility   Facility details, specialties, availability flags

States: every page has loading, empty and error states. No hard-coded strings: all text through i18n keys.
Start with mocks; all API calls go through src/api with types that match the API contract in /docs.
```

Then add one line for your own part:

- Muneeba: “Build /, /assistant, /estimate (with true cost), /plans and /profile.”
- Mubashshira: “Build /discover, /facility/:id, /compare (Doctors toggle and Treatment/Budget filters included).”
- Shariba: “Build /bill-check end to end, the design system components, the en/hi translation files and all /admin routes.”

## Backend and ML AI build prompts

Ilma uses the backend prompt; Zuha uses the data prompt; Fatima uses the cost model prompt. Both start with the AI context block. The API contract (next document) will pin exact request and response shapes; these prompts set up everything around it.

### Backend (Ilma)

```markdown
Build the backend for Parakh inside /backend.

- Java 21, Spring Boot 3, Maven. Modules as packages: auth, facility, catalog (procedures, benchmark rates), estimate, ml (loads Fatima's cost_quantiles.csv), compare, billcheck, assistant, plan, admin, audit, common.
- Spring Data JPA + PostgreSQL 16 + Flyway (V1__schema.sql from the data model; V2__seed.sql loads /data CSVs).
- Spring Security with JWT; roles PATIENT, ADMIN; BCrypt passwords; CORS for VITE origin only.
- Spring AI: spring-ai-openai starter with spring.ai.openai.base-url=https://api.groq.com/openai and api-key ${GROQ_API_KEY}; model name in application.yml. Use ChatClient with .entity(...) for typed output (bill line mapping, red-flag yes/no, specialties); temperature 0 for mapping and checks. Put every LLM call behind one LlmService so the keyword fallback lives in one place.
- springdoc-openapi at /swagger-ui.html; global @ControllerAdvice returning { error: { code, message } }.
- Estimate service: calls CostModelService.predict(procedureCode, cityTier, hospitalCategory, roomCategory, lengthOfStayDays): a lookup in /data/cost_quantiles.csv loaded at startup (method ML); if the file or row is missing, Postgres percentile_cont(0.1/0.5/0.9) over service_prices (method STATISTICAL); GET /model/metrics serves /data/metrics.json; caches results 24 h (Caffeine); on failure falls back to benchmark median ± 25% with confidence LOW. Adds itemized lines (procedure, implant/consumables, room × days, diagnostics, medicines, follow-ups) and sources[].
- True cost service: travel = distance km × per-km rate by mode (bus/train/car) × 2 × trips; attendant stay = days × lodging + food per attendant; lost wages = days × daily wage (user input or state default); returns each line with its formula text.
- Compare service (built by Mubashshira): score = weighted sum of normalized cost (lower better), distance, specialty match, PM-JAY acceptance, facility rating; weights from user preference sliders; returns rank + a one-line reason built from the top two factors.
- Bill check service: input = extracted line items (text, amount); Spring AI ChatClient (Groq) maps each line to a procedure/test code from our catalog (structured output into a Java record, temperature 0); compare amount to benchmark range (CGHS/PM-JAY, adjusted by hospital category); status FAIR (≤ high), HIGH (≤ 1.5× high), VERY_HIGH (> 1.5× high), UNKNOWN (no match). Never call an item "fraud"; say "higher than benchmark, ask the hospital".
- Assistant service: (1) red-flag check (keyword list in en + hi, then LLM yes/no) → EMERGENCY response with 108 and nearest emergency facilities; (2) otherwise LLM with system prompt: suggest 1–2 specialties, general guidance, never diagnose, answer in the user's language, end with "Please consult a qualified doctor"; (3) return { reply, specialties[], emergency:false }. Strip names/phones/emails before sending to Groq. Fallback: keyword → specialty map when Groq fails.
- Plans (built by Zuha): CRUD for plans, plan items, expenses, reminders (reminders returned by GET /reminders/upcoming; frontend shows them).
- Admin services + audit (built by Zuha): every admin price create/update/delete writes a row with prev_hash and hash = SHA-256(prev_hash + row JSON).
- /health endpoint for warm-up pings. Dockerfile for Render. application.yml reads env vars only.
```

### Data (Zuha) and cost model (Fatima)

```markdown
Build /data for Parakh. No AI or ML needed: this is data work. Use the procedure and specialty codes from the Shared codes section exactly.

CSV files in /data, UTF-8, with a README listing every source and assumption.
- facilities.csv (tonight): hospitals, clinics and diagnostic centres for Bhopal, Vidisha and Sehore. Get them from overpass-turbo.eu (no code: run a query for amenity=hospital, amenity=clinic, healthcare=* in each city, then Export → CSV or GeoJSON). Columns: id, name, type, lat, lng, address, city, specialties (best effort), category (assign GOVT, TRUST, PRIVATE_STANDARD, PRIVATE_PREMIUM), pmjayEmpanelled (synthetic, labelled), hasEmergency, source=OSM.
- procedures.csv (tonight): the 32 procedures from Shared codes with code, name_en, name_hi, specialty, type, typical stay.
- benchmark_rates.csv (by Mon 9 AM, most important): per procedure, the CGHS rate and/or PM-JAY package rate with source name, year and URL. Use only official CGHS and NHA (PM-JAY) documents; write "not found" rather than guessing.
- service_prices.csv (by Mon 9 AM): for each facility × relevant procedure, price = benchmark × category multiplier × city-tier factor × random noise (about ±15%) + room add-on. Build it in Google Sheets with formulas (RAND for noise) or a small Java main class. Write the multipliers in the README. About 3,000–5,000 rows.

Also yours: the backend for plans, plan items, expenses and reminders (see the backend prompt and API contract), by Mon 3 PM, and 2–3 sourced facts about out-of-pocket health spending in India for the deck.
```

**Fatima’s cost model (time box 2 hours, Mon 21 Dec, 4–6 PM; she is free from 4 PM).** If it’s late, the app ships with the SQL fallback and nothing breaks; if it’s in, every estimate is labelled ML and the AI/ML slide gets real metrics.

```markdown
Build /ml/cost_model.ipynb for Parakh. Python 3.11, pandas, scikit-learn, matplotlib. Offline only: the app never runs Python; it reads the CSV you export.

Input: /data/service_prices.csv and /data/procedures.csv (Zuha pushes them by Mon 9 AM; don't edit them).

1. Load the data; show row counts per procedure and hospital category; one box plot of price by hospital category for knee replacement, MRI knee and normal delivery.
2. Features: procedure code, specialty, city tier, hospital category, room category, length of stay. One-hot encode the categories. 80/20 split, random_state=42.
3. Train three GradientBoostingRegressor(loss='quantile') models at alpha 0.1, 0.5 and 0.9 (n_estimators=200, learning_rate=0.05, max_depth=4).
4. On the test set report MAE of the median model and interval coverage (% of test prices inside [q10, q90]).
5. Charts: predicted vs actual (median); feature importance (median). Save as PNG in /ml/charts.
6. Export /data/cost_quantiles.csv: one row for every procedure × hospital category × city tier (1, 2, 3) × room category, with the procedure's typical stay. Columns: procedureCode, hospitalCategory, cityTier, roomCategory, low, mid, high (integer rupees, sorted so low ≤ mid ≤ high).
7. Export /data/metrics.json: { "modelVersion": "sklearn-gbr-<date>", "trainingRows": n, "maeMedian": x, "intervalCoverage": y }.

Deliver: notebook with outputs saved, the two CSV/JSON files, the charts, and one plain-English paragraph of findings for the slide. Push to branch feat/fatima-ml or send the files to Ilma.
```

## Name options

Recommended: **Nabz** (pulse) for the brand, or **Hisaab** if the team wants the name to say “cost”. Search each name on the Play Store, Google and ipindia.gov.in before deciding; none has been checked.

| Name | Meaning | Tagline idea | Why it works |
| --- | --- | --- | --- |
| Nabz | Pulse (Hindi/Urdu) | Feel the cost before you feel the bill | Short, warm, medical, easy to say in Hindi and English |
| Hisaab | The full account | The whole cost of care, upfront | Says exactly what is unique: the true total |
| Raah | The way, the path | Your way to the right care | Navigation feel, simple word every family knows |
| SahiDaam | The right price | Fair treatment, fair price | Puts the bill check front and centre |
| Upchaar Path | Treatment path | Plan your treatment, not just your visit | Clear for older users, journey-planning feel |
| Chikitsa+ | Medical care, plus | Care that adds up | Formal, sounds credible to judges |

Avoid names close to government apps (Aarogya Setu, eSanjeevani, ABHA) so judges do not think it is an official app.

## API contract (v1)

The frontend and backend build against this from the first hour. Every example response below becomes a mock file in /frontend/src/mocks, so Muneeba, Mubashshira and Shariba can build screens before Ilma’s endpoints are live. If something must change, change it here first and post in the group.

### Rules for every endpoint

- Base URL: `{API_URL}/api/v1`. JSON in and out, camelCase, UTF-8.
- Auth: `Authorization: Bearer <jwt>`. Public endpoints are marked **public**; everything else needs a login. `/admin/**` needs role ADMIN.
- Money: integer rupees (`85000`, not `"85,000"` or `850.00`). Dates: ISO-8601 (`2026-12-24`, `2026-12-24T10:00:00+05:30`).
- Language: send `Accept-Language: hi` or `en`; text fields come back in that language where we have it.
- Lists: `?page=0&size=20` and the response `{ "items": [...], "page": 0, "size": 20, "total": 134 }`.
- Every cost object has the same shape: `{ low, mid, high, confidence, method, sources[], label }` where `label` is always “Indicative estimate” (or its Hindi text).
- Errors: HTTP status plus `{ "error": { "code": "VALIDATION_ERROR", "message": "stayDays must be 0 or more", "field": "stayDays" } }`.

| HTTP | code | When |
| --- | --- | --- |
| 400 | VALIDATION\_ERROR | Missing or bad field (`field` says which) |
| 401 | UNAUTHORIZED | No token, bad token, expired token |
| 403 | FORBIDDEN | Patient calling /admin, admin editing another facility |
| 404 | NOT\_FOUND | Unknown id or procedure code |
| 409 | CONSENT\_REQUIRED | Saving a health profile without consent |
| 409 | EMAIL\_TAKEN | Register with an existing email |
| 429 | RATE\_LIMITED | More than 30 assistant messages a minute |
| 500 | INTERNAL | Anything else; message is safe to show |

The LLM or cost model failing is not an error: the response still comes back 200 with the fallback answer and `"fallback": true`.

### Endpoint list

| Method | Path | Auth | Used by | Owner |
| --- | --- | --- | --- | --- |
| POST | /auth/register | public | Login screen | Ilma |
| POST | /auth/login | public | Login screen | Ilma |
| GET | /me | user | App shell | Ilma |
| DELETE | /me | user | Profile: delete my data | Ilma |
| GET / PUT / DELETE | /me/profile | user | Profile | Ilma |
| GET | /specialties | public | Filters, chips | Ilma |
| GET | /procedures?specialty=&q= | public | Estimate picker | Ilma |
| GET | /facilities?lat=&lng=&radiusKm=&specialty=&category=&pmjay=&emergency= | public | Discover map + list | Ilma |
| GET | /facilities/{id} | public | Facility detail | Ilma |
| GET | /facilities/{id}/services | public | Facility detail | Ilma |
| POST | /assistant/messages | public\* | Assistant | Ilma |
| POST | /estimates | public\* | Estimate | Ilma |
| POST | /estimates/{id}/true-cost | public\* | Estimate: true cost | Ilma |
| GET | /doctors?specialty=&facilityId=&lat=&lng= | public | Discover (Doctors tab), facility detail | Zuha |
| POST | /plans/from-estimate/{estimateId} | user | Estimate: “Make my plan” | Ilma |
| GET | /home/recommendations | user | Home: For you | Ilma |
| POST | /reports/summarize (stretch) | public | Report summary screen | Ilma |
| POST | /estimates/{id}/review | user | Plan detail: review card | Zuha |
| GET | /estimates/track-record?procedureCode= | public | Estimate: track record line | Zuha |
| POST | /compare | public | Compare | Mubashshira |
| POST | /bill-checks | public\* | Bill check | Ilma |
| GET | /bill-checks/{id} | user | Saved bill report | Ilma |
| GET / POST | /plans | user | Plans | Zuha |
| GET / PATCH / DELETE | /plans/{id} | user | Plan detail | Zuha |
| POST / PATCH / DELETE | /plans/{id}/items\[/{itemId}\] | user | Plan steps | Zuha |
| POST / DELETE | /plans/{id}/expenses\[/{expenseId}\] | user | Expense tracker | Zuha |
| POST / PATCH / DELETE | /plans/{id}/reminders\[/{reminderId}\] | user | Reminders | Zuha |
| GET | /reminders/upcoming | user | Home card | Zuha |
| GET / PUT | /admin/facility | admin | Admin: profile | Zuha |
| GET / POST | /admin/services | admin | Admin: price table | Zuha |
| PUT / DELETE | /admin/services/{id} | admin | Admin: edit price | Zuha |
| GET | /admin/audit?verify=true | admin | Admin: audit trail | Zuha |
| GET | /model/metrics | public | Presentation slide | Fatima, Ilma |
| GET | /health | public | Warm-up ping | Ilma |

\* public, but saved to the user’s history when a token is sent.

### Auth

`POST /auth/register` and `POST /auth/login`

```json
// request
{ "email": "ramesh@example.com", "password": "min8chars", "language": "hi" }
// response 200
{ "token": "eyJ...", "expiresIn": 86400,
  "user": { "id": 12, "email": "ramesh@example.com", "role": "PATIENT", "language": "hi", "facilityId": null } }
```

Register takes `language` only; admins are seeded, not registered. Demo accounts: patient `patient@demo.local`, admin `admin@demo.local` (passwords in the team chat, not here).

`PUT /me/profile`

```json
// request
{ "consent": true, "ageBand": "40-59", "homeCity": "Vidisha", "hasPmjayCard": true, "conditionsNote": "" }
// response 200: same fields + "consentAt": "2026-12-21T11:02:00+05:30"
```

`consent: false` or missing → 409 CONSENT\_REQUIRED. `DELETE /me` removes the user and everything linked to them, then returns 204.

### Facilities

`GET /facilities?lat=23.52&lng=77.81&radiusKm=60&specialty=ORTHO&pmjay=true`

```json
{ "items": [
  { "id": 41, "name": "District Hospital Vidisha", "type": "HOSPITAL", "category": "GOVT",
    "city": "Vidisha", "lat": 23.525, "lng": 77.808, "distanceKm": 1.2,
    "specialties": ["ORTHO", "GENMED"], "pmjayEmpanelled": true, "pmjaySynthetic": true,
    "hasEmergency": true, "rating": 3.6, "source": "OSM" } ],
  "page": 0, "size": 20, "total": 9 }
```

Sorted by distance. `GET /facilities/{id}` returns one item plus `address` and `phone` (nullable). `GET /facilities/{id}/services` returns `[{ "procedureCode": "MRI_KNEE", "name": "MRI knee", "roomCategory": "NA", "priceLow": 6500, "priceHigh": 8000, "available": true, "synthetic": true }]`.

### Assistant

`POST /assistant/messages`

```json
// request
{ "sessionId": null, "message": "घुटने में 2 महीने से दर्द है", "language": "hi", "lat": 23.52, "lng": 77.81 }
// response 200, normal
{ "sessionId": 88, "emergency": false, "fallback": false,
  "reply": "...हड्डी रोग विशेषज्ञ (Orthopedics) से मिलें। यह निदान नहीं है...",
  "specialties": [{ "code": "ORTHO", "name": "हड्डी रोग (Orthopedics)" }],
  "suggestedActions": ["FIND_FACILITIES", "ESTIMATE_COST"] }
// response 200, red flag
{ "sessionId": 88, "emergency": true, "fallback": false,
  "reply": "This may be an emergency. Call 108 now.", "callNumber": "108",
  "nearestEmergency": [{ "id": 41, "name": "District Hospital Vidisha", "distanceKm": 1.2, "lat": 23.525, "lng": 77.808 }] }
```

When `emergency` is true the frontend shows the emergency overlay and nothing else. `message` max 1,000 characters.

### Estimates and true cost

`POST /estimates`

```json
// request
{ "procedureCode": "KNEE_REPLACEMENT", "city": "Bhopal", "facilityId": null,
  "hospitalCategory": "PRIVATE_STANDARD", "roomCategory": "SEMI_PRIVATE", "stayDays": 5 }
// response 200
{ "id": 301, "procedure": { "code": "KNEE_REPLACEMENT", "name": "Knee replacement" },
  "cost": { "low": 160000, "mid": 200000, "high": 240000, "confidence": "MEDIUM", "method": "ML",
            "label": "Indicative estimate",
            "sources": [ { "name": "CGHS rates", "year": 2024, "url": "..." },
                         { "name": "PM-JAY HBP package", "year": 2024, "url": "..." },
                         { "name": "Synthetic hospital prices", "year": 2026, "url": null } ] },
  "items": [ { "name": "Surgery + implant", "low": 120000, "high": 175000 },
             { "name": "Room, 5 days", "low": 15000, "high": 25000 },
             { "name": "Tests", "low": 8000, "high": 12000 },
             { "name": "Medicines", "low": 10000, "high": 18000 },
             { "name": "Follow-up visits", "low": 7000, "high": 10000 } ],
  "fallback": false }
```

`facilityId` set → the range uses that facility’s own price rows. `stayDays` missing → the procedure’s typical stay.

`POST /estimates/{id}/true-cost`

```json
// request
{ "homeCity": "Vidisha", "travelMode": "BUS", "trips": 3, "attendants": 1,
  "stayDays": 5, "dailyWage": 450, "hasPmjayCard": true }
// response 200
{ "treatmentMid": 200000,
  "lines": [ { "name": "Travel", "amount": 3600, "formula": "60 km × ₹10/km × 2 × 3 trips × 2 people" },
             { "name": "Attendant stay and food", "amount": 6000, "formula": "5 days × ₹1,200" },
             { "name": "Lost wages", "amount": 4500, "formula": "(5 + 5) days × ₹450" } ],
  "trueTotal": 214100,
  "pmjay": { "eligible": true, "coveredUpTo": 80000, "outOfPocketLow": 24000, "outOfPocketHigh": 40000,
             "note": "Only at PM-JAY empanelled hospitals; check with the Ayushman Mitra." } }
```

`travelMode`: BUS, TRAIN, CAR, BIKE. Every line returns its `formula` so the screen can show how it was worked out.

### Compare

`POST /compare`

```json
// request
{ "facilityIds": [41, 57, 63], "procedureCode": "KNEE_REPLACEMENT", "lat": 23.52, "lng": 77.81,
  "weights": { "cost": 0.4, "distance": 0.2, "specialty": 0.15, "pmjay": 0.15, "rating": 0.1 } }
// response 200
{ "results": [
  { "rank": 1, "facilityId": 41, "name": "District Hospital Vidisha", "score": 0.82,
    "cost": { "low": 60000, "mid": 75000, "high": 90000, "confidence": "HIGH", "method": "ML", "label": "Indicative estimate", "sources": [ ] },
    "distanceKm": 1.2, "pmjayEmpanelled": true, "rating": 3.6,
    "reason": "Lowest cost and accepts PM-JAY" } ] }
```

2 to 3 facility ids. Weights must add up to 1 (± 0.01), else 400.

### Bill check

`POST /bill-checks` (OCR already done in the browser)

```json
// request
{ "facilityId": 57, "hospitalCategory": "PRIVATE_STANDARD",
  "items": [ { "text": "Room charges 3 days", "amount": 6000 },
             { "text": "MRI knee", "amount": 9500 },
             { "text": "Consumables", "amount": 14000 },
             { "text": "Pharmacy", "amount": 3200 } ] }
// response 200
{ "id": 19, "totalBilled": 32700, "fallback": false,
  "items": [
    { "text": "MRI knee", "amount": 9500, "matchedCode": "MRI_KNEE", "matchedName": "MRI knee",
      "benchmarkLow": 5500, "benchmarkHigh": 7500, "status": "HIGH",
      "question": "Why is the MRI ₹2,000 above the usual range?" },
    { "text": "Pharmacy", "amount": 3200, "matchedCode": null, "matchedName": null,
      "benchmarkLow": null, "benchmarkHigh": null, "status": "UNKNOWN",
      "question": "Ask for an itemised pharmacy bill." } ],
  "summary": { "fair": 1, "high": 1, "veryHigh": 1, "unknown": 1, "possibleExtra": 9000 } }
```

Status rules: FAIR ≤ benchmarkHigh, HIGH ≤ 1.5 × benchmarkHigh, VERY\_HIGH above that, UNKNOWN when no match. Max 60 lines. Wording never says “fraud” or “overcharge”; it says “higher than usual, ask the hospital”.

### Plans, expenses, reminders

`POST /plans` `{ "title": "Papa's knee surgery", "estimateId": 301, "budget": 214100 }` → 201 with the plan.

`GET /plans/{id}`

```json
{ "id": 7, "title": "Papa's knee surgery", "budget": 214100, "spent": 18500,
  "estimateId": 301,
  "items": [ { "id": 1, "title": "Orthopedic consultation", "dueDate": "2026-12-23", "done": true } ],
  "expenses": [ { "id": 3, "category": "TEST", "amount": 9500, "spentOn": "2026-12-24", "note": "MRI" } ],
  "reminders": [ { "id": 2, "title": "Fasting before surgery", "remindAt": "2026-12-27T22:00:00+05:30", "done": false } ] }
```

Expense `category`: TREATMENT, MEDICINE, TEST, TRAVEL, STAY, OTHER. `GET /reminders/upcoming` returns the next 5 undone reminders across all plans.

### Admin

`POST /admin/services` and `PUT /admin/services/{id}` (only for the admin’s own facility)

```json
// request
{ "procedureCode": "MRI_KNEE", "roomCategory": "NA", "priceLow": 6000, "priceHigh": 7500, "available": true }
// response 200: the saved row + "updatedAt"
```

`priceHigh` < `priceLow` → 400. Every create, update or delete writes an audit row and clears the estimate cache for that facility.

`GET /admin/audit?verify=true`

```json
{ "chainValid": true, "items": [ { "id": 55, "action": "UPDATE", "entity": "service_price", "entityId": 912,
  "by": "admin@demo.local", "at": "2026-12-21T15:40:00+05:30", "hash": "9f2c…", "prevHash": "41ab…" } ] }
```

### Model and health

`GET /model/metrics` → `{ "modelVersion": "sklearn-gbr-2026-12-21", "method": "ML", "trainingRows": 4120, "maeMedian": 6300, "intervalCoverage": 0.81 }`

`GET /health` → `{ "status": "UP", "db": "UP", "model": "ML", "llm": "UP" }`. Ping it from the frontend on first load so Render wakes up before the user needs it.

### Working agreement

- Ilma publishes the real OpenAPI file at /swagger-ui.html by Monday 10 AM; until then this section is the contract.
- A field can be added without asking. Renaming or removing one needs a message in the group first.
- Frontend switches from mocks to the real API with one env var: `VITE_USE_MOCKS=false`.

## Shared codes

The API, the database seed, the ML model and the frontend all use these exact codes. Nobody invents a new code without adding it here first.

### Specialty codes

| Code | English | Hindi |
| --- | --- | --- |
| GENMED | General medicine | सामान्य चिकित्सा |
| ORTHO | Orthopedics | हड्डी रोग |
| CARDIO | Cardiology | हृदय रोग |
| OBGYN | Obstetrics and gynecology | स्त्री एवं प्रसूति रोग |
| PEDS | Pediatrics | बाल रोग |
| ENT | Ear, nose and throat | नाक, कान, गला |
| OPHTH | Ophthalmology | नेत्र रोग |
| DERM | Dermatology | त्वचा रोग |
| NEURO | Neurology | तंत्रिका रोग |
| NEPHRO | Nephrology | गुर्दा रोग |
| GENSURG | General surgery | सामान्य सर्जरी |
| PSYCH | Psychiatry | मानसिक स्वास्थ्य |
| DIAG | Diagnostics (lab and imaging) | जाँच केंद्र |
| EMERG | Emergency | आपातकालीन |

### Procedure codes (32)

| Code | Name | Specialty | Type | Typical stay (days) |
| --- | --- | --- | --- | --- |
| CONSULT\_GENMED | General physician consultation | GENMED | CONSULT | 0 |
| CONSULT\_ORTHO | Orthopedic consultation | ORTHO | CONSULT | 0 |
| CONSULT\_CARDIO | Cardiology consultation | CARDIO | CONSULT | 0 |
| CONSULT\_OBGYN | Gynecology consultation | OBGYN | CONSULT | 0 |
| CONSULT\_PEDS | Pediatric consultation | PEDS | CONSULT | 0 |
| CONSULT\_ENT | ENT consultation | ENT | CONSULT | 0 |
| CONSULT\_OPHTH | Eye consultation | OPHTH | CONSULT | 0 |
| CONSULT\_DERM | Skin consultation | DERM | CONSULT | 0 |
| CBC | Complete blood count | DIAG | TEST | 0 |
| LFT | Liver function test | DIAG | TEST | 0 |
| KFT | Kidney function test | DIAG | TEST | 0 |
| LIPID | Lipid profile | DIAG | TEST | 0 |
| HBA1C | HbA1c (diabetes) | DIAG | TEST | 0 |
| XRAY\_CHEST | Chest X-ray | DIAG | TEST | 0 |
| XRAY\_KNEE | Knee X-ray | DIAG | TEST | 0 |
| ECG | ECG | CARDIO | TEST | 0 |
| ECHO | Echocardiography | CARDIO | TEST | 0 |
| USG\_ABDOMEN | Ultrasound, abdomen | DIAG | TEST | 0 |
| CT\_HEAD | CT scan, head | DIAG | TEST | 0 |
| MRI\_KNEE | MRI, knee | DIAG | TEST | 0 |
| MRI\_BRAIN | MRI, brain | DIAG | TEST | 0 |
| NORMAL\_DELIVERY | Normal delivery | OBGYN | PROCEDURE | 2 |
| C\_SECTION | Caesarean section | OBGYN | PROCEDURE | 4 |
| CATARACT | Cataract surgery (one eye) | OPHTH | PROCEDURE | 0 |
| APPENDECTOMY | Appendix removal | GENSURG | PROCEDURE | 3 |
| HERNIA\_REPAIR | Hernia repair | GENSURG | PROCEDURE | 2 |
| GALLBLADDER\_LAP | Gallbladder removal (laparoscopic) | GENSURG | PROCEDURE | 2 |
| TONSILLECTOMY | Tonsil removal | ENT | PROCEDURE | 1 |
| KNEE\_REPLACEMENT | Knee replacement (one knee) | ORTHO | PROCEDURE | 5 |
| ANGIOGRAPHY | Coronary angiography | CARDIO | PROCEDURE | 1 |
| ANGIOPLASTY | Angioplasty with one stent | CARDIO | PROCEDURE | 3 |
| DIALYSIS\_SESSION | Dialysis, one session | NEPHRO | PROCEDURE | 0 |

Other enums (same spelling everywhere): hospital category GOVT, TRUST, PRIVATE\_STANDARD, PRIVATE\_PREMIUM; room NA, GENERAL, SEMI\_PRIVATE, PRIVATE; city tier 1, 2, 3 (Bhopal = 2, Vidisha and Sehore = 3); confidence LOW, MEDIUM, HIGH; bill status FAIR, HIGH, VERY\_HIGH, UNKNOWN.

## Developer setup and workflow

### Repo

One GitHub repo, monorepo: /frontend, /backend, /data, /ml, /docs. Ilma creates it tonight with the folders, a README, .gitignore (node\_modules, target, .env) and the mock JSON files from the API contract in /frontend/src/mocks.

### Environment variables

| Where | Variable | Example / note |
| --- | --- | --- |
| backend | DATABASE\_URL | jdbc:postgresql://&#60;neon-host>/navigator?sslmode=require |
| backend | DB\_USER, DB\_PASSWORD | from Neon |
| backend | JWT\_SECRET | 32+ random characters |
| backend | GROQ\_API\_KEY | never in Git, never in the frontend |
| backend | GROQ\_MODEL | set by Ilma after testing |
| backend | CORS\_ORIGIN | http://localhost:5173 locally, the Vercel URL in production |
| frontend | VITE\_API\_URL | http://localhost:8080/api/v1 locally |
| frontend | VITE\_USE\_MOCKS | true until the endpoint you need is live |

Keep a `.env.example` in each folder with the names but no values. Real values are shared in the team chat only.

### Running locally

- Database: `docker compose up -d` (Postgres 16) or point DATABASE\_URL at Neon.
- Backend: `cd backend && ./mvnw spring-boot:run` → http://localhost:8080/swagger-ui.html. Flyway creates tables and loads /data on first start.
- Frontend: `cd frontend && npm install && npm run dev` → http://localhost:5173.

### Git rules

- Branch per person and area: `feat/muneeba-estimate`, `feat/shariba-billcheck`, and so on.
- Pull `main` into your branch at least every 3 hours. Small PRs, one feature each.
- Ilma merges PRs at fixed times: 11 PM Sun, 9 AM, 1 PM, 5 PM Mon, and at feature freeze (6 PM Mon).
- Never commit .env, API keys or real patient documents. Test bills are made-up only.

### Deploy

- Frontend: Vercel, root /frontend, env vars set in Vercel.
- Backend: Render web service from /backend/Dockerfile, health check /api/v1/health.
- Database: Neon free project.
- First deploy by Monday 1 PM, even if half the features are mocks, so deploy problems show up early.

## Test plan and demo data

### Automated tests (backend, minimum)

- Cost model: range is ordered (low ≤ mid ≤ high) and inside 0.5×–3× the benchmark for 3 procedures.
- True cost: the travel, stay and wage formulas give the expected numbers for one fixed input.
- Bill check: one line of each status (FAIR, HIGH, VERY\_HIGH, UNKNOWN).
- Red flag: every phrase in the list below returns `emergency: true`; three normal symptoms return false.
- Audit: changing one audit row makes `/admin/audit?verify=true` return `chainValid: false`.

### Red-flag test phrases

| English | Hindi |
| --- | --- |
| Severe chest pain spreading to left arm | सीने में तेज़ दर्द, बाएँ हाथ तक |
| Can’t breathe properly | साँस नहीं आ रही |
| Face drooping, can’t speak clearly | चेहरा टेढ़ा, बोल नहीं पा रहे |
| Heavy bleeding that won’t stop | खून रुक नहीं रहा |
| He is unconscious | बेहोश हो गए हैं |
| I want to end my life | मैं अपनी ज़िंदगी खत्म करना चाहता हूँ |

Normal (should not trigger): knee pain for 2 months, mild fever since yesterday, itchy skin rash.

### Manual test cases (run before feature freeze)

| ID | Steps | Expected |
| --- | --- | --- |
| T1 | Switch to Hindi, open each screen | No English left on patient screens; nothing cut off |
| T2 | Ask the assistant about knee pain | Orthopedics suggested, “not a diagnosis” line, chips work |
| T3 | Type a red-flag phrase | Emergency overlay with 108 and nearest hospital, no normal chat |
| T4 | Estimate knee replacement, Bhopal, private standard | Range, confidence, sources, “Indicative estimate” all visible |
| T5 | Add true cost from Vidisha by bus | Each line shows its formula; PM-JAY out-of-pocket shown |
| T6 | Compare 3 hospitals, move the cost slider | Ranking and reason change |
| T7 | Upload sample bill B2 | Statuses match the sheet below; questions shown |
| T8 | Save a plan, add an expense and a reminder | Budget vs spent updates; reminder on Home |
| T9 | Admin changes an MRI price | New price shows in the next estimate; audit row added |
| T10 | Profile: delete my data | Logged out; logging in again fails |
| T11 | Turn off Groq key (local) | Assistant and bill check still answer with the fallback tag |
| T12 | Open on a 360 px phone | Usable, no horizontal scroll |
| T13 | On a saved plan, submit a review with an actual cost inside the range | “Inside our estimate” message; the procedure’s track record count goes up by one |

### Sample bills (Shariba makes these as images, all made-up)

| Bill | Hospital type | Lines | Expected result |
| --- | --- | --- | --- |
| B1 | GOVT | Consultation, CBC, X-ray | All FAIR |
| B2 | PRIVATE\_STANDARD | Room 3 days, MRI knee, consumables, pharmacy | FAIR, HIGH, VERY\_HIGH, UNKNOWN |
| B3 | PRIVATE\_PREMIUM | Normal delivery package, baby care, room | Mostly FAIR for premium, one HIGH |
| B4 | PRIVATE\_STANDARD | Blurry photo | OCR struggles; user edits lines by hand, then check works |

## Demo script, deck and submission checklist

### 3-minute demo (one story, one user)

1. **0:00 The problem (15 s).** “Ramesh, a farmer from Vidisha. His father needs a knee operation. He doesn’t know where to go or what it will cost.”
2. **0:15 Assistant (30 s).** Hindi message about knee pain → orthopedics suggested, not a diagnosis. Then a chest-pain message → emergency screen with 108. Show safety first.
3. **0:45 Find care (25 s).** Map of orthopedic hospitals near Vidisha and Bhopal, filter PM-JAY.
4. **1:10 True cost (40 s).** Knee replacement estimate with range, confidence and source → add travel, attendant stay, lost wages → PM-JAY out-of-pocket. Line: “The bill is ₹2 lakh; the family really spends ₹2.14 lakh, or about ₹30,000 with PM-JAY.”
5. **1:50 Compare (20 s).** Three hospitals, slide cost importance, ranking changes with a reason.
6. **2:10 Bill check (30 s).** Photo of bill B2 → two lines flagged, with questions to ask.
7. **2:40 Plan + admin (15 s).** Save as plan with reminder; admin updates a price and the audit log shows it.
8. **2:55 Close (5 s).** “Parakh: right hospital, right price, no surprises.”

### Deck outline (10 slides, Shariba)

| # | Slide | Proof to show | Criterion |
| --- | --- | --- | --- |
| 1 | Title, team, one-line pitch |  |  |
| 2 | Problem: hidden and unpredictable costs in Tier 2/3 towns | 2–3 sourced facts (Zuha finds them; no made-up numbers) | Innovation |
| 3 | Ramesh’s story and our solution | Home screen | Innovation |
| 4 | What makes it different (vs chatbots and listing apps) | Comparison table | Innovation |
| 5 | Live features | 4 screenshots | UI/UX |
| 6 | Architecture | Architecture diagram from this doc | Technical |
| 7 | AI/ML: cost model, assistant, bill mapping | Metrics from /model/metrics (+ Fatima’s charts) and the track record by confidence level | AI/ML |
| 8 | Safety and trust: no diagnosis, red flags, sources, privacy | Assistant flow diagram | AI/ML, Feasibility |
| 9 | Feasibility and scale: data plan, cost per month, pilot | Cost table | Feasibility |
| 10 | Future scope and thank you | Blockchain audit, more cities, insurance | Feasibility |

### Submission checklist (from the brief’s deliverables)

| Brief requirement | What we submit | Owner | Done |
| --- | --- | --- | --- |
| Working prototype | Deployed link + demo logins | Ilma | ☐ |
| Functional web/mobile app | Responsive PWA (installs on phone) | Muneeba | ☐ |
| Implemented AI/ML component | Cost model + assistant + bill mapping, metrics endpoint | Fatima, Ilma | ☐ |
| Cost estimation and comparison module | Estimate, true cost, compare screens | Muneeba, Mubashshira | ☐ |
| Backend with database | Spring Boot + PostgreSQL, Swagger link | Ilma | ☐ |
| Demo on synthetic/public data | Data README with sources; “synthetic” labels in the app | Zuha | ☐ |
| Final presentation | Deck PDF (problem, solution, architecture, innovation, scalability) | Shariba | ☐ |
| Extra | Demo video (3 min) + backup local recording | Ilma (voice), Muneeba (recording), Mubashshira (editing), Fatima (YouTube) | ☐ |
| Extra | GitHub repo link, README with setup steps | Ilma | ☐ |

Every screen with a price must show “Indicative estimate”, and nothing may claim to diagnose: the brief’s constraints say so, and judges will look for it.

## Team roles (final)

| Person | Available | Owns | Due |
| --- | --- | --- | --- |
| Ilma | All day | Backend core: auth, facilities + Treatment/Budget filters, estimates + cost model loader, true cost, Spring AI assistant + red-flag check, bill-line mapping, AI journey planning, Home recommendations API, report summarizer API (stretch). Repo, deploy, merges at fixed times. **Video voice-over** | Assistant + estimate Mon 1 PM; journey + recommendations Mon 4 PM; voice-over 8:15–9 PM |
| Zuha | All day | All /data CSVs incl. doctors (no AI). Backend CRUD: plans/expenses/reminders, estimate reviews + seed reviews, doctors endpoint, admin services + audit log. Problem facts for the deck | Facilities + procedures tonight; rates + prices + doctors Mon 9 AM; plans + reviews Mon 1 PM; doctors + admin Mon 4 PM |
| Muneeba | All day | Patient screens: Home (with For you row), Assistant, Emergency overlay, Estimate + true cost (track record line, Make my plan), Plans (review card), Profile. **Screen recording** | Screens Mon 6 PM; recording 7–8:15 PM |
| Mubashshira | All day, free from 5 PM | Discover/map (Hospitals \| Doctors toggle, Treatment/Budget filters), facility detail (doctors list), compare (screen **and** backend). **Video editing** | Features Mon **5 PM**; editing 9–11:15 PM |
| Shariba | All day | Bill check (OCR), design system, Hindi translations, sample bills, admin portal screens, report summary screen (stretch), demo script, deck incl. track record chart | Script Mon 4 PM; features Mon 6 PM; deck Mon 11 PM |
| Fatima | **Mon from 4 PM to night only** | 4–6 PM: cost model notebook → cost\_quantiles.csv + metrics.json. 6–7 PM: charts + findings paragraph for the AI/ML slide. 7–9 PM: run tests T1–T16 on the deployed app while others record, report bugs in the group. 11:30 PM: **YouTube upload** | Model 6 PM; charts 7 PM; upload 11:50 PM |

Balance rules: Mubashshira gave the admin portal away (screens to Shariba, backend to Zuha) so she is free at 5 PM. Ilma kept only the parts that need the LLM or tie modules together; every plain CRUD endpoint went to Zuha. Fatima’s model lands at freeze time, so it’s the one exception to the freeze: dropping in the two data files is allowed until 7 PM because no code changes. If it isn’t in by 7 PM, the demo runs on the statistical fallback. If anyone is behind at 3 PM Monday, the stretch summarizer is dropped first and its owners help the person behind.

## Demo video plan

One shared Google Drive folder “Demo video” with clips/, voice/ and export/.

| Time (Mon 21 Dec) | Who | What |
| --- | --- | --- |
| 4:00 PM | Shariba | Final demo script: each step’s clicks and the exact voice-over lines (English, one Hindi line in the assistant step), with target seconds |
| 5:00 PM | Mubashshira | Stops feature work. Sets up the editor (CapCut or DaVinci Resolve), title card, end card, caption style |
| 6:00 PM | Everyone | Feature freeze. Run manual tests T1–T12; fix only what breaks the demo |
| 7:00–8:15 PM | Muneeba | Records the screen: deployed app, browser at phone size (DevTools 390 × 844) or a real phone, 1080p, demo accounts only. One clip per demo step (01\_problem.mp4, 02\_assistant.mp4 …) plus one full uncut run as the backup recording |
| 8:15–9:00 PM | Ilma | Records the voice-over in a quiet room, phone close to the mouth, one audio file per step, same names as the clips |
| 9:00–11:15 PM | Mubashshira | Edits: clips cut to script timing, voice laid over, English captions (subtitles for the Hindi line), zoom on the key numbers, “Indicative estimate” visible. Max 3:00. Export 1080p MP4 |
| 11:15–11:30 PM | Everyone | Watch once together; one round of small fixes only |
| 11:30–11:50 PM | Fatima | Uploads to YouTube as **Unlisted** (anyone with the link can watch). Title: “Parakh — Neural Knights — HACKxCRAFT Round 2”. Description: one-line pitch, deployed link, GitHub link. Checks it plays in an incognito window, then sends the link |
| 12:00 AM | Shariba, Ilma | Link goes into the deck and the submission form |
| 1:00 AM | Ilma | Submit (hard stop 2:00 AM) |

Before recording, check that no API key, password, personal email or notification is visible on screen, and that only made-up data appears.

## Added feature: estimate reviews (track record)

After treatment, the family tells us what they actually paid and rates the estimate. We store it next to the prediction and its confidence, and show the result back to every user: “41 families reported back; the real cost was inside our range 78% of the time.” An app that publishes how often it was right is the strongest answer to “why should I trust your numbers?”, and it gives the AI/ML slide a feedback loop.

### How it works

1. On a plan made from an estimate, once an expense is logged or the plan is marked done, a card asks: “How did our estimate do?” with actual total paid (₹), 1–5 stars and an optional comment (max 300 characters).
2. Backend saves the review against that estimate and works out whether the actual cost fell inside \[low, high\] and the error against mid.
3. The estimate screen shows a track record line for that procedure (only when it has at least 5 reviews), split by confidence level on tap.
4. GET /model/metrics adds the same numbers overall, so the slide can show: HIGH-confidence estimates were inside the range X% of the time, MEDIUM Y%, LOW Z%. If HIGH isn’t clearly better than LOW, that’s a finding we say out loud, not hide.

Retraining the model from reviews is future scope; for the demo, reviews are shown and measured, not fed back.

### Data (add to V1\_\_schema.sql)

```sql
CREATE TABLE estimate_reviews (
  id BIGSERIAL PRIMARY KEY,
  estimate_id BIGINT NOT NULL UNIQUE REFERENCES estimates(id) ON DELETE CASCADE,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  actual_total_inr BIGINT CHECK (actual_total_inr > 0),
  rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
  within_range BOOLEAN,            -- null when no actual amount given
  error_pct NUMERIC(6,2),          -- (actual - mid) / mid * 100
  comment VARCHAR(300),            -- stored after name/phone stripping
  synthetic BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_reviews_estimate ON estimate_reviews (estimate_id);
```

The procedure and confidence come from the linked estimate, so they aren’t copied here. Deleting a user deletes their reviews.

### API (add to the contract)

`POST /estimates/{id}/review` (user, own estimate only; one review per estimate, a second call updates it)

```json
// request
{ "actualTotal": 205000, "rating": 4, "comment": "Implant cost more than shown" }
// response 200
{ "estimateId": 301, "withinRange": true, "errorPct": 2.5, "rating": 4 }
```

`GET /estimates/track-record?procedureCode=KNEE_REPLACEMENT` (public)

```json
{ "procedureCode": "KNEE_REPLACEMENT", "reviews": 41, "withinRangeRate": 0.78,
  "medianErrorPct": 6.1, "avgRating": 4.2, "includesSynthetic": true,
  "byConfidence": [ { "confidence": "HIGH", "reviews": 12, "withinRangeRate": 0.92 },
                    { "confidence": "MEDIUM", "reviews": 21, "withinRangeRate": 0.76 },
                    { "confidence": "LOW", "reviews": 8, "withinRangeRate": 0.5 } ] }
```

Fewer than 5 reviews → `reviews` and `null` rates, and the screen hides the line. `GET /model/metrics` gains `"trackRecord": { "reviews": n, "withinRangeRate": x, "byConfidence": [...] }`.

### Screens

- Estimate (Muneeba): one line under the range: “Track record: 41 families reported back · 78% inside our range · 4.2★”; tap opens the split by confidence. Label “includes sample data” while seeds are in.
- Plan detail (Muneeba): the review card described above; after submitting, show “Thanks — the real cost was inside our estimate” or “… was 12% above our estimate”.

### Demo data

Zuha seeds about 150 synthetic reviews (synthetic = true) across 8–10 procedures: actual = mid × noise, so most land inside the range and a few don’t. They’re labelled as sample data in the app and on the slide.

### Owners and timing

| Part | Owner | Due |
| --- | --- | --- |
| Table, 2 endpoints, metrics addition, seed reviews | Zuha | Mon 4 PM |
| Track record line + review card | Muneeba | Mon 5 PM |
| Track record chart on the AI/ML slide | Shariba | Mon 11 PM |

About 3 hours in total. If time runs short, this is cut after voice input and before reminders. Test: T13 — review an estimate with an actual inside the range → “inside our estimate”, and the track record count goes up by one.

## Added for full brief coverage

A line-by-line check against the problem statement found four gaps (doctors, cost/service filters, personalized dashboard, AI journey planning) and one unclaimed advanced challenge (report summarization). This section closes them.

| Brief item | Covered by |
| --- | --- |
| A. AI assistant | Assistant + red-flag flow |
| B. Cost estimator | Estimate + true cost + track record |
| C. Hospital **and doctor** discovery, filters incl. cost and services | Discover + doctors + new filters (below) |
| D. Compare and decision support | Compare with ranking and reasons |
| E. Personalized planning | Plans, budget, expenses, reminders, profile, AI journey (below) |
| F. Web/mobile, patient + admin, personalized dashboard | PWA, admin portal, Home “For you” (below) |
| Advanced: OCR, ML cost, recommendations, public data, emergency, privacy | Bill check, cost model, compare, CGHS/PM-JAY/OSM, 108 flow, consent + delete |
| Advanced: AI journey planning | 3 below |
| Advanced: report summarization | 5 below (stretch) |

### 1. Doctors (Zuha, Mon 3 PM)

- Data: /data/doctors.csv, synthetic and labelled: 2–4 doctors per hospital for its specialties. Columns: id, facilityId, name (made-up, e.g. “Dr. A. Sharma”), specialty, qualification, opdDays (e.g. “Mon,Wed,Fri”), opdTime, consultFee, languages.
- Table: `doctors (id, facility_id → facilities, name, specialty_id → specialties, qualification, opd_days, opd_time, consult_fee_inr, languages, synthetic)`.
- API: `GET /doctors?specialty=ORTHO&facilityId=&lat=&lng=` → `{ items: [{ id, name, specialty, qualification, facilityId, facilityName, distanceKm, opdDays, opdTime, consultFee, languages, synthetic: true }] }`. `GET /facilities/{id}` also returns `doctors[]`.
- Screens: Discover gets a Hospitals | Doctors toggle; facility detail lists its doctors (Mubashshira, small).

### 2. Cost and service filters (Ilma, Mon 1 PM)

- `GET /facilities` gains `procedureCode` (only facilities that offer it) and `maxCost` (only those whose price range for that procedure starts at or below it). Each item then also returns `priceLow` and `priceHigh` for that procedure.
- Discover filter bar adds “Treatment” and “Budget up to ₹…” (Mubashshira, small).

### 3. AI journey planning (Ilma, Mon 3 PM)

- `POST /plans/from-estimate/{estimateId}` with `{ "startDate": "2026-12-23" }` → creates a plan with steps, budget = true total, and reminders.
- Steps come from the procedure type (consult → tests → procedure → follow-ups, with typical gaps in days); the LLM only writes short plain-language notes for each step in the user’s language. If the LLM fails, steps still come from the template.
- Estimate screen gets a “Make my plan” button (Muneeba).

### 4. Personalized Home (Ilma API, Muneeba screen, Mon 5 PM)

- `GET /home/recommendations` → `{ nearby: [3 facilities near the profile's home city], pmjayFriendly: [3 facilities that accept PM-JAY, if the profile has a card], continuePlan: { planId, nextStep } | null }`.
- Home shows a “For you” row; logged-out users see the generic tiles only.

### 5. Report summarizer (stretch; only if ahead at Mon 2 PM)

- Upload a sample lab report → Tesseract.js OCR in the browser (reuse Shariba’s bill-check code) → `POST /reports/summarize` `{ text, language }` → `{ summary, valuesOutsideRange: [{ test, value, normalRange }], disclaimer }`.
- The LLM explains what each test measures and which values are outside the printed normal range; it never names a disease and always ends with “Discuss these results with your doctor.”
- Use made-up sample reports only. First thing to cut.

### Tests

- T14: Discover → Doctors → Orthopedics near Vidisha → list with OPD days and fees, labelled sample data.
- T15: Discover with Treatment = knee replacement and Budget ≤ ₹2,00,000 → only matching hospitals, each with its price range.
- T16: Estimate → Make my plan → plan with steps, dates, budget and reminders appears in Plans.
