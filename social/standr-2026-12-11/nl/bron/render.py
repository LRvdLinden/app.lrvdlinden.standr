import asyncio,sys
from playwright.async_api import async_playwright
async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch()
        for name,w,h in [('instagram-1080x1080',1080,1080),('instagram-1080x1350',1080,1350),('story-1080x1920',1080,1920)]:
            pg=await b.new_page(viewport={'width':w,'height':h},device_scale_factor=1)
            await pg.goto(f'file:///home/claude/social/src/{name}.html'); await pg.wait_for_timeout(300)
            await pg.screenshot(path=f'out/{name}.png'); await pg.close()
        await b.close()
asyncio.run(main())
