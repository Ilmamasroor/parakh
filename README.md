# Parakh

**Right hospital, right price, no surprises.** A Hindi + English web app (installable on phones) that helps families in Tier 2/3 towns find care, see what treatment will really cost, check whether a hospital bill is fair, and plan treatment.

Team **Neural Knights** · HACKxCRAFT Round 2 · submit by 22 Dec 2026, 01:00 IST.

> Every cost in this app is an *indicative estimate*. The app never diagnoses. Data is public (CGHS, PM-JAY, OpenStreetMap) or synthetic and labelled as such.

## Read first
- **Design pack:** [`docs/design-pack.md`](docs/design-pack.md): requirements, architecture, flows, data model, API contract, shared codes, team roles, test plan, demo plan.
- **Before you write code:** paste the "AI context" block from the design pack, then your own build prompt, into your AI tool.

## Repo layout
| Folder | What | Owner |
| --- | --- | --- |
| `frontend/` | React 18 + Vite + TypeScript + Tailwind, patient + admin routes, PWA | Muneeba, Mubashshira, Shariba |
| `backend/` | Java 21, Spring Boot 3.5, Spring AI (Groq), JPA, Flyway, PostgreSQL | Ilma, Zuha, Mubashshira (compare) |
| `data/` | CSV seeds: specialties, procedures, facilities, rates, prices, doctors, seed reviews | Zuha |
| `ml/` | Offline cost model notebook (scikit-learn) → `data/cost_quantiles.csv` + `data/metrics.json` | Fatima |
| `docs/` | Design pack | Ilma |

## Run locally
**Frontend (works now, on mock data):**
```bash
cd frontend
cp .env.example .env.local     # VITE_USE_MOCKS=true by default
npm install
npm run dev                    # http://localhost:5173
```
Every endpoint in the API contract has a mock in `frontend/src/mocks/`. Set `VITE_USE_MOCKS=false` to use the real backend. Typing "chest pain" in the assistant returns the emergency mock.

**Database:**
```bash
docker compose up -d           # local Postgres 16, or point DATABASE_URL at Neon
```

**Backend:**
```bash
cd backend
cp .env.example .env           # fill in values from the team chat
mvn spring-boot:run            # http://localhost:8080/swagger-ui.html, /api/v1/health
```
Flyway creates all tables from `backend/src/main/resources/db/migration/V1__schema.sql` on first start. Seed loading (`V2__seed.sql` or a loader reading `/data`) is still to be written.

Optional: run `mvn -N wrapper:wrapper` once in `backend/` and commit `mvnw`, so nobody needs Maven installed.

## Git rules
- One branch per person and area: `feat/<name>-<area>`, e.g. `feat/muneeba-estimate`.
- Pull `main` into your branch at least every 3 hours. Small PRs, one feature each.
- Ilma merges at fixed times: 11 PM Sun · 9 AM, 1 PM, 5 PM Mon · 6 PM freeze.
- Never commit `.env`, API keys, passwords or real patient documents.

## Deploy
- Frontend → Vercel, root `frontend/`, env vars `VITE_API_URL`, `VITE_USE_MOCKS=false`.
- Backend → Render web service, Docker, context = repo root, Dockerfile = `backend/Dockerfile`, health check `/api/v1/health`.
- Database → Neon (free).
