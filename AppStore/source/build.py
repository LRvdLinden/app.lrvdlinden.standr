# Bouwt de App Store-screenshots van Standr (nl-NL) als HTML en rendert ze met Playwright.
# Nagebouwd uit de SwiftUI-code (App/Views) met neutrale voorbeelddata.
import asyncio, pathlib
from playwright.async_api import async_playwright

OUT = pathlib.Path("/home/claude/AppStore/screenshots/nl-NL")
SRC = pathlib.Path("/home/claude/appstore-src")

CSS = """
*{box-sizing:border-box;margin:0;padding:0}
html,body{width:VWpx;height:VHpx;overflow:hidden}
body{font-family:-apple-system,"SF Pro Text","Inter",system-ui,sans-serif;color:#121726;
 background:linear-gradient(160deg,#3651E8 0%,#2B3FB8 55%,#121726 100%);-webkit-font-smoothing:antialiased}
.wrap{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;padding:TOPpx 0 0}
h1{color:#fff;font-size:H1px;line-height:1.05;font-weight:800;letter-spacing:-.03em;text-align:center;padding:0 7%}
.sub{color:#D7DEFF;font-size:SUBpx;line-height:1.3;text-align:center;margin-top:10px;padding:0 9%}
.dev{position:relative;margin-top:GAPpx;width:DWpx;height:DHpx;border-radius:RADpx;background:#0B0E17;padding:BZpx;
 box-shadow:0 30px 60px rgba(0,0,0,.35)}
.dev.ipad{border-radius:IRADpx}
.dev.ipad .island{display:none}
.scr{width:100%;height:100%;border-radius:SRADpx;background:#F2F2F7;overflow:hidden;position:relative;font-size:13px}
.island{position:absolute;top:11px;left:50%;transform:translateX(-50%);width:96px;height:28px;border-radius:14px;background:#0B0E17;z-index:5}
.status{height:50px;display:flex;justify-content:space-between;align-items:center;padding:6px 26px 0 30px;font-weight:600;font-size:14px}
.body{padding:4px 16px 0}
.lt{font-size:32px;font-weight:800;letter-spacing:-.02em;margin:6px 2px 10px}
.card{background:#fff;border-radius:18px;padding:14px 16px;margin-bottom:12px}
.dark{background:#121726;color:#fff}
.muted{color:#6B7280}.small{font-size:12px}
.row{display:flex;justify-content:space-between;align-items:center}
.sec{font-size:13px;font-weight:600;color:#6B7280;margin:14px 4px 6px}
.ic{width:36px;height:36px;border-radius:10px;display:grid;place-items:center;font-weight:800;font-size:11px;flex:none}
.tab{position:absolute;left:10px;right:10px;bottom:22px;height:64px;border-radius:32px;background:rgba(255,255,255,.98);
 box-shadow:0 2px 12px rgba(0,0,0,.08);display:flex;justify-content:space-around;align-items:center;font-size:10px;font-weight:600;color:#121726}
.tab span{display:flex;flex-direction:column;align-items:center;gap:3px}.tab .on{color:#3651E8}
.tab i{width:22px;height:22px;border-radius:6px;border:2.2px solid currentColor;display:block}
.pos{color:#1F7A4D;font-weight:600}.neg{color:#B25E00;font-weight:600}
.pill{display:inline-flex;gap:2px;background:#ECEEF4;border-radius:999px;padding:3px}
.pill b{padding:6px 12px;border-radius:999px;font-size:12px;font-weight:600;color:#6B7280}
.pill b.on{background:#fff;color:#121726;box-shadow:0 1px 3px rgba(0,0,0,.12)}
.field{background:#fff;border-radius:12px;padding:13px 14px;display:flex;justify-content:space-between;font-size:15px}
.btn{background:#3651E8;color:#fff;text-align:center;font-weight:700;border-radius:14px;padding:14px;font-size:16px}
"""

def tabbar(active):
    names = ["Overzicht", "Insights", "Invullen", "Tarieven", "Instellingen"]
    return '<div class="tab">' + "".join(f'<span class="{"on" if n == active else ""}"><i></i>{n}</span>' for n in names) + "</div>"

def status():
    return '<div class="island"></div><div class="status"><span>9:41</span><span>●●● 100%</span></div>'

UT = {"stroom": ("kWh", "#EAF6DA", "#3F7A0B"), "water": ("m³", "#E3EEFB", "#1F63D1"),
      "warmte": ("GJ", "#FBE7DD", "#C24A15"), "gas": ("m³", "#F9E3FD", "#A020B8")}

def ut_row(k, name, sub, amount, line, cls):
    u, bg, fg = UT[k]
    return f'''<div class="card" style="padding:12px 14px"><div class="row" style="gap:12px">
<div class="ic" style="background:{bg};color:{fg}">{u}</div><div style="flex:1"><b style="font-size:15px">{name}</b>
<div class="muted small">{sub}</div></div><div style="text-align:right"><b style="font-size:15px">{amount}</b></div></div>
<div class="small {cls}" style="margin-top:8px">{line}</div></div>'''

def bars():
    p = [24,23,22,22,23,25,29,33,31,27,24,21,19,18,19,22,27,34,38,36,31,28,26,25]
    out = ""
    for i, v in enumerate(p):
        h = int((v - 14) * 3)
        c = "#121726" if i == 17 else ("#5DB47E" if v < 22 else ("#E0864A" if v > 31 else "#CBD3CF"))
        out += f'<div style="flex:1;height:{h}px;background:{c};border-radius:3px"></div>'
    return f'<div style="display:flex;align-items:flex-end;gap:3px;height:76px;margin-top:10px">{out}</div>'

def s_overzicht():
    return status() + f'''<div class="body"><div class="lt">Overzicht</div>
<div class="card dark"><div class="small" style="color:#B9C1D6">Kosten deze maand tot nu toe</div>
<div style="font-size:36px;font-weight:800;margin:4px 0">€ 116,04</div>
<div class="small" style="color:#B9C1D6">Prognose december € 325,99 · november € 301,12</div></div>
<div class="card"><div class="row"><b>Stroomprijs nu</b><span class="muted small">17:00</span></div>
<div style="font-size:26px;font-weight:800;margin-top:4px">€ 0,34 <span class="muted" style="font-size:13px;font-weight:500">per kWh, alles in</span></div>{bars()}</div>
<div class="sec">Per voorziening</div>
{ut_row("stroom","Stroom","Tibber · automatisch","€ 24,93","Geen jaarafrekening: elke maand werkelijk verbruik","muted")}
{ut_row("warmte","Stadsverwarming","Ennatuurlijk · meterstand","€ 84,01","Afrekening okt 2027: ~ € 80 terug","pos")}
</div>''' + tabbar("Overzicht")

def chart_svg(w=330, h=170):
    vals = [5.2,4.6,3.8,2.4,1.4,0.9,0.8,0.8,1.1,2.3,3.5,4.1]
    import math
    n = len(vals); mx = 6
    pts = [(28 + i * (w - 40) / (n - 1), 14 + (1 - v / mx) * (h - 40)) for i, v in enumerate(vals)]
    d = f"M{pts[0][0]:.1f},{pts[0][1]:.1f}"
    for i in range(n - 1):
        p0 = pts[i - 1] if i else pts[i]; p1 = pts[i]; p2 = pts[i + 1]; p3 = pts[i + 2] if i + 2 < n else p2
        c1 = (p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6)
        d += f" C{c1[0]:.1f},{c1[1]:.1f} {c2[0]:.1f},{c2[1]:.1f} {p2[0]:.1f},{p2[1]:.1f}"
    base = h - 26
    area = d + f" L{pts[-1][0]:.1f},{base} L{pts[0][0]:.1f},{base} Z"
    grid = "".join(f'<line x1="28" x2="{w-12}" y1="{14+(1-g/mx)*(h-40):.1f}" y2="{14+(1-g/mx)*(h-40):.1f}" stroke="#E3E5EC" stroke-dasharray="3 3"/>'
                   f'<text x="4" y="{18+(1-g/mx)*(h-40):.1f}" font-size="9" fill="#8A90A0">{g}</text>' for g in [0, 2, 4, 6])
    months = "".join(f'<text x="{28+i*(w-40)/(n-1):.1f}" y="{h-8}" font-size="9" fill="#8A90A0" text-anchor="middle">{m}</text>' for i, m in enumerate("JFMAMJJASOND"))
    sx, sy = pts[10]
    return f'''<svg width="100%" viewBox="0 0 {w} {h}"><defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1">
<stop offset="0" stop-color="#F2683A" stop-opacity=".35"/><stop offset="1" stop-color="#F2683A" stop-opacity="0"/></linearGradient></defs>
<text x="4" y="8" font-size="9" fill="#8A90A0">GJ</text>{grid}<path d="{area}" fill="url(#g)"/><path d="{d}" fill="none" stroke="#F2683A" stroke-width="2.2" stroke-linecap="round"/>
<line x1="{sx}" x2="{sx}" y1="10" y2="{base}" stroke="#9AA0AE" stroke-width="1"/><circle cx="{sx}" cy="{sy}" r="5" fill="#121726" stroke="#F2683A" stroke-width="2.2"/>{months}</svg>'''

def s_insights():
    pills = "".join(f'<b class="{"on" if x=="J" else ""}">{x}</b>' for x in "UDWMJ")
    return status() + f'''<div class="body"><div class="lt">Insights</div>
<div class="card" style="text-align:center"><b style="font-size:15px">Thuis</b><div style="margin:8px auto 0;display:inline-block;background:#F1F2F6;color:#C24A15;font-weight:600;border-radius:999px;padding:6px 14px;font-size:13px">Warmte ⌄</div>
<div class="row" style="margin-top:14px;text-align:left"><div><div style="font-size:22px;font-weight:800">Dit jaar</div><div class="muted small">november 2026</div></div>
<div style="color:#F2683A;font-size:24px;font-weight:800">3,5 <span style="font-size:14px;font-weight:500;color:#F2683A99">GJ</span></div></div>
<div style="margin-top:8px">{chart_svg()}</div>
<div class="pill" style="margin-top:8px">{pills}</div>
<div style="margin-top:8px"><div class="pill"><b class="on">Dit jaar</b><b>Vorig jaar</b><b>2 jaar</b></div></div></div>
<div class="sec">Per voorziening in 2026</div>
<div class="card"><div class="row"><span><b>Stadsverwarming</b><div class="muted small">31,8 GJ · Ennatuurlijk</div></span><b>€ 2.131,40</b></div></div>
</div>''' + tabbar("Insights")

def s_invullen():
    return status() + '''<div class="body"><div class="lt">Invullen</div>
<div class="pill" style="width:100%;display:flex"><b class="on" style="flex:1;text-align:center">Water</b><b style="flex:1;text-align:center">Warmte</b><b style="flex:1;text-align:center">Gas</b></div>
<div style="margin-top:12px" class="pill"><b class="on">Meterstand</b><b>Verbruik</b></div>
<div class="sec">Nieuwe meterstand</div>
<div class="field"><span>Stand</span><b>612,48 m³</b></div><div style="height:8px"></div>
<div class="field"><span>Datum</span><b>1 dec 2026</b></div><div style="height:8px"></div>
<div class="field"><span>Nieuwe meter</span><span style="width:46px;height:28px;border-radius:14px;background:#E3E5EC;display:inline-block"></span></div>
<div class="small muted" style="margin:8px 4px 14px">Vorige stand 604,08 m³ op 1 nov · verbruik 8,40 m³</div>
<div class="btn">Bewaar</div>
<div class="sec">Eerder ingevuld</div>
<div class="card" style="padding:0">
<div class="row" style="padding:12px 14px;border-bottom:1px solid #EEF0F4"><span>1 nov 2026<div class="muted small">Meterstand</div></span><b>604,08 m³</b></div>
<div class="row" style="padding:12px 14px"><span>1 okt 2026<div class="muted small">Meterstand</div></span><b>595,61 m³</b></div></div>
</div>''' + tabbar("Invullen")

def s_afrekening():
    rows = [("Kosten tot nu toe", "€ 1.311,52"), ("Prognose rest", "€ 828,74"), ("Termijnen (12 × € 185,00)", "€ 2.220,00")]
    r = "".join(f'<div class="row" style="padding:12px 0;border-bottom:1px solid #EEF0F4"><span>{a}</span><b>{b}</b></div>' for a, b in rows)
    return status() + f'''<div class="body"><div class="lt" style="font-size:28px">Jaarafrekening</div>
<div class="card" style="background:#E7F5EC"><div class="small" style="color:#1F7A4D;font-weight:600">Indicatie · Stadsverwarming</div>
<div style="font-size:30px;font-weight:800;color:#1F7A4D;margin:4px 0">~ € 80 terug</div>
<div class="small" style="color:#2F5E45">Afrekening oktober 2027 · periode 1 nov 2026 – 31 okt 2027</div></div>
<div class="card">{r}<div class="row" style="padding:12px 0 2px;font-weight:700"><span>Verschil</span><span class="pos">− € 80,26</span></div></div>
<div class="card"><div class="row"><b>Advies-termijnbedrag</b><b>€ 178,31</b></div>
<div class="muted small" style="margin-top:6px">Met dit bedrag per termijn kom je bij de afrekening ongeveer op nul uit.</div></div>
<div class="card"><div class="row"><b>Zekerheid</b><span class="muted">gemiddeld</span></div>
</div>
</div>''' + tabbar("Overzicht")

def s_leverancier():
    f = [("Naam", "Mijn warmtebedrijf"), ("Voorziening", "Stadsverwarming"), ("Jaar", "2027"), ("Prijs per GJ", "€ 59,31"),
         ("Vaste kosten per jaar", "€ 671,89"), ("Meetkosten per jaar", "€ 36,81"), ("Huur afleverset per jaar", "€ 194,83")]
    r = "".join(f'<div class="row" style="padding:12px 14px;border-bottom:1px solid #EEF0F4"><span>{a}</span><b>{b}</b></div>' for a, b in f)
    return status() + f'''<div class="body"><div class="row" style="margin:6px 2px 4px"><span style="color:#3651E8">Annuleer</span><b>Eigen leverancier</b><span style="color:#3651E8;font-weight:700">Bewaar</span></div>
<div class="sec">Leverancier</div><div class="card" style="padding:0">{r}</div>
<div class="sec">Eenmalige kosten</div>
<div class="card" style="padding:0"><div class="row" style="padding:12px 14px"><span>Watermeter vervangen<div class="muted small">Vitens · 4 mrt 2026</div></span><b>€ 174,40</b></div></div>
<div class="small muted" style="margin:6px 4px">Staat je leverancier er niet bij? Maak hem aan met al je kosten. Elk jaar zijn eigen tarieven.</div>
</div>''' + tabbar("Tarieven")

def s_welkom():
    return status() + '''<div class="body" style="padding-top:10px"><div class="muted small" style="font-weight:600">Stap 2 van 5</div>
<div class="lt" style="font-size:28px;margin-top:6px">Waar woon je?</div>
<div class="muted" style="font-size:14px;margin-bottom:14px">Standr zoekt je netbeheerder, waterbedrijf en warmtenet.</div>
<div class="field"><span>Postcode</span><b>1012 JS</b></div><div style="height:8px"></div>
<div class="field"><span>Huisnummer</span><b>1</b></div><div style="height:14px"></div>
<div class="btn">Zoek mijn adres</div>
<div class="card" style="margin-top:14px"><b>Dam 1, Amsterdam</b>
<div class="muted small" style="margin-top:6px">Netbeheerder: Liander<br>Waterbedrijf: Waternet</div></div>
<div class="small muted" style="margin:6px 4px">Adresgegevens komen van PDOK (Kadaster) en blijven op je apparaten. Je kunt deze stap ook overslaan.</div>
</div>'''

SHOTS = [("01_overzicht", "Wat kost je huis deze maand?", "Stroom, gas, water en stadsverwarming", s_overzicht),
         ("02_insights", "Je verbruik in grafieken", "Per uur, dag, week, maand en jaar", s_insights),
         ("03_invullen", "Meterstand invullen in seconden", "Standr rekent je verbruik uit", s_invullen),
         ("04_jaarafrekening", "Bijbetalen of geld terug?", "Een indicatie van je jaarafrekening", s_afrekening),
         ("05_eigen_leverancier", "Eigen leverancier, eigen tarieven", "Met eenmalige kosten en tarieven per jaar", s_leverancier),
         ("06_postcode", "Begin met je postcode", "Netbeheerder en waterbedrijf erbij", s_welkom)]

def page(vw, vh, screen_html, title, sub, ipad=False):
    if ipad:
        dw, dh = 760, 1012; top, h1, subs, gap = 70, 56, 26, 40
        rad, irad, bz, srad = 0, 40, 14, 28
        inner = f'<div style="position:absolute;left:0;top:0;width:488px;height:656px;zoom:1.5"><div style="position:relative;width:100%;height:100%">{screen_html}</div></div>'
    else:
        dw = int(vw * 0.80); dh = int(dw * 2.17)
        top, h1, subs, gap = 64, 33, 16, 26
        rad, irad, bz, srad = 52, 0, 10, 43
        inner = screen_html
    css = (CSS.replace("VW", str(vw)).replace("VH", str(vh)).replace("TOP", str(top)).replace("H1", str(h1))
           .replace("SUB", str(subs)).replace("GAP", str(gap)).replace("DW", str(dw)).replace("DH", str(dh))
           .replace("IRAD", str(irad)).replace("SRAD", str(srad)).replace("RAD", str(rad)).replace("BZ", str(bz)))
    cls = "dev ipad" if ipad else "dev"
    return f'<!doctype html><html lang="nl"><head><meta charset="utf-8"><style>{css}</style></head><body><div class="wrap"><h1>{title}</h1><p class="sub">{sub}</p><div class="{cls}"><div class="scr">{inner}</div></div></div></body></html>'

WATCH_CSS = """*{box-sizing:border-box;margin:0;padding:0}html,body{width:WWpx;height:WHpx;overflow:hidden;background:#000;color:#fff;
font-family:-apple-system,"SF Pro Text",Inter,system-ui,sans-serif;-webkit-font-smoothing:antialiased}
.b{padding:8px 10px}.t{font-size:15px;font-weight:700;color:#8A9DFF;margin:2px 4px 8px}
.r{background:#1C1D26;border-radius:14px;padding:8px 10px;margin-bottom:6px}.k{font-size:12px;color:#A0A6B6}.v{font-size:17px;font-weight:700}"""

def watch(w, h, kind):
    css = WATCH_CSS.replace("WW", str(w)).replace("WH", str(h))
    if kind == "kosten":
        body = '''<div class="b"><div class="t">Deze maand</div>
<div class="r"><div class="k">Stroom</div><div class="v" style="color:#7ED321">€ 24,93</div></div>
<div class="r"><div class="k">Water</div><div class="v" style="color:#3B82F6">€ 7,10</div></div>
<div class="r"><div class="k">Warmte · ~ € 80 terug</div><div class="v" style="color:#F2683A">€ 84,01</div></div></div>'''
    else:
        body = '''<div class="b"><div class="t">Water</div><div class="k" style="margin:0 4px">Nieuwe stand</div>
<div style="font-size:30px;font-weight:800;margin:4px 4px 2px">612,48</div><div class="k" style="margin:0 4px 10px">m³ · vorige 604,08</div>
<div style="background:#3651E8;border-radius:999px;text-align:center;padding:9px;font-weight:700;font-size:15px">Bewaar</div></div>'''
    return f'<!doctype html><html lang="nl"><head><meta charset="utf-8"><style>{css}</style></head><body>{body}</body></html>'

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch()
        async def shot(html, name, vw, vh, scale, folder):
            (SRC / "html").mkdir(parents=True, exist_ok=True)
            f = SRC / "html" / f"{folder}-{name}.html"; f.write_text(html)
            pg = await b.new_page(viewport={"width": vw, "height": vh}, device_scale_factor=scale)
            await pg.goto(f.as_uri()); await pg.wait_for_timeout(150)
            d = OUT / folder; d.mkdir(parents=True, exist_ok=True)
            await pg.screenshot(path=str(d / f"{name}_{int(vw*scale)}x{int(vh*scale)}.png")); await pg.close()
        for name, t, s, fn in SHOTS:
            await shot(page(402, 874, fn(), t, s), name, 402, 874, 3, "iphone-6.3")
            await shot(page(393, 852, fn(), t, s), name, 393, 852, 3, "iphone-6.1")
            await shot(page(1032, 1376, fn(), t, s, ipad=True), name, 1032, 1376, 2, "ipad-13")
        for i, k in enumerate(["kosten", "invullen"], 1):
            await shot(watch(211, 257, k), f"0{i}_{k}", 211, 257, 2, "watch")
            await shot(watch(208, 248, k), f"0{i}_{k}", 208, 248, 2, "watch")
        await b.close()

asyncio.run(main())
