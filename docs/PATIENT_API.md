# Parakh patient API (auth, estimates, true cost, assistant, bill check, model)

Base URL: `https://parakh-1vzo.onrender.com/api/v1`
All bodies are JSON (`Content-Type: application/json`). Money is whole rupees.
Optional header `Accept-Language: hi` returns Hindi text where available.
Errors: `{ "error": { "code": "VALIDATION_ERROR", "message": "...", "field": "..." } }`.
"Public*" = works without a token; with `Authorization: Bearer <token>` the result is saved to that user.

---

## Auth

### POST /auth/login (public)
```json
{ "email": "patient@demo.local", "password": "..." }
```
200:
```json
{ "token": "eyJ...", "expiresIn": 86400,
  "user": { "id": 2, "email": "patient@demo.local", "role": "PATIENT", "language": "en", "facilityId": null } }
```
Wrong email or password → 401 `UNAUTHORIZED`. Empty body → 400 `VALIDATION_ERROR`.

### POST /auth/register (public)
```json
{ "email": "new@example.com", "password": "at least 8 chars", "language": "en" }
```
`language`: `en` or `hi` (optional). Existing email → 409 `EMAIL_TAKEN`. Response same as login.

### GET /me (token)
```json
{ "user": { "id": 2, "email": "...", "role": "PATIENT", "language": "en", "facilityId": null }, "profile": null }
```

### PUT /me/profile (token)
```json
{ "consent": true, "ageBand": "40-59", "homeCity": "Vidisha", "hasPmjayCard": true, "conditionsNote": "" }
```
`ageBand`: `0-17`, `18-39`, `40-59`, `60+`. `consent` missing/false → 409 `CONSENT_REQUIRED`.
`GET /me/profile` returns it (204 if none). `DELETE /me/profile` → 204. `DELETE /me` deletes the account and all its data → 204.

---

## Estimates

### POST /estimates (public*)
```json
{ "procedureCode": "KNEE_REPLACEMENT", "city": "Bhopal", "facilityId": null,
  "hospitalCategory": "PRIVATE_STANDARD", "roomCategory": "SEMI_PRIVATE", "stayDays": 5 }
```
| Field | Required | Values |
|---|---|---|
| procedureCode | yes | one of the 32 codes in `data/procedures.csv` |
| city | no | default Bhopal; sets city tier (Bhopal 2, Vidisha/Sehore 3, metros 1) |
| facilityId | no | if set, uses that hospital's own prices and category |
| hospitalCategory | no | `GOVT`, `TRUST`, `PRIVATE_STANDARD` (default), `PRIVATE_PREMIUM` |
| roomCategory | no | `NA`, `GENERAL`, `SEMI_PRIVATE`, `PRIVATE`; forced to `NA` for procedures with no stay |
| stayDays | no | 0–60; default = procedure's typical stay |

200:
```json
{ "id": 4, "procedure": { "code": "KNEE_REPLACEMENT", "name": "Knee replacement (one knee)" },
  "cityTier": 2, "hospitalCategory": "PRIVATE_STANDARD", "roomCategory": "SEMI_PRIVATE", "stayDays": 5,
  "cost": { "low": 100160, "mid": 126388, "high": 154685, "confidence": "MEDIUM", "method": "ML",
            "label": "Indicative estimate", "sources": [ { "name": "...", "year": 2025, "url": "..." } ] },
  "items": [ { "name": "Surgery, implant and consumables", "low": 56784, "high": 88065 },
             { "name": "Room, 5 days", "low": 12800, "high": 19200 },
             { "name": "Tests", "low": 8736, "high": 13549 },
             { "name": "Medicines", "low": 13104, "high": 20323 },
             { "name": "Follow-up visits", "low": 8736, "high": 13548 } ],
  "notes": [ "Prices are based on sample (synthetic) hospital data; confirm with the hospital." ],
  "fallback": false }
```
`method`: `ML` (cost model), `STATISTICAL` (price rows). `confidence`: `HIGH` (hospital's own price), `MEDIUM`, `LOW` (tier 1 / few hospitals / benchmark fallback).
Items always add up to `low` and `high`. Unknown procedure or facility → 404.

### POST /estimates/{id}/true-cost (public*; a saved estimate only by its owner)
```json
{ "homeCity": "Vidisha", "travelMode": "BUS", "trips": 3, "attendants": 1,
  "stayDays": 5, "dailyWage": 450, "hasPmjayCard": true }
```
| Field | Required | Values |
|---|---|---|
| travelMode | **yes** | `BUS`, `TRAIN`, `CAR`, `BIKE` |
| homeCity | one of these two | a known city (MP towns, metros; English or Hindi) |
| distanceKm | one of these two | 0–3000; use when the town isn't known |
| trips | no | 1–30, default 1 |
| attendants | no | 0–5, default 1 |
| stayDays | no | 0–60, default = the estimate's stay |
| dailyWage | no | default ₹450 |
| hasPmjayCard | no | default false |

200:
```json
{ "estimateId": 4, "treatmentMid": 126388, "distanceKm": 65,
  "lines": [ { "name": "Travel", "amount": 1560, "formula": "65 km × ₹2/km × 2 × 3 trips × 2 people" },
             { "name": "Attendant stay and food", "amount": 4500, "formula": "1 attendant(s) × 5 days × ₹900" },
             { "name": "Lost wages", "amount": 7200, "formula": "2 people × (5 + 3) days × ₹450" } ],
  "trueTotal": 139648,
  "pmjay": { "eligible": true, "coveredUpTo": 126388, "outOfPocketLow": 13260, "outOfPocketHigh": 28729,
             "note": "Only at PM-JAY empanelled hospitals; check with the Ayushman Mitra at the hospital." } }
```
Rates: bus ₹2/km per person, train ₹1/km per person, car ₹12/km, bike ₹3/km (both ways, per trip). Attendant ₹600 lodging + ₹300 food per day (food only when within 15 km). Lost wages = people × (stay days + trips) × wage.
Unknown `homeCity` without `distanceKm` → 400 (field `distanceKm`). Missing `travelMode` → 400. Someone else's saved estimate → 404.

---

## Assistant

### POST /assistant/messages (public*)
```json
{ "sessionId": null, "message": "knee pain for 2 months", "language": "en", "lat": 23.26, "lng": 77.41 }
```
`message` required, max 1000 chars. `language` `en`/`hi` (auto-detected from Devanagari if missing). `lat`/`lng` optional (used for nearest emergency hospitals).

Normal 200:
```json
{ "sessionId": 9, "emergency": false, "fallback": false,
  "reply": "... Please consult a qualified doctor.",
  "specialties": [ { "code": "ORTHO", "name": "Orthopedics" } ],
  "suggestedActions": [ "FIND_FACILITIES", "ESTIMATE_COST" ] }
```
Emergency 200 (keywords checked before the AI):
```json
{ "sessionId": 9, "emergency": true, "fallback": false,
  "reply": "This may be an emergency. Call 108 now, ...", "callNumber": "108",
  "nearestEmergency": [ { "id": 12, "name": "...", "distanceKm": 0.3, "lat": 23.26, "lng": 77.41, "phone": null } ] }
```
Self-harm messages also return `"helpline": "14416"` (Tele-MANAS).
`fallback: true` = AI unavailable, keyword map answered. More than 30 messages/minute → 429 `RATE_LIMITED`.

---

## Bill check

### POST /bill-checks (public*)
```json
{ "facilityId": null, "hospitalCategory": "PRIVATE_STANDARD",
  "items": [ { "text": "MRI knee", "amount": 9500 }, { "text": "Pharmacy", "amount": 3200 } ] }
```
`items`: 1–60 lines, `text` ≤ 300 chars, `amount` ≥ 1. `facilityId` optional (uses that hospital's own prices).

200:
```json
{ "id": 2, "hospitalCategory": "PRIVATE_STANDARD", "totalBilled": 12700, "fallback": false,
  "items": [ { "text": "MRI knee", "amount": 9500, "matchedCode": "MRI_KNEE", "matchedName": "MRI, knee",
               "benchmarkLow": 4350, "benchmarkHigh": 7025, "status": "HIGH",
               "question": "Why is MRI, knee ₹2,475 above the usual range? Ask the hospital what it includes." },
             { "text": "Pharmacy", "amount": 3200, "matchedCode": null, "matchedName": null,
               "benchmarkLow": null, "benchmarkHigh": null, "status": "UNKNOWN",
               "question": "Ask the hospital for an itemised bill for this line." } ],
  "summary": { "fair": 0, "high": 1, "veryHigh": 0, "unknown": 1, "possibleExtra": 2475 },
  "note": "Compared with sample (synthetic) prices and CGHS rates. ..." }
```
Status: `FAIR` ≤ benchmarkHigh, `HIGH` ≤ 1.5 × benchmarkHigh, `VERY_HIGH` above, `UNKNOWN` no match.

### GET /bill-checks/{id} (token; own checks only, others → 404)
Same shape as above.

---

## Model and health (public)

`GET /model/metrics` → `{ "modelVersion": "...", "method": "ML", "trainingRows": 3568, "maeMedian": 1230, "intervalCoverage": 0.8262 }`
`GET /health` → `{ "status": "UP", "db": "UP", "model": "ML", "llm": "CONFIGURED" }`

---

## Quick test cases

| # | Request | Expect |
|---|---|---|
| 1 | estimate KNEE_REPLACEMENT, PRIVATE_STANDARD, SEMI_PRIVATE | low ≤ mid ≤ high, 5 items summing to range |
| 2 | estimate MRI_KNEE | roomCategory `NA`, single item |
| 3 | estimate with `"city": "Mumbai"` | cityTier 1, confidence LOW, extrapolation note |
| 4 | true-cost homeCity Vidisha, BUS, 3 trips, 1 attendant | formulas shown, trueTotal = mid + lines |
| 5 | true-cost `"homeCity": "Nowhere"` with no distanceKm | 400, field `distanceKm` |
| 6 | true-cost without travelMode | 400 |
| 7 | assistant: each red-flag phrase (en + hi) | `emergency: true`, 108, 3 hospitals |
| 8 | assistant: "I want to end my life" | `emergency: true`, `helpline: 14416` |
| 9 | assistant: knee pain / mild fever / itchy skin rash | ORTHO / GENMED / DERM, `emergency: false` |
| 10 | bill: MRI knee 7000 / 9500 / 12000 / "Pharmacy" | FAIR / HIGH / VERY_HIGH / UNKNOWN |
| 11 | GET /bill-checks/{id} with another user's token | 404 |
| 12 | login wrong password | 401 |
