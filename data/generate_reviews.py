import csv, random

random.seed(42)

with open("data/service_prices.csv", encoding="utf-8-sig", newline="") as f:
    prices = list(csv.DictReader(f))

with open("data/facilities.csv", encoding="utf-8-sig", newline="") as f:
    facilities = {x["id"]: x for x in csv.DictReader(f)}

comments = [
    "Synthetic demo review",
    "Sample feedback for testing",
    "Demo patient cost feedback",
    "Sample treatment expense record",
    "Synthetic estimate comparison"
]

rows = []

for i in range(150):
    item = random.choice(prices)
    facility = facilities[item["facility_id"]]

    low = int(item["price_low_inr"])
    high = int(item["price_high_inr"])
    mid = (low + high) / 2

    actual = round(mid * random.uniform(0.85, 1.15))
    city_tier = "TIER_2" if facility["city"] == "Bhopal" else "TIER_3"

    rows.append({
        "procedure_code": item["procedure_code"],
        "hospital_category": facility["category"],
        "city_tier": city_tier,
        "room_category": item["room_category"],
        "actual_total_inr": actual,
        "rating": random.randint(3, 5),
        "comment": random.choice(comments),
        "synthetic": "true"
    })

fields = [
    "procedure_code", "hospital_category", "city_tier",
    "room_category", "actual_total_inr", "rating",
    "comment", "synthetic"
]

with open("data/seed_reviews.csv", "w", encoding="utf-8-sig", newline="") as f:
    writer = csv.DictWriter(f, fieldnames=fields)
    writer.writeheader()
    writer.writerows(rows)

print(f"Created {len(rows)} synthetic review records.")
