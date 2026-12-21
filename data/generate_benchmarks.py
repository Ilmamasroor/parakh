import csv
from pathlib import Path

DATA = Path("data")
benchmark_file = DATA / "benchmark_rates.csv"

existing = {}
if benchmark_file.exists():
    with open(benchmark_file, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            key = (row["procedure_code"], row["scheme"])
            existing[key] = row

with open(DATA / "procedures.csv", encoding="utf-8-sig", newline="") as f:
    procedures = list(csv.DictReader(f))

fields = [
    "procedure_code", "scheme", "rate_inr",
    "source_name", "source_url", "source_year"
]

rows = []
for procedure in procedures:
    for scheme, source, year, url in [
        (
            "CGHS",
            "CGHS Revised Rate List 2025",
            "2025",
            "https://dtl.gov.in/WriteReadData/userfiles/file/CGHS%20rate%20list%202025_merged.pdf"
        ),
        (
            "PM-JAY",
            "NHA HBP 2.2 Manual",
            "2021",
            "https://nha.gov.in/img/resources/HBP-2.2-manual.pdf"
        )
    ]:
        key = (procedure["code"], scheme)

        if key in existing:
            rows.append(existing[key])
        else:
            rows.append({
                "procedure_code": procedure["code"],
                "scheme": scheme,
                "rate_inr": "not found",
                "source_name": source,
                "source_url": url,
                "source_year": year
            })

with open(benchmark_file, "w", encoding="utf-8-sig", newline="") as f:
    writer = csv.DictWriter(f, fieldnames=fields)
    writer.writeheader()
    writer.writerows(rows)

print(f"Created {len(rows)} benchmark entries.")
print(f"Preserved {sum(1 for r in rows if r['rate_inr'] != 'not found')} populated rates.")