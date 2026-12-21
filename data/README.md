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
- Benchmark rates: Reference links are included in benchmark_rates.csv. Exact procedure-level rates have not yet been verified. No official rate is claimed.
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
