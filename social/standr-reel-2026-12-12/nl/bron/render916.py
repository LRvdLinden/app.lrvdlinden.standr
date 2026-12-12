import sys, os, subprocess, shutil
from playwright.sync_api import sync_playwright
SRC = "file:///home/claude/social/reel-src/reel916.built.html"
mode = sys.argv[1]; FPS = 30; T = 19.0
with sync_playwright() as p:
    b = p.chromium.launch(); pg = b.new_page(viewport={"width": 1080, "height": 1920})
    pg.goto(SRC); pg.wait_for_function("window.__ready===true"); pg.wait_for_timeout(300)
    if mode == "preview":
        for t in sys.argv[2:]:
            pg.evaluate(f"setT({t})"); pg.screenshot(path=f"/tmp/reel916-{t}.png")
    else:
        d = "/tmp/reelframes916"; shutil.rmtree(d, ignore_errors=True); os.makedirs(d)
        for f in range(int(T * FPS)):
            pg.evaluate(f"setT({f / FPS})"); pg.screenshot(path=f"{d}/f{f:05d}.jpg", type="jpeg", quality=92)
    b.close()
