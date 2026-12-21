# Parakh Data

Owner: Zuha

All CSV files use UTF-8 encoding and include a header row.
All generated demo records are synthetic unless explicitly stated otherwise.

## Files and record counts

| File | Records / Status | Description |
|---|---:|---|
| facilities.csv | 446 | OpenStreetMap facility records from Bhopal, Vidisha and Sehore |
| doctors.csv | 1,268 | Synthetic doctor profiles linked to facilities and specialty codes |
| procedures.csv | 32 | Shared procedure codes with English and Hindi names |
| specialties.csv | 14 | Shared medical specialty codes |
| benchmark_rates.csv | 64 | 10 CGHS rates populated; PM-JAY rates pending verification |
| service_prices.csv | 4,460 | Synthetic indicative service price ranges |
| seed_reviews.csv | 150 | Synthetic demo cost feedback records |
| cost_quantiles.csv | Fatima, Mon 6 PM | Exported by ml/cost_model.ipynb |
| metrics.json | Fatima, Mon 6 PM | Exported by ml/cost_model.ipynb |

## Data sources and limitations

- Facilities: OpenStreetMap data exported using Overpass Turbo.
- Facility IDs: Converted to sequential numeric IDs to match the database BIGINT identifiers. Related doctor and service-price records use these IDs.
- Facility categories: Assigned using facility-name-based rules for demo purposes. These classifications are preliminary and not independently verified.
- PM-JAY: All 446 facility flags are false because no facility-level government empanelment has been verified. False means not verified, not confirmed non-empanelment.
- Doctors: Fully synthetic names, qualifications, OPD schedules and consultation fees. Not real doctor listings.
- Doctor specialties: Assigned using the specialty codes defined in specialties.csv. Multiple facility specialties are separated by semicolons.
- Procedures and specialties: Project shared codes.
- Benchmark rates: 10 procedures have CGHS 2025 (Tier II) rates with the source named in benchmark_rates.csv; the other rows are marked `not found` and are skipped by the loader. PM-JAY package rates are pending verification.
- Service prices: Synthetic estimates generated for demo and testing. They are not actual hospital quotations.
- Reviews: Synthetic records for testing only. They are not genuine patient reviews.
- City tiers: Bhopal is represented as Tier 2; Vidisha and Sehore as Tier 3.

## Synthetic pricing assumptions

Base prices are illustrative demo values, not official benchmarks.

Category multipliers:
- GOVT: 0.65
- TRUST: 0.85
- PRIVATE_STANDARD: 1.00
- PRIVATE_PREMIUM: 1.35

City factors:
- Bhopal (Tier 2): 1.00
- Vidisha (Tier 3): 0.90
- Sehore (Tier 3): 0.90

Room add-ons per day:
- GENERAL: Rs. 0
- SEMI_PRIVATE: Rs. 1,500
- PRIVATE: Rs. 3,000

Random price variation: approximately ±15%.

## Important facility limitations

Facility categories are preliminary name-based demo classifications and require verification.
All PM-JAY flags are false pending official verification. Do not interpret false as confirmed non-empanelment.
Emergency availability flags are preliminary placeholders and require verification before real-world use.

## Generation scripts

The following scripts generate or prepare demo data:
- prepare_facility_data.py
- generate_doctors.py
- generate_service_prices.py
- generate_reviews.py

Run them from the project root using Python.

## Safety

Do not present synthetic doctors, prices, reviews, PM-JAY flags or unverified facility details as verified real-world information. All indicative prices must be labelled as estimates.

## How the data gets into the database
`backend/.../seed/DataSeeder.java` loads these files when the backend starts:
- **Safe to re-run, and exact.** Before each table it reads the keys already stored (one query), inserts only the CSV rows whose key is missing, and counts the rest as already present, so a single missing record is always filled in. Inserts also use `ON CONFLICT DO NOTHING` as a safety net.
- Codes are normalised the same way when stored and when looked up (trimmed, upper-case, spaces become `_`; `PM-JAY` becomes `PMJAY`).
- A missing or header-only file is skipped.
- Values marked unavailable (`not found`, `n/a`, `-`, blank), e.g. a benchmark rate not yet verified, are counted as **skipped**, not as errors.
- An unknown code (specialty, procedure, facility_id) fails that row with a clear message; nothing is stored as NULL.
- An unknown specialty code in a facility's `specialties` list is logged as a warning; the facility still loads without that link.
- The log line for each table reads: inserted / already present / skipped as unavailable / failed, then the first 5 errors with line numbers and a count of the rest.

## Reloading a table
The seeder never overwrites existing rows. To load **changed** values for rows that already exist, empty the table first with plain `DELETE` in the Neon SQL editor and restart the backend. Never use `TRUNCATE ... CASCADE`: it silently empties every table that points to this one, including users, estimates, plans and bill checks.

Delete child tables before their parents, and only the ones you need:

| To reload | Run, in this order |
| --- | --- |
| doctors | `DELETE FROM doctors;` |
| service_prices | `DELETE FROM service_prices;` |
| benchmark_rates | `DELETE FROM benchmark_rates;` |
| facilities | `DELETE FROM doctors; DELETE FROM service_prices; DELETE FROM facility_specialties; DELETE FROM facilities;` |

If a `DELETE` fails with a foreign-key error, real app data (users, estimates, bill checks) still points at those rows. Stop and ask Ilma; don't force it.

Load order: specialties → procedures → facilities → benchmark_rates → service_prices → doctors.

Values: booleans `true/false`, money as whole rupees with no commas, codes exactly as in Shared codes.
