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

ET_E27, ET_G27, RED27, BOL27 = 0.1065, 0.7457, 628.69, 0.601
CHECKED = "stand 13-12-2026"

def electricity(name, dynamic, fixed_per_year, unit_price=0.27, markup=0.0, tibber=False, year=YEAR, note=""):
    et, red = (ET_E, RED) if year == 2026 else (ET_E27, RED27)
    return row("stroom", name, year, is_dynamic=dynamic, supports_tibber=tibber, unit_price=unit_price,
               dynamic_markup=markup if dynamic else 0.0, energy_tax_per_unit=et if dynamic else 0.0,
               fixed_per_year=fixed_per_year, grid_per_year=GRID_E, reduction_per_year=red, note=note)

def gas(name, dynamic, fixed_per_year, unit_price=1.38, markup=0.0, year=YEAR, note=""):
    et = ET_G if year == 2026 else ET_G27
    return row("gas", name, year, is_dynamic=dynamic, unit_price=unit_price, dynamic_markup=markup if dynamic else 0.0,
               energy_tax_per_unit=et if dynamic else 0.0, fixed_per_year=fixed_per_year, grid_per_year=GRID_G, note=note)

def water(name, per_m3, fixed, year=YEAR, note=""):
    return row("water", name, year, unit_price=per_m3, extra_tax_per_unit=BOL if year == 2026 else BOL27,
               fixed_per_year=fixed, note=note)

AFLEVERSET = "De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0."
def heat(name, note):
    return row("warmte", name, 2026, unit_price=40.97, fixed_per_year=615.66, meter_per_year=33.73, rent_per_year=178.51,
               note=note + " " + AFLEVERSET)

# Bronnen (incl. btw; variabele contracten: prijs per kWh/m³ incl. energiebelasting, vaste leveringskosten per jaar):
# - dynamisch: inkoopvergoeding en vaste kosten van Frank Energie (vergelijking april 2026), ANWB (stroomvoorspeller.nl),
#   Tibber (keuze.nl, juli 2026; gas via zonneplan.nl). Opslag 2027 nog niet bekend: gelijk aan 2026.
# - variabel: keuze.nl 11-12-2026 (Vattenfall, Eneco, Budget), mijnenergierapport.nl (Greenchoice, vaste kosten Eneco en
#   Budget), Essent (2026 en per 1-1-2027), selectra.nl (Vandebron, november 2026).
# - water 2026: Vewin Tarievenoverzicht 2026 (excl. btw, hier × 1,09); 2027: aandeelhoudersbesluiten (h2owaternetwerk.nl).
# - warmte 2026: Ennatuurlijk-tarievenblad en keuze.nl (Vattenfall, Eneco en Ennatuurlijk rekenen het ACM-maximum).
#   Warmte 2027: de leveranciers hebben hun tarieven nog niet gepubliceerd, dus geen 2027-rijen.
DYN = "Dynamisch: marktprijs + opslag + energiebelasting."
DYN_G = "Dynamisch: dagprijs + opslag + energiebelasting."
SALDEREN_2027 = ("Vanaf 2027 geen salderen meer: teruglevering levert de beursprijs per kwartier op, zonder energiebelasting "
                 "(bij een negatieve prijs kost terugleveren geld). Netbeheerkosten 2027: controleer je netbeheerder.")
OPSLAG27 = "Opslag en vaste kosten 2027 nog niet bekend: gelijk aan 2026."
VAR = f"Variabel tarief incl. energiebelasting ({CHECKED}); het tarief kan per maand wijzigen, controleer je rekening."

dynamic_e = [("Tibber", 0.0198, 71.88, True), ("Frank Energie", 0.0182, 87.00, False),
             ("ANWB Energie", 0.0180, 102.00, False), ("Zonneplan", 0.0200, 75.00, False)]
variable_e = [("Vattenfall", 0.324, 107.88), ("Eneco", 0.368, 131.88), ("Essent", 0.31092, 125.88),
              ("Greenchoice", 0.26627, 127.05), ("Budget Energie", 0.427, 119.88), ("Vandebron", 0.3977, 125.91)]
dynamic_g = [("Tibber", 0.0749, 71.88), ("Frank Energie", 0.0799, 87.00), ("ANWB Energie", 0.0591, 102.00)]
variable_g = [("Vattenfall", 1.73, 95.88), ("Eneco", 1.97, 107.88), ("Essent", 1.49963, 75.84),
              ("Greenchoice", 1.47004, 114.95), ("Budget Energie", 1.95, 119.88)]

rows = []
for n, m, f, t in dynamic_e: rows.append(electricity(n, True, f, markup=m, tibber=t, note=DYN))
for n, p, f in variable_e: rows.append(electricity(n, False, f, unit_price=p, note=VAR))
for n, m, f in dynamic_g: rows.append(gas(n, True, f, markup=m, note=DYN_G))
for n, p, f in variable_g: rows.append(gas(n, False, f, unit_price=p, note=VAR))
W26 = "Tarieven 2026 (Vewin), incl. 9% btw."
for n, p, f in [("Vitens", 1.34, 56.68), ("Dunea", 1.58, 98.55), ("WML", 1.31, 118.92), ("Brabant Water", 1.0355, 95.75),
                ("Evides", 1.3298, 101.05), ("Oasen", 1.199, 114.07), ("PWN", 1.9838, 97.12), ("Waternet", 1.2862, 98.70),
                ("Waterbedrijf Groningen", 1.2644, 107.62), ("WMD Drinkwater", 1.2426, 132.86)]:
    rows.append(water(n, p, f, note=W26))
rows += [heat(n, "Tarief 2026 van " + n + " (gelijk aan het ACM-maximum).") for n in ["Ennatuurlijk", "Vattenfall", "Eneco"]]
rows += [heat(n, "Tarief 2026: niet bij " + n + " zelf gecontroleerd (ACM-maximum); controleer je rekening.") for n in ["HVC", "Firan"]]

# 2027
for n, m, f, t in dynamic_e:
    rows.append(electricity(n, True, f, markup=m, tibber=t, year=2027, note=DYN + " " + OPSLAG27 + " " + SALDEREN_2027))
rows.append(electricity("Essent", False, 131.88, unit_price=0.38321, year=2027,
                        note="Variabel tarief per 1-1-2027 van Essent, incl. energiebelasting. " + SALDEREN_2027))
for n, m, f in dynamic_g:
    rows.append(gas(n, True, f, markup=m, year=2027, note=DYN_G + " " + OPSLAG27))
rows.append(gas("Essent", False, 87.84, unit_price=1.87588, year=2027, note="Variabel tarief per 1-1-2027 van Essent, incl. energiebelasting."))
W27 = "Tarieven 2027 van het waterbedrijf, incl. 9% btw. Belasting op leidingwater 2027 nog een verwachting (€ 0,551 excl. btw)."
for n, p, f in [("Vitens", 1.38, 58.53), ("Dunea", 1.71, 109.46), ("Brabant Water", 1.08, 95.75), ("Evides", 1.43, 108.92),
                ("Oasen", 1.383, 114.07), ("PWN", 2.04, 100.30), ("Waternet", 1.5805, 97.12),
                ("Waterbedrijf Groningen", 1.3298, 112.73), ("WMD Drinkwater", 1.3625, 145.48)]:
    rows.append(water(n, p, f, year=2027, note=W27))
rows.append(row("warmte", "Ennatuurlijk", 2027, unit_price=59.31, fixed_per_year=683.95, meter_per_year=35.51, rent_per_year=184.08,
                note="Tarief 2027 van Ennatuurlijk (brief december 2026), incl. btw. " + AFLEVERSET))

def slug(s): return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")
order = {}
for r in rows:
    k = (r["utility"], r["name"])
    order.setdefault(r["utility"], [])
    if r["name"] not in order[r["utility"]]: order[r["utility"]].append(r["name"])
    r["sort"] = order[r["utility"]].index(r["name"])
    r["id"] = f'{r["utility"]}:{slug(r["name"])}:{r["year"]}'

assert len(rows) == 52 and len({r["id"] for r in rows}) == 52, len(rows)
cols = ["id", "utility", "name", "year", "is_dynamic", "supports_tibber", "unit_price", "dynamic_markup", "energy_tax_per_unit",
        "extra_tax_per_unit", "fixed_per_year", "grid_per_year", "meter_per_year", "rent_per_year", "reduction_per_year", "note", "sort"]
def lit(v):
    if isinstance(v, bool): return "true" if v else "false"
    if isinstance(v, (int, float)): return repr(v)
    return "'" + str(v).replace("'", "''") + "'"
lines = [f"({', '.join(lit(r[c]) for c in cols)})" for r in rows]
# Bijwerken naar de opgezochte tarieven: alleen rijen die nog precies de vorige seedwaarden hebben (dus niet in het
# beheer aangepast). De vorige seedwaarden staan in supabase/catalog-previous.json (de lijst van vóór deze wijziging).
VALS = ["is_dynamic", "supports_tibber", "unit_price", "dynamic_markup", "energy_tax_per_unit", "extra_tax_per_unit",
        "fixed_per_year", "grid_per_year", "meter_per_year", "rent_per_year", "reduction_per_year", "note", "sort"]
prev_path = ROOT / "supabase/catalog-previous.json"
prev = {r["id"]: r for r in json.loads(prev_path.read_text())} if prev_path.exists() else {}
upd = []
for r in rows:
    o = prev.get(r["id"])
    if not o or all(o.get(c) == r[c] for c in VALS): continue
    sets = ", ".join(f"{c} = {lit(r[c])}" for c in VALS)
    cond = " and ".join(f"{c} = {lit(o[c])}" for c in VALS if c not in ("sort",))
    upd.append(f"update public.standr_catalog set {sets}\n where id = {lit(r['id'])} and {cond};")
new_ids = [r for r in rows if prev and r["id"] not in prev]
react = [f"update public.standr_catalog set {', '.join(f'{c} = {lit(r[c])}' for c in VALS)}, active = true\n where id = {lit(r['id'])} and not active;" for r in new_ids]
gone = [i for i in prev if i not in {r["id"] for r in rows}]
deact = [f"update public.standr_catalog set active = false where id = {lit(i)} and note = {lit(prev[i]['note'])};" for i in gone]
sql = ("-- Gegenereerd door tools/make_catalog_seed.py. Niet met de hand wijzigen.\n"
       "-- Nieuwe rijen erbij (bestaande worden niet overschreven); daarna alleen ongewijzigde rijen bijwerken.\n"
       f"insert into public.standr_catalog ({', '.join(cols)}) values\n" + ",\n".join(lines) + "\non conflict (id) do nothing;\n"
       "\n-- Opgezochte tarieven (stand 13-12-2026): alleen rijen die nog de vorige seedwaarden hebben.\n"
       + "\n".join(upd) + "\n"
       "\n-- Niet meer in de lijst (bv. warmte 2027: leveranciers hebben nog geen tarieven): uitzetten, alleen als ongewijzigd.\n"
       + "\n".join(deact) + "\n"
       "\n-- Nieuw in de lijst maar eerder uitgezet (bv. warmte 2027 zodra de leverancier publiceert): weer aanzetten.\n"
       + "\n".join(react) + "\n")
(ROOT / "supabase/catalog-seed.sql").write_text(sql)
(ROOT / "supabase/catalog.json").write_text(json.dumps(rows, ensure_ascii=False, indent=1) + "\n")
print(len(rows), "rijen")
