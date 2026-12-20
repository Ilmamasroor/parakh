import csv

with open("data/procedures.csv", encoding="utf-8-sig", newline="") as f:
    procedures = list(csv.DictReader(f))

rows = []
for p in procedures:
    for scheme, source, year, url in [
        ("CGHS", "CGHS Revised Rate List 2025", "2025",
         "https://dtl.gov.in/WriteReadData/userfiles/file/CGHS%20rate%20list%202025_merged.pdf"),
        ("PM-JAY", "NHA HBP 2.2 Manual", "2021",
         "https://nha.gov.in/img/resources/HBP-2.2-manual.pdf")
    ]:
        rows.append({
            "procedure_code": p["code"],
            "scheme": scheme,
            "rate_inr": "not found",
            "source_name": source,
            "source_url": url,
            "source_year": year
        })

fields = ["procedure_code", "scheme", "rate_inr", "source_name", "source_url", "source_year"]

with open("data/benchmark_rates.csv", "w", encoding="utf-8-sig", newline="") as f:
    writer = csv.DictWriter(f, fieldnames=fields)
    writer.writeheader()
    writer.writerows(rows)

print(f"Created {len(rows)} benchmark entries. Rates awaiting exact verification.")
