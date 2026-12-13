#!/usr/bin/env python3
"""Maakt supabase/catalog-seed.sql en supabase/catalog.json uit de ingebouwde tarieven van de iOS-app
(Shared/Model/Catalog.swift, handmatig overgezet; zelfde getallen en teksten). Draai na een wijziging in Catalog.swift.

De seed gebruikt `on conflict (id) do nothing`: bestaande rijen (ook die het beheer later aanpast) worden nooit
overschreven. Een tarief wijzigen op de server gaat via het beheer of een aparte update, niet via deze seed."""
import json, pathlib, re

ROOT = pathlib.Path(__file__).resolve().parent.parent
YEAR = 2026
ET_E, ET_G, RED, BOL = 0.1108, 0.7267, 628.96, 0.477
GRID_E, GRID_G = 462.0, 262.0
BOL_2027 = 0.601
AFLEVERSET = "De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0."

def row(utility, name, year=YEAR, **kw):
    r = dict(utility=utility, name=name, year=year, is_dynamic=False, supports_tibber=False, unit_price=0.0,
             dynamic_markup=0.0, energy_tax_per_unit=0.0, extra_tax_per_unit=0.0, fixed_per_year=0.0, grid_per_year=0.0,
             meter_per_year=0.0, rent_per_year=0.0, reduction_per_year=0.0, note="")
    r.update(kw)
    for k in list(r):
        if isinstance(r[k], float):
            r[k] = round(r[k], 6)
    return r

def electricity(name, dynamic, fixed_per_month, tibber=False, unit_price=0.27):
    return row("stroom", name, is_dynamic=dynamic, supports_tibber=tibber, unit_price=unit_price,
               dynamic_markup=0.0242 if dynamic else 0.0, energy_tax_per_unit=ET_E if dynamic else 0.0,
               fixed_per_year=fixed_per_month * 12, grid_per_year=GRID_E, reduction_per_year=RED,
               note="Dynamisch: marktprijs + opslag + energiebelasting." if dynamic else "Vast of variabel tarief: controleer je contract.")

def gas(name, dynamic, fixed_per_month, unit_price=1.38):
    return row("gas", name, is_dynamic=dynamic, unit_price=unit_price, dynamic_markup=0.09 if dynamic else 0.0,
               energy_tax_per_unit=ET_G if dynamic else 0.0, fixed_per_year=fixed_per_month * 12, grid_per_year=GRID_G,
               note="Dynamisch: dagprijs + opslag + energiebelasting." if dynamic else "Controleer je contract.")

def water(name, per_m3, fixed, note="Tarieven 2026"):
    return row("water", name, unit_price=per_m3, extra_tax_per_unit=BOL, fixed_per_year=fixed, note=note)

def heat(name, year):
    if year == 2027:
        return row("warmte", name, 2027, unit_price=59.31, fixed_per_year=671.89, meter_per_year=36.81, rent_per_year=194.83,
                   note="ACM-maximum 2027, controleer Mijn Warmte bij je leverancier. " + AFLEVERSET)
    return row("warmte", name, 2026, unit_price=40.97, fixed_per_year=615.66, meter_per_year=33.73, rent_per_year=178.51,
               note="ACM-maximum 2026. " + AFLEVERSET)

CTR = "Controleer de tarieven op je rekening."
rows = [
    electricity("Tibber", True, 5.99, tibber=True), electricity("Frank Energie", True, 4.99),
    electricity("ANWB Energie", True, 5.99), electricity("Zonneplan", True, 6.25),
    electricity("Vattenfall", False, 7.00), electricity("Eneco", False, 7.50), electricity("Essent", False, 7.25),
    electricity("Greenchoice", False, 7.00), electricity("Budget Energie", False, 6.50), electricity("Vandebron", False, 8.00),
    gas("Tibber", True, 5.99), gas("Frank Energie", True, 4.99), gas("ANWB Energie", True, 5.99),
    gas("Vattenfall", False, 7.00), gas("Eneco", False, 7.50), gas("Essent", False, 7.25),
    gas("Greenchoice", False, 7.00), gas("Budget Energie", False, 6.50),
    water("Vitens", 1.34, 56.68), water("Dunea", 1.58, 98.55),
    water("WML", 1.28, 90.00, "Controleer het vastrecht op je rekening."),
    water("Brabant Water", 1.20, 75.00, CTR), water("Evides", 1.45, 80.00, CTR), water("Oasen", 1.40, 80.00, CTR),
    water("PWN", 1.75, 75.00, CTR), water("Waternet", 1.40, 70.00, CTR),
    water("Waterbedrijf Groningen", 1.05, 80.00, CTR), water("WMD Drinkwater", 1.10, 105.00, CTR),
    row("water", "Vitens", 2027, unit_price=1.38, extra_tax_per_unit=BOL_2027, fixed_per_year=58.53,
        note="Tarieven 2027 van Vitens. De belasting op leidingwater 2027 is nog een verwachting (€ 0,551 excl. btw)."),
]
for y in (2026, 2027):
    rows += [heat(n, y) for n in ["Ennatuurlijk", "Vattenfall", "Eneco", "HVC", "Firan"]]

# Tibber 2027 (bron: Tibber-helpcentrum, bedragen incl. 21% btw). Netbeheer 2027 en de opslag van Tibber zijn nog
# niet bekend: die blijven op 2026 staan. Salderen stopt op 1 januari 2027.
SALDEREN_2027 = ("Vanaf 2027 geen salderen meer: teruglevering levert de beursprijs per kwartier op, zonder energiebelasting "
                 "(bij een negatieve prijs kost terugleveren geld). Netbeheerkosten 2027: controleer je netbeheerder.")
rows += [
    row("stroom", "Tibber", 2027, is_dynamic=True, supports_tibber=True, unit_price=0.27, dynamic_markup=0.0242,
        energy_tax_per_unit=0.1065, fixed_per_year=5.99 * 12, grid_per_year=GRID_E, reduction_per_year=628.69,
        note="Dynamisch: marktprijs + opslag + energiebelasting 2027. " + SALDEREN_2027),
    row("gas", "Tibber", 2027, is_dynamic=True, unit_price=1.38, dynamic_markup=0.09, energy_tax_per_unit=0.7457,
        fixed_per_year=5.99 * 12, grid_per_year=GRID_G,
        note="Dynamisch: dagprijs + opslag + energiebelasting 2027. Netbeheerkosten 2027: controleer je netbeheerder."),
]

def slug(s): return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")
order = {}
for r in rows:
    k = (r["utility"], r["name"])
    order.setdefault(r["utility"], [])
    if r["name"] not in order[r["utility"]]: order[r["utility"]].append(r["name"])
    r["sort"] = order[r["utility"]].index(r["name"])
    r["id"] = f'{r["utility"]}:{slug(r["name"])}:{r["year"]}'

assert len(rows) == 41 and len({r["id"] for r in rows}) == 41, len(rows)
cols = ["id", "utility", "name", "year", "is_dynamic", "supports_tibber", "unit_price", "dynamic_markup", "energy_tax_per_unit",
        "extra_tax_per_unit", "fixed_per_year", "grid_per_year", "meter_per_year", "rent_per_year", "reduction_per_year", "note", "sort"]
def lit(v):
    if isinstance(v, bool): return "true" if v else "false"
    if isinstance(v, (int, float)): return repr(v)
    return "'" + str(v).replace("'", "''") + "'"
lines = [f"({', '.join(lit(r[c]) for c in cols)})" for r in rows]
sql = ("-- Gegenereerd door tools/make_catalog_seed.py uit de ingebouwde tarieven van de apps. Niet met de hand wijzigen.\n"
       "-- Bestaande rijen worden nooit overschreven (on conflict do nothing).\n"
       f"insert into public.standr_catalog ({', '.join(cols)}) values\n" + ",\n".join(lines) + "\non conflict (id) do nothing;\n"
       "\n-- Correctie energiebelasting gas 2026 (0,7268 -> 0,7267 per m3, bron Tibber). Alleen rijen die nog de oude\n"
       "-- waarde hebben; een tarief dat in het beheer is aangepast blijft staan.\n"
       "update public.standr_catalog set energy_tax_per_unit = 0.7267\n"
       " where utility = 'gas' and year = 2026 and energy_tax_per_unit = 0.7268;\n")
(ROOT / "supabase/catalog-seed.sql").write_text(sql)
(ROOT / "supabase/catalog.json").write_text(json.dumps(rows, ensure_ascii=False, indent=1) + "\n")
print(len(rows), "rijen")
