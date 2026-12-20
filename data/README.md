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
- A table that already has rows is skipped, so restarting is safe.
- A missing or header-only file is skipped.
- Bad rows are skipped and the first 5 errors are logged with their line numbers.

To reload a table after changing its CSV, run `TRUNCATE <table> CASCADE;` in the Neon SQL editor and restart the backend. Load order: specialties → procedures → facilities → benchmark_rates → service_prices → doctors.

Values: booleans `true/false`, money as whole rupees with no commas, codes exactly as in Shared codes.
