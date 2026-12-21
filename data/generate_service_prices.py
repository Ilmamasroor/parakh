import csv, random

random.seed(42)

with open("data/facilities.csv", encoding="utf-8-sig", newline="") as f:
    facilities = list(csv.DictReader(f))

with open("data/procedures.csv", encoding="utf-8-sig", newline="") as f:
    procedures = list(csv.DictReader(f))

# Synthetic demo base prices (INR), not official rates
base = {
    "CONSULT_GENMED":300, "CONSULT_ORTHO":400, "CONSULT_CARDIO":500,
    "CONSULT_OBGYN":400, "CONSULT_PEDS":350, "CONSULT_ENT":350,
    "CONSULT_OPHTH":350, "CONSULT_DERM":400,
    "CBC":400, "LFT":700, "KFT":600, "LIPID":600, "HBA1C":500,
    "XRAY_CHEST":700, "XRAY_KNEE":700, "ECG":400, "ECHO":1800,
    "USG_ABDOMEN":1500, "CT_HEAD":3500, "MRI_KNEE":6000,
    "MRI_BRAIN":7000, "NORMAL_DELIVERY":18000, "C_SECTION":45000,
    "CATARACT":18000, "APPENDECTOMY":35000, "HERNIA_REPAIR":40000,
    "GALLBLADDER_LAP":50000, "TONSILLECTOMY":25000,
    "KNEE_REPLACEMENT":120000, "ANGIOGRAPHY":12000,
    "ANGIOPLASTY":100000, "DIALYSIS_SESSION":2500
}

multipliers = {
    "GOVT":0.65, "TRUST":0.85,
    "PRIVATE_STANDARD":1.0, "PRIVATE_PREMIUM":1.35
}
city_factor = {"Bhopal":1.0, "Vidisha":0.9, "Sehore":0.9}
room_addon = {"GENERAL":0, "SEMI_PRIVATE":1500, "PRIVATE":3000}

rows = []

for facility in facilities:
    ftype = facility["type"].upper()

    if ftype == "DIAGNOSTIC":
        eligible = [p for p in procedures if p["code"] in base and
                    (p["code"] in ["CBC","LFT","KFT","LIPID","HBA1C",
                    "XRAY_CHEST","XRAY_KNEE","ECG","ECHO","USG_ABDOMEN",
                    "CT_HEAD","MRI_KNEE","MRI_BRAIN"])]
    elif ftype == "CLINIC":
        eligible = [p for p in procedures if p["code"] in base and
                    (p["code"].startswith("CONSULT_") or p["code"] in
                    ["CBC","LFT","KFT","HBA1C","XRAY_CHEST","ECG","USG_ABDOMEN"])]
    else:
        eligible = procedures

    count = min(random.randint(8, 12), len(eligible))
    selected = random.sample(eligible, count)

    for p in selected:
        code = p["code"]
        stay = int(p.get("typical_stay_days") or 0)
        category = facility.get("category", "PRIVATE_STANDARD")
        multiplier = multipliers.get(category, 1.0)
        city = facility.get("city", "Bhopal")
        factor = city_factor.get(city, 1.0)

        room = random.choice(["GENERAL", "SEMI_PRIVATE", "PRIVATE"]) if stay > 0 else "NA"
        addon = room_addon.get(room, 0) * stay

        price = base[code] * multiplier * factor + addon
        price *= random.uniform(0.85, 1.15)

        low = max(100, round(price * 0.9 / 50) * 50)
        high = max(low, round(price * 1.1 / 50) * 50)

        rows.append({
            "facility_id": facility["id"],
            "procedure_code": code,
            "room_category": room,
            "price_low_inr": low,
            "price_high_inr": high,
            "available": "true",
            "synthetic": "true"
        })

fields = ["facility_id", "procedure_code", "room_category",
          "price_low_inr", "price_high_inr", "available", "synthetic"]

with open("data/service_prices.csv", "w", encoding="utf-8-sig", newline="") as f:
    writer = csv.DictWriter(f, fieldnames=fields)
    writer.writeheader()
    writer.writerows(rows)

print(f"Created {len(rows)} synthetic service price records.")
