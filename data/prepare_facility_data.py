import csv
import random
from pathlib import Path

random.seed(42)
DATA = Path("data")

def read_csv(name):
    with open(DATA / name, encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))

def write_csv(name, fields, rows):
    with open(DATA / name, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)

specialties = read_csv("specialties.csv")
codes = [s["code"] for s in specialties]
facilities = read_csv("facilities.csv")

def find_code(*terms):
    for code in codes:
        if any(term in code.upper() for term in terms):
            return code
    return None

genmed = find_code("GENMED") or codes[0]
ortho = find_code("ORTHO")
cardio = find_code("CARDIO")
obgyn = find_code("OBGYN", "GYNA")
peds = find_code("PEDS", "PAED")
ophth = find_code("OPHTH", "EYE")
ent = find_code("ENT")
derm = find_code("DERM")
neuro = find_code("NEURO")
radiology = find_code("RADIO")
pathology = find_code("PATH")

id_map = {}
for number, facility in enumerate(facilities, start=1):
    old_id = facility["id"]
    id_map[old_id] = str(number)
    facility["id"] = str(number)

    name = facility["name"].lower()
    ftype = facility["type"].upper()

    # Category assignment based on facility name
    if any(x in name for x in [
        "esi", "hamidia", "gandhi medical", "sultania",
        "aiims", "government", "govt", "district hospital"
    ]):
        facility["category"] = "GOVT"
    elif any(x in name for x in [
        "trust", "charitable", "mission", "seva", "foundation"
    ]):
        facility["category"] = "TRUST"
    elif any(x in name for x in [
        "bansal", "apollo", "chirayu", "premium", "narmada"
    ]):
        facility["category"] = "PRIVATE_PREMIUM"
    else:
        facility["category"] = "PRIVATE_STANDARD"

    # Assign relevant specialty codes to each facility
    assigned = []

    if any(x in name for x in ["orth", "bone", "joint"]):
        assigned.append(ortho)
    if any(x in name for x in ["heart", "cardiac", "cardio"]):
        assigned.append(cardio)
    if any(x in name for x in ["eye", "ophthal", "vision"]):
        assigned.append(ophth)
    if any(x in name for x in ["maternity", "women", "gynec", "obstetric"]):
        assigned.append(obgyn)
    if any(x in name for x in ["child", "pediatric", "paediatric"]):
        assigned.append(peds)
    if any(x in name for x in ["ent", "ear", "nose", "throat"]):
        assigned.append(ent)
    if any(x in name for x in ["skin", "derma"]):
        assigned.append(derm)
    if any(x in name for x in ["neuro", "brain"]):
        assigned.append(neuro)

    if ftype == "DIAGNOSTIC":
        assigned += [x for x in [radiology, pathology] if x]
    elif ftype == "CLINIC":
        assigned.append(genmed)
    else:
        # General hospitals offer a broader demo specialty set
        assigned += [x for x in [genmed, ortho, cardio, obgyn, peds] if x]

    assigned = list(dict.fromkeys(x for x in assigned if x))
    facility["specialties"] = ";".join(assigned)

    # Explicitly synthetic demo flag; not verified empanelment
    facility["pmjayEmpanelled"] = (
        "true" if number % 7 == 0 else "false"
    )

fields = list(facilities[0].keys())
write_csv("facilities.csv", fields, facilities)

print("Facilities updated:", len(facilities))
print("Numeric IDs:", facilities[0]["id"], "to", facilities[-1]["id"])
print("Old-to-new ID mappings:", len(id_map))
print("Categories:", {
    c: sum(x["category"] == c for x in facilities)
    for c in ["GOVT", "TRUST", "PRIVATE_STANDARD", "PRIVATE_PREMIUM"]
})
print("Synthetic PM-JAY demo flags:", sum(
    x["pmjayEmpanelled"] == "true" for x in facilities
))
