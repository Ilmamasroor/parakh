# Data (owner: Zuha)

All files are UTF-8 CSV with a header row. Codes must match "Shared codes" in `docs/design-pack.md` exactly.

| File | Status | Source |
| --- | --- | --- |
| `specialties.csv` | ✅ filled (14) | Shared codes |
| `procedures.csv` | ✅ filled (32, Hindi names included) | Shared codes; check the Hindi names |
| `facilities.csv` | header only | OpenStreetMap via overpass-turbo.eu: Bhopal, Vidisha, Sehore. `specialties` column = codes separated by `;`, e.g. `ORTHO;GENMED` |
| `benchmark_rates.csv` | header only | Official CGHS rate list and NHA PM-JAY package rates; write "not found", never guess |
| `service_prices.csv` | header only | Synthetic: benchmark × category multiplier × city-tier factor × noise (±15%) + room add-on |
| `doctors.csv` | header only | Synthetic, made-up names, 2–4 per hospital |
| `seed_reviews.csv` | header only | Synthetic, about 150 rows, actual = mid × noise |
| `cost_quantiles.csv` | Fatima, Mon 6 PM | Exported by `ml/cost_model.ipynb` |
| `metrics.json` | Fatima, Mon 6 PM | Exported by `ml/cost_model.ipynb` |

## Assumptions (fill these in)
- Category multipliers: GOVT = ?, TRUST = ?, PRIVATE_STANDARD = ?, PRIVATE_PREMIUM = ?
- City-tier factors: tier 2 (Bhopal) = ?, tier 3 (Vidisha, Sehore) = ?
- Room add-ons per day: GENERAL = ?, SEMI_PRIVATE = ?, PRIVATE = ?
- Sources, each with name, year and URL:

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
