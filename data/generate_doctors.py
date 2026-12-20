import csv, random

random.seed(42)

with open("data/facilities.csv", encoding="utf-8-sig", newline="") as f:
    facilities = list(csv.DictReader(f))

first_names = ["Aarav", "Vivaan", "Aditya", "Rohan", "Karan", "Ananya", "Priya", "Neha", "Aisha", "Kavita", "Rahul", "Amit", "Sana", "Meera", "Arjun"]
last_names = ["Sharma", "Verma", "Khan", "Patel", "Jain", "Singh", "Gupta", "Ansari", "Mishra", "Yadav"]
qualifications = ["MBBS", "MBBS, MD", "MBBS, MS", "MBBS, DNB"]
days = ["Mon-Fri", "Mon-Sat", "Tue-Sun", "Mon, Wed, Fri"]
times = ["09:00-13:00", "10:00-14:00", "16:00-20:00", "17:00-21:00"]

rows = []
doctor_id = 1

for facility in facilities:
    if facility.get("type", "").upper() != "HOSPITAL":
        continue

    specialties = [s.strip() for s in facility.get("specialties", "").split(",") if s.strip()]
    if not specialties:
        specialties = ["General Medicine"]

    for _ in range(random.randint(2, 4)):
        rows.append({
            "id": f"D{doctor_id:04d}",
            "facility_id": facility["id"],
            "name": f"Dr. {random.choice(first_names)} {random.choice(last_names)}",
            "specialty": random.choice(specialties),
            "qualification": random.choice(qualifications),
            "opd_days": random.choice(days),
            "opd_time": random.choice(times),
            "consult_fee_inr": random.choice([200, 250, 300, 400, 500, 600]),
            "languages": "Hindi,English",
            "synthetic": "true"
        })
        doctor_id += 1

fields = ["id", "facility_id", "name", "specialty", "qualification", "opd_days", "opd_time", "consult_fee_inr", "languages", "synthetic"]

with open("data/doctors.csv", "w", encoding="utf-8-sig", newline="") as f:
    writer = csv.DictWriter(f, fieldnames=fields)
    writer.writeheader()
    writer.writerows(rows)

print(f"Created {len(rows)} synthetic doctor records.")
