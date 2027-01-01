"""Builds app/src/main/assets/foods.tsv from Israel's national nutrition database.

Source: Ministry of Health, https://data.gov.il/dataset/nutrition-database (open licence).
Run from the project folder: python3 tools/build_food_table.py
"""
import json
import urllib.parse
import urllib.request

API = "https://data.gov.il/api/3/action/datastore_search"
FOODS, WEIGHTS, UNITS = (
    "c3cb0630-0650-46c1-a068-82d575c094b2",
    "755d28c0-75f7-40e1-9c8c-ecdd106f9b2d",
    "98fb46fe-e8de-4067-94d2-b0a8ea4269da",
)
OUT = "app/src/main/assets/foods.tsv"


def rows(resource, fields=None):
    query = {"resource_id": resource, "limit": 32000}
    if fields:
        query["fields"] = fields
    with urllib.request.urlopen(f"{API}?{urllib.parse.urlencode(query)}", timeout=60) as r:
        result = json.load(r)["result"]
    assert len(result["records"]) == result["total"], "incomplete answer"
    return result["records"]


def clean(text):
    return " ".join(str(text).split())


unit_names = {u["smlmida"]: clean(u["shmmida"]) for u in rows(UNITS)}
weights = {}
for w in rows(WEIGHTS):
    name, grams = unit_names.get(w["mida"]), float(w["mishkal"] or 0)
    if name and name != "גרמים" and 0 < grams <= 2000 and not set(name) & set(":;"):
        weights.setdefault(w["mmitzrach"], {})[name] = grams

lines = []
for f in rows(FOODS, "Code,smlmitzrach,shmmitzrach,protein,total_fat,carbohydrates,food_energy"):
    units = weights.get(str(f["Code"])) or weights.get(str(f["smlmitzrach"])) or {}
    values = [f["food_energy"], f["protein"], f["carbohydrates"], f["total_fat"]]
    cells = ["" if v is None else f"{float(v):g}" for v in values]
    lines.append("\t".join([str(f["Code"]), clean(f["shmmitzrach"]), *cells, ";".join(f"{n}:{g:g}" for n, g in units.items())]))
with open(OUT, "w", encoding="utf-8", newline="\n") as out:
    out.write("\n".join(sorted(lines, key=lambda x: int(x.split("\t")[0]))) + "\n")
print(len(lines), "foods,", sum(1 for x in lines if not x.endswith("\t")), "with unit weights")
