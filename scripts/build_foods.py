"""Rebuild the compact, offline USDA index. Input is the original April 2018 ZIP."""
import csv
import hashlib
import io
import re
import sys
import zipfile
from collections import defaultdict
from pathlib import Path

SHA256 = "b80817294b8850530aaedf2e515c02593b1824f763a0ff356e5c2081643e6fd0"
# Friendly names for common staples, in quick-pick and search order. IDs are FDC IDs.
PICKS = {
    173944: "Banana", 171287: "Egg, whole", 171688: "Apple, with skin",
    170894: "Greek yogurt, plain nonfat", 173904: "Rolled oats, dry",
    171477: "Chicken breast, roasted", 168878: "White rice, cooked",
    172688: "Whole wheat bread", 171705: "Avocado", 171890: "Coffee, black",
    171711: "Blueberries", 172470: "Peanut butter, smooth, unsalted",
    171267: "Milk, 2%", 175168: "Atlantic salmon, farmed, cooked",
    170379: "Broccoli, raw", 170567: "Almonds", 171265: "Whole milk",
    173424: "Egg, hard-boiled", 172187: "Eggs, scrambled", 173905: "Oatmeal, cooked with water",
    169704: "Brown rice, cooked", 171413: "Olive oil", 172475: "Firm tofu, raw",
    168917: "Quinoa, cooked", 173757: "Chickpeas, boiled", 168462: "Spinach, raw",
    173735: "Black beans, boiled", 170457: "Tomato, raw", 172421: "Lentils, boiled",
    174924: "White bread", 171304: "Greek yogurt, plain whole milk",
    169097: "Orange", 167762: "Strawberries", 170393: "Carrots, raw",
    168928: "Pasta, cooked", 170093: "Baked potato, with skin", 173414: "Cheddar cheese",
    174683: "Grapes", 168409: "Cucumber, with peel", 168483: "Sweet potato, baked, peeled",
    169098: "Orange juice", 169124: "Pineapple", 169655: "Sugar, granulated", 169640: "Honey",
    174031: "Ground beef, 90% lean, broiled", 172182: "Cottage cheese, 2%",
    172388: "Chicken thigh, roasted, meat only", 173410: "Butter, salted",
    171891: "Espresso",
}
# Prioritize familiar serving measures over "cup, mashed" and similar first rows.
PREFERRED = {
    173944: "medium", 171688: "medium", 171287: "large", 173424: "large", 172187: "large",
    171705: "avocado", 171890: "cup", 171477: "breast", 169097: "fruit", 170457: "medium", 170393: "medium",
    170093: "medium", 170567: "oz", 167762: "cup, halves", 172470: "tbsp",
}


def main(source):
    data = Path(source).read_bytes()
    if hashlib.sha256(data).hexdigest() != SHA256:
        sys.exit("Expected the USDA FoodData Central SR Legacy 2018-04 CSV ZIP.")
    archive = zipfile.ZipFile(io.BytesIO(data))

    def rows(name):
        member = next(n for n in archive.namelist() if n.endswith("/" + name + ".csv"))
        with archive.open(member) as binary:
            yield from csv.DictReader(io.TextIOWrapper(binary, encoding="utf-8-sig"))

    foods = {int(r["fdc_id"]): r["description"] for r in rows("food")}
    nutrients = defaultdict(dict)
    ids = ["1008", "1003", "1005", "1004", "1079"]
    for row in rows("food_nutrient"):
        if row["nutrient_id"] in ids:
            nutrients[int(row["fdc_id"])][row["nutrient_id"]] = row["amount"]
    portions = defaultdict(list)
    for row in rows("food_portion"):
        key = int(row["fdc_id"])
        name = row["modifier"].strip()
        weight = float(row["gram_weight"] or "0")
        quantity = float(row["amount"] or "0")
        if not name or not 0 < weight <= 10000 or name.startswith("NLEA"):
            continue
        name = re.sub(r'^(extra small|extra large|small|medium|large) \(.*', r'\1', name)
        if quantity != 1 and quantity > 0:
            name = f"{quantity:g} {name}"
        name = {
            "0.5 breast, bone and skin removed": "Half breast, boneless and skinless",
            "avocado, NS as to Florida or California": "Whole avocado",
            "0.5 fillet": "Half fillet",
            "0.5 cup": "Half cup",
            "0.33 cup": "Third cup",
            "0.25 cup": "Quarter cup",
        }.get(name, name)
        if len(name) > 65 or name.startswith("unit (yield"):
            continue
        portions[key].append((name, weight))
    path = Path(__file__).resolve().parents[1] / "app/src/main/assets/foods.tsv"
    count = 0
    with path.open("w", encoding="utf-8", newline="\n") as out:
        for key in list(PICKS) + sorted(foods.keys() - PICKS.keys(), key=lambda i: (len(foods[i]), i)):
            values = [nutrients[key].get(n, "") for n in ids]
            if not values[0]:
                continue
            name = PICKS.get(key, re.sub(r" \(Includes foods for USDA's Food Distribution Program\)", "", foods[key])).strip()
            parts = sorted(portions[key], key=lambda p: PREFERRED.get(key, "").lower() not in p[0].lower())
            cells = [str(key), name, *values]
            for label, weight in parts:
                cells.extend([label, f"{weight:g}"])
            assert all("\t" not in c and "\n" not in c for c in cells)
            out.write("\t".join(cells) + "\n")
            count += 1
    print(f"Indexed {count} foods with energy values.")


if __name__ == "__main__":
    main(sys.argv[1])
