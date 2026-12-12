# Standr App Store-marketingbeelden: Header (5244x2950, 3840x1646) en Search Results (5244x2950, 3840x2560, 1920x1280).
# Zelfde huisstijl als de screenshots v2: blauw verloop, app-icoon, echte schermen (v2/*-screen.png) in apparaatkaders.
import asyncio, pathlib
from playwright.async_api import async_playwright
from PIL import Image

V2 = pathlib.Path("/home/claude/appstore-src/v2")
OUT = pathlib.Path("/home/claude/AppStore/marketing/nl-NL")
SRC = pathlib.Path("/home/claude/AppStore/source/marketing")
ICON = pathlib.Path("/home/claude/standr/App/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png")
OUT.mkdir(parents=True, exist_ok=True); SRC.mkdir(parents=True, exist_ok=True)

def scr(name, dev="iphone-6.3"): return (V2 / f"{dev}-{name}-screen.png").as_uri()

CSS = """*{box-sizing:border-box;margin:0;padding:0}
html,body{width:VWpx;height:VHpx;overflow:hidden}
body{font-family:Inter,-apple-system,system-ui,sans-serif;-webkit-font-smoothing:antialiased;
 background:radial-gradient(120% 90% at 85% 10%,#5B72FF 0%,rgba(91,114,255,0) 55%),linear-gradient(150deg,#3651E8 0%,#2B3FB8 50%,#121726 100%);
 position:relative;color:#fff}
.copy{position:absolute;display:flex;flex-direction:column;gap:calc(var(--u)*1.2)}
.brand{display:flex;align-items:center;gap:calc(var(--u)*1.6)}
.brand img{width:calc(var(--u)*7);height:calc(var(--u)*7);border-radius:calc(var(--u)*1.6);box-shadow:0 calc(var(--u)*.6) calc(var(--u)*2) rgba(0,0,0,.35)}
.brand b{font-size:calc(var(--u)*5.2);font-weight:800;letter-spacing:-.03em}
h1{font-size:calc(var(--u)*4.6);line-height:1.04;font-weight:800;letter-spacing:-.035em;margin-top:calc(var(--u)*1.2)}
h1 em{font-style:normal;color:#C9D3FF}
p{font-size:calc(var(--u)*1.75);line-height:1.35;color:#D7DEFF;max-width:calc(var(--u)*36)}
.chips{display:flex;gap:calc(var(--u)*.8);flex-wrap:wrap;margin-top:calc(var(--u)*.6)}
.chip{display:flex;align-items:center;gap:calc(var(--u)*.6);padding:calc(var(--u)*.55) calc(var(--u)*1.1);border-radius:999px;background:rgba(255,255,255,.12);border:1px solid rgba(255,255,255,.18);font-size:calc(var(--u)*1.35);font-weight:600}
.chip i{width:calc(var(--u)*.9);height:calc(var(--u)*.9);border-radius:50%;display:block}
.phone{position:absolute;background:#0B0E17;border-radius:calc(var(--pw)*.16);padding:calc(var(--pw)*.03);box-shadow:0 calc(var(--u)*2) calc(var(--u)*5) rgba(0,0,0,.45)}
.phone img{display:block;width:var(--pw);height:calc(var(--pw)*2.1741);border-radius:calc(var(--pw)*.135)}
.pad{position:absolute;background:#0B0E17;border-radius:calc(var(--qw)*.055);padding:calc(var(--qw)*.022);box-shadow:0 calc(var(--u)*2) calc(var(--u)*5) rgba(0,0,0,.45)}
.pad img{display:block;width:var(--qw);height:calc(var(--qw)*1.3333);border-radius:calc(var(--qw)*.035)}
"""

CHIPS = ('<div class="chips"><span class="chip"><i style="background:#7ED321"></i>Stroom</span>'
         '<span class="chip"><i style="background:#D83CF2"></i>Gas</span>'
         '<span class="chip"><i style="background:#3B82F6"></i>Water</span>'
         '<span class="chip"><i style="background:#F2683A"></i>Stadsverwarming</span></div>')

def page(vw, vh, layout):
    u = vh / 100 * (1.0 if layout != "wide" else 1.15)
    copy_html = (f'<div class="brand"><img src="{ICON.as_uri()}" alt=""><b>Standr</b></div>'
                 '<h1>Weet wat je huis<br><em>elke maand</em> kost</h1>'
                 '<p>Verbruik en kosten van stroom, gas, water en stadsverwarming, per maand en per jaar.</p>' + CHIPS)
    if layout == "wide":      # Header 3840x1646: tekst links, drie telefoons rechts
        pw = vh * 0.36
        copy_css = f"left:{vw*.07}px;top:50%;transform:translateY(-50%)"
        devices = (f'<div class="phone" style="--pw:{pw}px;right:{vw*.30}px;top:{vh*.20}px;transform:rotate(-6deg)"><img src="{scr("02_insights")}"></div>'
                   f'<div class="phone" style="--pw:{pw}px;right:{vw*.04}px;top:{vh*.20}px;transform:rotate(6deg)"><img src="{scr("04_voorschot")}"></div>'
                   f'<div class="phone" style="--pw:{pw*1.08}px;right:{vw*.165}px;top:{vh*.08}px;z-index:2"><img src="{scr("01_overzicht")}"></div>')
    elif layout == "hd":      # 5244x2950 (16:9): tekst links, iPad + telefoon rechts
        qw = vw * 0.34; pw = vh * 0.26
        copy_css = f"left:{vw*.065}px;top:50%;transform:translateY(-50%)"
        devices = (f'<div class="pad" style="--qw:{qw}px;right:{vw*.12}px;top:{vh*.12}px;transform:rotate(-3deg)"><img src="{scr("02_insights","ipad-13")}"></div>'
                   f'<div class="phone" style="--pw:{pw}px;right:{vw*.05}px;top:{vh*.30}px;z-index:2;transform:rotate(4deg)"><img src="{scr("01_overzicht")}"></div>')
    else:                     # 3:2 (3840x2560, 1920x1280): tekst boven-links, telefoons rechts
        pw = vh * 0.33
        copy_css = f"left:{vw*.07}px;top:50%;transform:translateY(-50%)"
        devices = (f'<div class="phone" style="--pw:{pw}px;right:{vw*.05}px;top:{vh*.17}px;transform:rotate(6deg)"><img src="{scr("05_per_maand")}"></div>'
                   f'<div class="phone" style="--pw:{pw*1.06}px;right:{vw*.25}px;top:{vh*.09}px;z-index:2;transform:rotate(-4deg)"><img src="{scr("01_overzicht")}"></div>')
    css = CSS.replace("VWpx", f"{vw}px").replace("VHpx", f"{vh}px")
    return (f'<!doctype html><html lang="nl"><head><meta charset="utf-8"><style>{css}:root{{--u:{u}px}}</style></head>'
            f'<body><div class="copy" style="{copy_css}">{copy_html}</div>{devices}</body></html>')

ASSETS = [  # (bestand, breedte, hoogte, schaal, layout)
    ("header_5244x2950", 5244, 2950, 2, "hd"),
    ("header_3840x1646", 3840, 1646, 2, "wide"),
    ("search_5244x2950", 5244, 2950, 2, "hd"),
    ("search_3840x2560", 3840, 2560, 2, "32"),
    ("search_1920x1280", 1920, 1280, 1, "32"),
]

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch()
        for name, w, h, s, layout in ASSETS:
            vw, vh = w / s, h / s
            html = page(vw, vh, layout)
            f = SRC / f"{name}.html"; f.write_text(html)
            pg = await b.new_page(viewport={"width": int(vw), "height": int(round(vh))}, device_scale_factor=s)
            await pg.goto(f.as_uri()); await pg.wait_for_timeout(200)
            out = OUT / f"{name}.png"
            await pg.screenshot(path=str(out)); await pg.close()
            im = Image.open(out).convert("RGB")
            if im.size != (w, h): im = im.resize((w, h), Image.LANCZOS)
            im.save(out)
            print(name, im.size, im.mode)
        await b.close()

asyncio.run(main())
