# Standr App Store-screenshots, versie 2: schermen nagebouwd uit de SwiftUI-code (App/Views) met de echte
# iOS 26-opmaak zoals op Léons iPhone-screenshot: zwevende glazen tabbalk met SF Symbol-achtige iconen,
# ronde terugknop, grote titels, inset-grouped lijsten. Eerst het scherm op apparaatresolutie, daarna het kader.
import asyncio, pathlib, math
from playwright.async_api import async_playwright

ROOT = pathlib.Path("/home/claude/appstore-src/v2")
OUT = pathlib.Path("/home/claude/AppStore/screenshots/nl-NL")
ROOT.mkdir(parents=True, exist_ok=True)

BLUE = "#3651E8"
UT = {
    "stroom": dict(name="Stroom", color="#7ED321", text="#4E8A12", unit="kWh"),
    "gas": dict(name="Gas", color="#D83CF2", text="#A020B8", unit="m³"),
    "water": dict(name="Water", color="#3B82F6", text="#1F63D1", unit="m³"),
    "warmte": dict(name="Stadsverwarming", color="#F2683A", text="#D2541E", unit="GJ"),
}

def euro(v, sign=False):
    s = f"{abs(v):,.2f}".replace(",", "X").replace(".", ",").replace("X", ".")
    return ("− " if v < 0 else ("+ " if sign else "")) + "€ " + s

def num(v, d):
    return f"{v:,.{d}f}".replace(",", "X").replace(".", ",").replace("X", ".")

# ---------- voorbeelddata (neutraal, consistent) ----------
FIX_W = (615.66 + 33.73 + 178.51) / 12          # vaste kosten warmte per maand
P_W = 40.97
months = ["maart", "april", "mei", "juni", "juli", "augustus", "september", "oktober", "november", "december", "januari", "februari"]
years = [2026] * 10 + [2027] * 2
gj = [3.6, 2.3, 1.3, 0.8, 0.7, 0.7, 1.0, 1.27, 2.9, 4.03, 4.6, 4.1]
status = ["gemeten"] * 9 + ["lopende maand", "verwacht", "verwacht"]
ADV = 160.0
price_2027 = 59.31; fix_2027 = (671.89 + 36.81 + 194.83) / 12
mcost = []
for i, q in enumerate(gj):
    if years[i] == 2027:
        mcost.append(q * price_2027 + fix_2027)
    else:
        mcost.append(q * P_W + FIX_W)
dec_frac = 12 / 31
cost_so_far = sum(mcost[:9]) + (gj[9] * dec_frac * P_W + FIX_W * dec_frac)
paid = ADV * 10
total = sum(mcost); adv_total = ADV * 12
diff_total = total - adv_total
balance = cost_so_far - paid

# ---------- iconen (SF Symbol-achtig, stroke 2) ----------
def icon(name, color, filled=False, size=26):
    s = f'width="{size}" height="{size}" viewBox="0 0 28 28" fill="none" stroke="{color}" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"'
    if name == "gauge":
        return f'<svg {s}><circle cx="14" cy="14" r="11"/><path d="M14 14l4.5-4.5"/><circle cx="14" cy="14" r="1.6" fill="{color}"/><path d="M7.5 15.5h.01M9 10h.01M14 7.5h.01M19 10h.01M20.5 15.5h.01" stroke-width="2.6"/></svg>'
    if name == "chart":
        return f'<svg {s}><path d="M4 5v18h20"/><path d="M7 18l5-6 4 3 6-7"/><circle cx="12" cy="12" r="1.2" fill="{color}"/><circle cx="16" cy="15" r="1.2" fill="{color}"/></svg>'
    if name == "pencil":
        return f'<svg {s}><path d="M21 14v7a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2h7"/><path d="M19.5 4.5a2 2 0 0 1 3 3L14 16l-4 1 1-4z"/></svg>'
    if name == "euro":
        if filled:
            return f'<svg width="{size}" height="{size}" viewBox="0 0 28 28"><circle cx="14" cy="14" r="12" fill="{color}"/><text x="14" y="19" text-anchor="middle" font-size="14" font-weight="700" fill="#fff" font-family="Inter,Arial">€</text></svg>'
        return f'<svg {s}><circle cx="14" cy="14" r="11"/><text x="14" y="19" text-anchor="middle" font-size="13" font-weight="700" fill="{color}" stroke="none" font-family="Inter,Arial">€</text></svg>'
    if name == "gear":
        teeth = "".join(f'<rect x="12" y="1.8" width="4" height="5" rx="1" transform="rotate({a} 14 14)" fill="{color}" stroke="none"/>' for a in range(0, 360, 45))
        return f'<svg width="{size}" height="{size}" viewBox="0 0 28 28">{teeth}<circle cx="14" cy="14" r="8.6" fill="{color}"/><circle cx="14" cy="14" r="3.4" fill="#fff"/></svg>'
    if name == "chev":
        return f'<svg width="12" height="20" viewBox="0 0 12 20" fill="none" stroke="{color}" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><path d="M9 2L2 10l7 8"/></svg>'
    if name == "chevr":
        return f'<svg width="8" height="13" viewBox="0 0 8 13" fill="none" stroke="#C4C4C7" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M1.5 1.5l5 5-5 5"/></svg>'
    if name == "bolt":
        return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24"><path d="M13.5 2L5 13.5h6L10 22l9-12h-6z" fill="{color}"/></svg>'
    if name == "drop":
        return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24"><path d="M12 2.5C8 8 6 11 6 14.5a6 6 0 0 0 12 0C18 11 16 8 12 2.5z" fill="{color}"/></svg>'
    if name == "heater":
        return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="{color}"><rect x="3" y="5" width="3.2" height="14" rx="1.6"/><rect x="7.6" y="5" width="3.2" height="14" rx="1.6"/><rect x="12.2" y="5" width="3.2" height="14" rx="1.6"/><rect x="16.8" y="5" width="3.2" height="14" rx="1.6"/><rect x="2" y="16" width="19" height="2" rx="1"/></svg>'
    if name == "warn":
        return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24"><path d="M12 2.5L1.5 21h21z" fill="{color}"/><rect x="11" y="8.5" width="2" height="7" rx="1" fill="#fff"/><circle cx="12" cy="18" r="1.2" fill="#fff"/></svg>'
    if name == "check":
        return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24"><circle cx="12" cy="12" r="10.5" fill="{color}"/><path d="M7.5 12.5l3 3 6-6.5" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>'
    return ""

UICON = {"stroom": "bolt", "water": "drop", "warmte": "heater"}

CSS = """
*{box-sizing:border-box;margin:0;padding:0}
html,body{width:WWpx;height:HHpx;overflow:hidden;background:#F2F2F7}
body{font-family:Inter,-apple-system,system-ui,sans-serif;color:#000;-webkit-font-smoothing:antialiased;font-size:17px;letter-spacing:-.01em}
.sb{height:54px;display:flex;justify-content:space-between;align-items:center;padding:14px 34px 0 40px;font-weight:600;font-size:17px;position:relative;z-index:3}
.island{position:absolute;top:11px;left:50%;transform:translateX(-50%);width:124px;height:36px;border-radius:18px;background:#000;z-index:4}
.sbr{display:flex;align-items:center;gap:7px;font-size:15px}
.bat{display:inline-flex;align-items:center;justify-content:center;width:27px;height:13px;border-radius:4px;background:#000;color:#fff;font-size:10px;font-weight:700}
.page{padding:0 16px 120px}
.lt{font-size:34px;font-weight:700;letter-spacing:-.025em;margin:4px 4px 12px}
.back{width:44px;height:44px;border-radius:22px;background:rgba(255,255,255,.9);box-shadow:0 1px 6px rgba(0,0,0,.12),inset 0 0 0 .5px rgba(0,0,0,.08);display:grid;place-items:center;margin:6px 0 10px 2px}
.card{background:#fff;border-radius:20px;padding:16px}
.grp{background:#fff;border-radius:26px;overflow:hidden}
.grp .r{display:flex;justify-content:space-between;align-items:center;gap:12px;padding:12px 18px;min-height:52px;position:relative}
.grp .r+.r::before{content:"";position:absolute;top:0;left:18px;right:0;border-top:.5px solid #D1D1D6}
.sub{font-size:13px;color:#8A8A8E;margin-top:2px}
.sh{font-size:15px;font-weight:600;color:#8A8A8E;margin:22px 18px 8px}
.sf{font-size:13px;color:#8A8A8E;margin:8px 18px 0;line-height:1.35}
.blue{color:""" + BLUE + """}
.sec{color:#8A8A8E}
.mono{font-variant-numeric:tabular-nums}
.tab{position:absolute;left:16px;right:16px;bottom:34px;height:62px;border-radius:31px;background:rgba(250,250,252,.94);
 box-shadow:0 4px 18px rgba(0,0,0,.10),inset 0 0 0 .7px rgba(0,0,0,.10);display:flex;align-items:center;padding:0 4px;z-index:5}
.tab div{flex:1;height:54px;border-radius:27px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;font-size:10.5px;font-weight:500;color:#000}
.tab div.on{background:#E4E4E9;color:""" + BLUE + """}
.fade{position:absolute;left:0;right:0;bottom:0;height:150px;background:linear-gradient(to bottom,rgba(242,242,247,0),#F2F2F7 45%);z-index:4}
.home{position:absolute;bottom:8px;left:50%;transform:translateX(-50%);width:140px;height:5px;border-radius:3px;background:#000;z-index:6}
.seg{display:flex;background:#E3E3E8;border-radius:10px;padding:2px}
.seg b{flex:1;text-align:center;font-size:14px;font-weight:500;padding:7px 4px;border-radius:8px;display:flex;align-items:center;justify-content:center;gap:5px}
.seg b.on{background:#fff;box-shadow:0 1px 3px rgba(0,0,0,.15);font-weight:600}
.pills{display:flex;gap:4px;background:#F1F2F6;border-radius:999px;padding:4px}
.pills b{flex:1;text-align:center;font-size:14px;font-weight:500;color:#8A8A8E;padding:8px 0;border-radius:999px}
.pills b.on{background:rgba(0,0,0,.12);color:#000}
"""

def statusbar(ipad=False):
    if ipad:
        return '<div class="sb" style="padding:10px 28px 0;height:36px;font-size:15px"><span>9:41&nbsp;&nbsp;za 12 dec</span><span class="sbr">●●●●&nbsp;<span class="bat">100</span></span></div>'
    return '<div class="island"></div><div class="sb"><span>9:41</span><span class="sbr"><svg width="18" height="12" viewBox="0 0 18 12"><rect x="0" y="8" width="3" height="4" rx="1"/><rect x="5" y="5.5" width="3" height="6.5" rx="1"/><rect x="10" y="3" width="3" height="9" rx="1"/><rect x="15" y="0" width="3" height="12" rx="1"/></svg>5G <span class="bat">100</span></span></div>'

def tabbar(active, ipad=False):
    items = [("Overzicht", "gauge", False), ("Insights", "chart", False), ("Invullen", "pencil", False), ("Tarieven", "euro", True), ("Instellingen", "gear", True)]
    html = ""
    for label, ic, filled in items:
        on = label == active
        col = BLUE if on else "#000"
        if ipad:
            html += f'<div class="{"on" if on else ""}" style="flex-direction:row;gap:8px;height:44px;font-size:15px;padding:0 16px;flex:none">{icon(ic, col, filled, 22)}{label}</div>'
        else:
            html += f'<div class="{"on" if on else ""}">{icon(ic, col, filled)}{label}</div>'
    if ipad:
        return f'<div class="tab" style="top:44px;bottom:auto;left:50%;right:auto;transform:translateX(-50%);height:54px;padding:0 5px;gap:2px">{html}</div>'
    return f'<div class="fade"></div><div class="tab">{html}</div><div class="home"></div>'

def utility_row(k, sup, usage, cost, prog, line, linecol):
    u = UT[k]
    return f'''<div class="card" style="display:flex;align-items:center;gap:14px;margin-bottom:12px">
<div style="width:46px;height:46px;border-radius:13px;background:{u["color"]}26;display:grid;place-items:center;flex:none">{icon(UICON[k], u["color"], size=24)}</div>
<div style="flex:1;min-width:0"><div style="font-weight:600">{u["name"]}</div><div class="sec" style="font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">{sup} · {usage}</div>
<div style="font-size:12px;font-weight:500;color:{linecol};margin-top:3px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">{line}</div></div>
<div style="text-align:right;flex:none"><div style="font-weight:600">{cost}</div><div class="sec" style="font-size:12px">prognose {prog}</div></div>{icon("chevr","")}</div>'''

PRICES = [0.24, 0.23, 0.22, 0.22, 0.23, 0.25, 0.29, 0.33, 0.31, 0.27, 0.24, 0.21, 0.19, 0.18, 0.19, 0.22, 0.27, 0.34, 0.38, 0.36, 0.31, 0.28, 0.26, 0.25]

def s_overzicht(w):
    lo = min(PRICES)
    bars = "".join(f'<div style="flex:1;height:{int((p-0.1)/0.3*84)}px;border-radius:3px;background:{BLUE if i==9 else ("#7ED321" if p<=lo+0.02 else "rgba(120,120,128,.35)")}"></div>' for i, p in enumerate(PRICES))
    axis = '<div style="display:flex;justify-content:space-between;font-size:11px;color:#8A8A8E;margin-top:4px"><span>00:00</span><span>06:00</span><span>12:00</span><span>18:00</span></div>'
    return f'''<div class="page"><div class="lt" style="margin-top:10px">December</div>
<div style="background:#121726;border-radius:22px;padding:18px;color:#fff">
<div style="font-size:15px;opacity:.75">Kosten deze maand tot nu toe</div>
<div class="mono" style="font-size:42px;font-weight:700;letter-spacing:-.02em;margin:2px 0">{euro(126.26)}</div>
<div style="font-size:15px;opacity:.75">Prognose <b style="color:#A9B8FF;opacity:1">{euro(326.20)}</b> · november {euro(301.12)}</div></div>
<div style="display:flex;gap:6px;align-items:flex-start;font-size:13px;color:#B25E00;margin:10px 4px 12px">{icon("warn","#B25E00",size=15)}<span>Alle bedragen zijn een indicatie. Je leverancier rekent met eigen meterstanden en tarieven.</span></div>
<div class="card" style="margin-bottom:14px"><div style="display:flex;justify-content:space-between"><b style="font-weight:600">Stroomprijs nu</b><span class="sec" style="font-size:12px">Tibber · 09:00</span></div>
<div style="display:flex;align-items:baseline;gap:6px;margin:6px 0 8px"><span class="mono" style="font-size:30px;font-weight:700">€ 0,27</span><span class="sec" style="font-size:15px">per kWh, alles in</span></div>
<div style="display:flex;align-items:flex-end;gap:3px;height:86px">{bars}</div>{axis}
<div style="display:flex;gap:8px;margin-top:10px"><div style="flex:1;background:#7ED32124;border-radius:12px;padding:8px 12px"><div class="sec" style="font-size:12px">Laagst om 13:00</div><b style="font-size:15px">€ 0,18</b></div>
<div style="flex:1;background:#F2683A24;border-radius:12px;padding:8px 12px"><div class="sec" style="font-size:12px">Hoogst om 18:00</div><b style="font-size:15px">€ 0,38</b></div></div></div>
<div style="font-size:20px;font-weight:700;margin:6px 2px 10px">Per voorziening</div>
{utility_row("warmte","Ennatuurlijk","1,56 GJ",euro(90.62),euro(234.10),f"Tot nu toe ~ {euro(round(abs(balance)))[:-3]} te veel betaald","#1F7A4D")}
{utility_row("stroom","Tibber","114 kWh",euro(27.71),euro(71.58),"Geen jaarafrekening","#8A8A8E")}
{utility_row("water","Vitens","3,36 m³",euro(7.93),euro(20.49),"Tot nu toe ~ € 9 te veel betaald","#1F7A4D")}
</div>'''

def chart_svg(points, color, labels, ymax, unit, sel=None, w=330, h=200):
    n = len(points); L, R, T, B = 34, 8, 18, 26
    X = lambda i: L + i * (w - L - R) / (len(labels) - 1)
    Y = lambda v: T + (1 - v / ymax) * (h - T - B)
    pts = [(X(i), Y(v)) for i, v in enumerate(points)]
    d = f"M{pts[0][0]:.1f},{pts[0][1]:.1f}"
    for i in range(n - 1):
        p0 = pts[i - 1] if i else pts[i]; p1, p2 = pts[i], pts[i + 1]; p3 = pts[i + 2] if i + 2 < n else p2
        c1 = (p1[0] + (p2[0] - p0[0]) / 6, min(p1[1] + (p2[1] - p0[1]) / 6, h - B))
        c2 = (p2[0] - (p3[0] - p1[0]) / 6, min(p2[1] - (p3[1] - p1[1]) / 6, h - B))
        d += f" C{c1[0]:.1f},{c1[1]:.1f} {c2[0]:.1f},{c2[1]:.1f} {p2[0]:.1f},{p2[1]:.1f}"
    area = d + f" L{pts[-1][0]:.1f},{h-B} L{pts[0][0]:.1f},{h-B} Z"
    grid = "".join(f'<line x1="{L}" x2="{w-R}" y1="{Y(g):.1f}" y2="{Y(g):.1f}" stroke="#E3E5EC" stroke-dasharray="3 3"/><text x="{L-6}" y="{Y(g)+4:.1f}" font-size="10" fill="#8A8A8E" text-anchor="end">{num(g,0)}</text>' for g in [0, ymax/3, 2*ymax/3, ymax])
    xl = "".join(f'<text x="{X(i):.1f}" y="{h-8}" font-size="10" fill="#8A8A8E" text-anchor="middle">{l}</text>' for i, l in enumerate(labels))
    s = ""
    if sel is not None:
        sx, sy = pts[sel]
        s = f'<line x1="{sx:.1f}" x2="{sx:.1f}" y1="{T-6}" y2="{h-B}" stroke="#AEAEB2"/><circle cx="{sx:.1f}" cy="{sy:.1f}" r="5.5" fill="#121726" stroke="{color}" stroke-width="2.4"/>'
    gid = "g" + color[1:]
    return f'''<svg width="100%" viewBox="0 0 {w} {h}"><defs><linearGradient id="{gid}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{color}" stop-opacity=".35"/><stop offset="1" stop-color="{color}" stop-opacity="0"/></linearGradient></defs>
<text x="{L-6}" y="9" font-size="10" fill="#8A8A8E" text-anchor="end">{unit}</text><line x1="{L}" x2="{L}" y1="{T}" y2="{h-B}" stroke="#D1D1D6"/>{grid}<path d="{area}" fill="url(#{gid})"/><path d="{d}" fill="none" stroke="{color}" stroke-width="2.2" stroke-linecap="round"/>{s}{xl}</svg>'''

def s_insights(w):
    vals = [6.1, 5.2, 3.6, 2.3, 1.3, 0.8, 0.7, 0.7, 1.0, 1.27, 2.9, 1.56]
    c = UT["warmte"]["color"]
    pills = "".join(f'<b class="{"on" if x=="J" else ""}">{x}</b>' for x in "UDWMJ")
    cmp = "".join(f'<b class="{"on" if i==0 else ""}">{x}</b>' for i, x in enumerate(["Dit jaar", "Vorig jaar", "2 jaar"]))
    stat = lambda t, v: f'<div class="card" style="flex:1;padding:12px;border-radius:14px"><div class="sec" style="font-size:12px">{t}</div><b style="font-size:15px">{v}</b></div>'
    return f'''<div class="page"><div class="lt" style="margin-top:10px">Insights</div>
<div class="card" style="padding:18px;text-align:center"><b style="font-weight:600">Ennatuurlijk</b>
<div style="margin:12px auto 0;display:inline-flex;align-items:center;gap:6px;background:#F1F2F6;color:{c};font-weight:600;font-size:15px;border-radius:999px;padding:8px 14px">{icon("heater",c,size=17)} Warmte <svg width="10" height="7" viewBox="0 0 10 7"><path d="M1 1l4 4 4-4" stroke="{c}" stroke-width="2" fill="none" stroke-linecap="round"/></svg></div>
<div style="display:flex;justify-content:space-between;align-items:flex-start;margin-top:14px;text-align:left">
<div><div style="font-size:22px;font-weight:700">Oktober</div><div class="sec" style="font-size:15px">oktober 2026</div></div>
<div style="text-align:right"><div><span style="font-size:22px;font-weight:700;color:{c}">1,27</span> <span style="font-size:15px;color:{c}B3">GJ</span></div><div class="sec" style="font-size:12px">Geselecteerd</div></div></div>
<div style="margin-top:6px">{chart_svg(vals, c, list("JFMAMJJASOND"), 6.6, "GJ", sel=9)}</div>
<div class="pills" style="margin-top:12px">{pills}</div><div class="pills" style="margin-top:8px">{cmp}</div></div>
<div style="display:flex;gap:10px;margin-top:14px">{stat("Gemiddeld","2,1 GJ")}{stat("Hoogste","6,1 GJ")}{stat("Laagste","0,7 GJ")}</div>
<div style="font-size:17px;font-weight:600;margin:18px 2px 10px">Per voorziening in 2026</div>
<div class="card" style="display:flex;justify-content:space-between;align-items:center"><div><b style="font-weight:600">Stadsverwarming</b><div class="sec" style="font-size:13px">27,4 GJ · Ennatuurlijk</div></div><b>{euro(27.4*40.97+FIX_W*12)}</b></div>
</div>'''

def s_invullen(w):
    seg = "".join(f'<b class="{"on" if k=="water" else ""}">{icon(UICON[k], "#000", size=15)} {UT[k]["name"] if k!="warmte" else "Warmte"}</b>' for k in ["stroom", "water", "warmte"])
    return f'''<div class="page"><div class="lt" style="margin-top:10px">Invullen</div>
<div class="seg">{seg}</div>
<div class="sh">Water</div>
<div class="grp">
<div class="r" style="padding:10px 18px"><div class="seg" style="flex:1"><b class="on">Meterstand</b><b>Verbruik</b></div></div>
<div class="r"><span>Datum en tijd</span><span style="display:flex;gap:6px"><span style="background:#E9E9EE;border-radius:8px;padding:6px 10px;font-size:16px">12 dec 2026</span><span style="background:#E9E9EE;border-radius:8px;padding:6px 10px;font-size:16px">09:41</span></span></div>
<div class="r"><span class="mono" style="font-size:24px;font-weight:500">612,48</span><span class="sec">m³</span></div>
<div class="r"><span style="max-width:250px">Nieuwe meter (deze stand is de beginstand)</span><span style="width:63px;height:28px;border-radius:14px;background:#E9E9EB;position:relative;flex:none"><span style="position:absolute;left:2px;top:2px;width:24px;height:24px;border-radius:12px;background:#fff;box-shadow:0 2px 4px rgba(0,0,0,.2)"></span></span></div>
<div class="r"><span>Vorige stand</span><span class="sec">604,08 m³ op 1 dec</span></div>
<div class="r"><span>Verbruik sindsdien</span><span style="color:{UT["water"]["text"]}">8,40 m³</span></div>
</div>
<div class="sf">Je vult de stand van de meter in. Standr rekent het verbruik uit.</div>
<div class="grp" style="margin-top:22px"><div class="r" style="justify-content:center;gap:8px" ><span class="blue" style="display:flex;align-items:center;gap:8px">{icon("check",BLUE,size=20)} Bewaar</span></div></div>
<div class="sh">Eerder ingevuld</div>
<div class="grp"><div class="r"><div>1 dec 2026<div class="sub">Meterstand</div></div><span class="mono">604,08 m³</span></div>
<div class="r"><div>1 nov 2026<div class="sub">Meterstand</div></div><span class="mono">595,61 m³</span></div></div>
</div>'''

def s_detail(w):
    rows = [("Verbruik", "1,56 GJ × € 40,97 per GJ", 63.91), ("Vaste leveringskosten", "€ 615,66 per jaar ÷ 12", 51.31),
            ("Meetkosten", "€ 33,73 per jaar ÷ 12", 2.81), ("Huur afleverset", "€ 178,51 per jaar ÷ 12", 14.88)]
    r = "".join(f'<div class="r"><div>{a}<div class="sub">{b}</div></div><span class="mono">{euro(c)}</span></div>' for a, b, c in rows)
    c = UT["warmte"]["text"]
    ahead = balance < 0
    col = "#1F7A4D" if ahead else "#B25E00"
    so = f"Tot nu toe ~ {euro(round(abs(balance)))[:-3]} {'meer betaald dan verbruikt' if ahead else 'meer verbruikt dan betaald'}"
    whole = f"ongeveer {euro(round(abs(diff_total)))[:-3]} {'terug' if diff_total < 0 else 'bijbetalen'}"
    return f'''<div class="page"><div class="back">{icon("chev","#000")}</div><div class="lt">Stadsverwarming</div>
<div class="grp"><div class="r" style="padding:16px 18px"><div><div class="sec" style="font-size:15px">Verbruik t/m vandaag</div><div style="font-size:22px;font-weight:600;color:{c}">1,56 GJ</div></div>
<div style="text-align:right"><div class="sec" style="font-size:15px">Prognose maand</div><div style="font-size:22px;font-weight:600;color:{c}">4,03 GJ</div></div></div></div>
<div class="sh">Kostenopbouw december</div><div class="grp">{r}<div class="r"><b style="font-weight:600">Prognose december</b><b class="mono" style="font-weight:600">{euro(234.10)}</b></div></div>
<div class="sf">Bedragen incl. btw. Leverancier: Ennatuurlijk.</div>
<div class="sh">Voorschot en jaarafrekening (indicatie)</div>
<div class="grp"><div class="r"><div><div style="font-weight:600;color:{col}">{so}</div><div style="font-size:15px;margin-top:2px">Hele periode: {whole}.</div><div class="sub">Bekijk per maand verbruik tegenover voorschot</div></div>{icon("chevr","")}</div>
<div class="r"><span>Voorschot</span><span class="sec" style="display:flex;gap:8px;align-items:center">€ 160,00 · Per maand (12×) {icon("chevr","")}</span></div></div>
<div class="sf">Dit is een indicatie. De echte jaarafrekening hangt af van de meterstanden en tarieven die je leverancier gebruikt.</div>
</div>'''

def s_afrekening(w):
    ahead = balance < 0
    col = "#1F7A4D" if ahead else "#B25E00"
    mrows = ""
    for i in range(6, 12):
        d = mcost[i] - ADV
        dc = "#B25E00" if d > 0 else "#1F7A4D"
        op = "1" if i <= 9 else ".55"
        mrows += f'''<div class="r" style="flex-direction:column;align-items:stretch;gap:3px;opacity:{op}"><div style="display:flex;justify-content:space-between;align-items:baseline">
<span><b style="font-size:15px;font-weight:600">{months[i].capitalize()} {years[i]}</b> <span class="sec" style="font-size:12px">{status[i]}</span></span><b class="mono" style="font-size:15px;color:{dc}">{euro(d, sign=True)}</b></div>
<div style="display:flex;justify-content:space-between" class="sec mono"><span style="font-size:12px">Kosten {euro(mcost[i])}</span><span style="font-size:12px">Voorschot {euro(ADV)}</span></div></div>'''
    return f'''<div class="page"><div class="back">{icon("chev","#000")}</div><div class="lt">Jaarafrekening</div>
<div class="grp" style="background:#FFF4E6"><div class="r" style="align-items:flex-start;padding:14px 18px">{icon("warn","#B25E00",size=26)}<div style="flex:1"><b style="font-weight:600">Alleen een indicatie</b>
<div class="sec" style="font-size:15px;margin-top:3px;line-height:1.3">Alle bedragen zijn schattingen op basis van wat jij invult. De echte jaarafrekening kan flink afwijken.</div></div></div></div>
<div class="sh">Tot nu toe</div><div class="grp">
<div class="r"><span>Kosten t/m vandaag</span><span class="mono">{euro(cost_so_far)}</span></div>
<div class="r"><span>Betaalde voorschotten</span><span class="mono">{euro(-paid)}</span></div>
<div class="r" style="font-weight:600;color:{col}"><span>{"Tot nu toe te veel betaald" if ahead else "Tot nu toe te weinig betaald"}</span><span class="mono">{euro(abs(balance))}</span></div></div>
<div class="sh">Per maand: verbruik tegenover voorschot</div><div class="grp">{mrows}</div>
</div>'''

def s_tarieven(w):
    def ts(year, price, fixed, meter, rent, monthly):
        return f'''<div class="r" style="flex-direction:column;align-items:stretch;gap:6px;padding:14px 18px"><div style="display:flex;align-items:center;gap:8px"><b style="font-weight:600">Ennatuurlijk</b><span style="flex:1"></span><span class="sec">{year}</span>{icon("chevr","")}</div>
<div style="font-size:14px;display:grid;grid-template-columns:1fr auto;row-gap:3px"><span class="sec">Prijs</span><span>{price} per GJ</span><span class="sec">Vaste kosten per jaar</span><span>{fixed}</span><span class="sec">Meetkosten per jaar</span><span>{meter}</span><span class="sec">Afleverset per jaar</span><span>{rent}</span><span class="sec">Vaste kosten per maand</span><span>{monthly}</span></div></div>'''
    return f'''<div class="page"><div class="lt" style="margin-top:10px">Tarieven</div>
<div class="sh" style="display:flex;align-items:center;gap:6px;margin-top:4px">{icon("heater","#8A8A8E",size=16)} Stadsverwarming</div>
<div class="grp">{ts("2027","€ 59,31","€ 671,89","€ 36,81","€ 194,83",euro(fix_2027))}{ts("2026","€ 40,97","€ 615,66","€ 33,73","€ 178,51",euro(FIX_W))}
<div class="r"><span class="blue">＋&nbsp; Tarieven voor 2028 toevoegen</span></div><div class="r"><span class="blue">⇄&nbsp; Andere leverancier kiezen</span></div></div>
<div class="sf">Elk jaar zijn eigen tarieven: kosten in 2027 rekent Standr met de tarieven van 2027.</div>
<div class="sh">Eigen leveranciers</div><div class="grp"><div class="r"><div><b style="font-weight:600">Mijn energiebedrijf</b> <span style="font-size:12px;background:#E5E5EA;border-radius:6px;padding:2px 6px;margin-left:4px">eigen</span><div class="sub">Stroom · 2026 · € 0,26 per kWh</div></div>{icon("chevr","")}</div>
<div class="r"><span class="blue">⊕&nbsp; Eigen leverancier toevoegen</span></div></div>
<div class="sh">Eenmalige kosten</div><div class="grp"><div class="r"><div>Watermeter vervangen<div class="sub">Water · 4 mrt 2026</div></div><span class="mono">€ 174,40</span></div></div>
</div>'''

SHOTS = [("01_overzicht", "Wat kost je huis deze maand?", "Stroom, gas, water en stadsverwarming", s_overzicht, "Overzicht"),
         ("02_insights", "Je verbruik in grafieken", "Per uur, dag, week, maand en jaar", s_insights, "Insights"),
         ("03_invullen", "Meterstand invullen in seconden", "Standr rekent je verbruik uit", s_invullen, "Invullen"),
         ("04_voorschot", "Bijbetalen of geld terug?", "Je verbruik tegenover je voorschot", s_detail, "Overzicht"),
         ("05_per_maand", "Elke maand vergeleken", "Kosten tegenover voorschot · indicatie", s_afrekening, "Overzicht"),
         ("06_tarieven", "Tarieven 2026 en 2027", "Of maak je eigen leverancier", s_tarieven, "Tarieven")]

def screen_html(fn, active, w, h, ipad=False):
    css = CSS.replace("WW", str(w)).replace("HH", str(h))
    body = fn(w)
    if ipad:
        body = f'<div style="zoom:1.35"><div style="max-width:600px;margin:0 auto;padding-top:48px">{body}</div></div>'
    return f'<!doctype html><html lang="nl"><head><meta charset="utf-8"><style>{css}</style></head><body>{statusbar(ipad)}{body}{tabbar(active, ipad)}</body></html>'

FRAME = """<!doctype html><html lang="nl"><head><meta charset="utf-8"><style>
*{box-sizing:border-box;margin:0;padding:0}html,body{width:VWpx;height:VHpx;overflow:hidden}
body{font-family:Inter,-apple-system,system-ui,sans-serif;background:linear-gradient(160deg,#3651E8 0%,#2B3FB8 55%,#121726 100%);-webkit-font-smoothing:antialiased;display:flex;flex-direction:column;align-items:center}
h1{color:#fff;font-size:H1px;line-height:1.05;font-weight:800;letter-spacing:-.03em;text-align:center;padding:0 7%;margin-top:TOPpx}
p{color:#D7DEFF;font-size:SUBpx;text-align:center;margin-top:10px;padding:0 8%}
.dev{margin-top:GAPpx;background:#0B0E17;padding:BZpx;border-radius:RADpx;box-shadow:0 30px 60px rgba(0,0,0,.35)}
.dev img{display:block;width:SWpx;height:SHpx;border-radius:SRpx}
</style></head><body><h1>TITLE</h1><p>SUBT</p><div class="dev"><img src="SRC"></div></body></html>"""

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch()
        async def render(html, path, vw, vh, scale):
            f = path.with_suffix(".html"); f.write_text(html)
            pg = await b.new_page(viewport={"width": vw, "height": vh}, device_scale_factor=scale)
            await pg.goto(f.as_uri()); await pg.wait_for_timeout(120)
            await pg.screenshot(path=str(path)); await pg.close()
        devices = [("iphone-6.3", 402, 874, 3, False), ("iphone-6.1", 393, 852, 3, False), ("ipad-13", 1032, 1376, 2, True)]
        for folder, w, h, sc, ipad in devices:
            for name, t, s, fn, active in SHOTS:
                scr = ROOT / f"{folder}-{name}-screen.png"
                await render(screen_html(fn, active, w, h, ipad), scr, w, h, sc)
                if ipad:
                    sw, sh_ = 760, int(760 * h / w); fw, fh = 1032, 1376
                    cfg = dict(H1=56, SUB=26, TOP=72, GAP=40, BZ=14, RAD=44, SR=32)
                else:
                    sw = int(w * 0.78); sh_ = int(sw * h / w); fw, fh = w, h
                    cfg = dict(H1=33, SUB=16, TOP=62, GAP=26, BZ=10, RAD=50, SR=41)
                html = FRAME
                for k, v in dict(VW=fw, VH=fh, SW=sw, SH=sh_, **cfg).items():
                    html = html.replace(k + "px", f"{v}px")
                html = html.replace("TITLE", t).replace("SUBT", s).replace("SRC", scr.as_uri())
                d = OUT / folder; d.mkdir(parents=True, exist_ok=True)
                await render(html, d / f"{name}_{int(fw*sc)}x{int(fh*sc)}.png", fw, fh, sc)
        await b.close()

asyncio.run(main())
print("so far", round(cost_so_far, 2), "paid", paid, "balance", round(balance, 2), "total", round(total, 2), "diff", round(diff_total, 2))
