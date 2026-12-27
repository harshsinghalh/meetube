"""Run every player move inside a browser with networking disabled."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import os, re

assets = Path(__file__).resolve().parents[1] / "src/main/assets/sakuga"
# Deleting Canvas methods does not make a current JavaScript parser reject newer syntax.
# Chromium 74 fails the whole script on the first nullish or optional-chain operator.
for filename in ("core.js", "player.js"):
    text = (assets / filename).read_text()
    assert not re.search(r"\?\?|\?\.(?![0-9])", text), f"Android 10 syntax regression in {filename}"

with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=os.getenv('CHROMIUM'), headless=True, args=['--no-sandbox'])
    for legacy in (False, True):
        page = browser.new_page(viewport={"width": 900, "height": 420})
        errors, requests = [], []
        page.on('pageerror', lambda error: errors.append(str(error)))
        def intercept(route):
            url = route.request.url
            if url in ["http://localhost/" + f for f in ["index.html", "core.js", "player.js", "faces.css"]]:
                route.fulfill(path=assets / url.split("/")[-1])
            else:
                requests.append(url)
                route.abort()
        page.route("**/*", intercept)
        if legacy:
            page.add_init_script("delete CanvasRenderingContext2D.prototype.roundRect")
        page.goto("http://localhost/index.html")
        assert page.evaluate("typeof CanvasRenderingContext2D.prototype.roundRect") == "function"
        assert page.evaluate("""() => {
            const c = document.createElement('canvas').getContext('2d');
            c.beginPath();
            c.roundRect(0,0,80,40,15);
            return c.isPointInPath(40,20) && !c.isPointInPath(1,1);
        }""")
        assert page.evaluate("typeof window.react") == "function", errors
        for key in page.evaluate("Object.keys(words)"):
            page.evaluate("key => react(key,true,true,450,225,80,48,1)", key)
            page.wait_for_timeout(210)
            assert page.evaluate("!/[ぁ-ヿ]/.test(document.body.textContent)"), key
        for center, direction in [(74, -1), (826, 1)]:
            assert page.evaluate("""([x, dir]) => {
                react('seek',true,true,x,210,48,48,dir);
                const r = anchor.getBoundingClientRect();
                return [r.left + r.width/2, r.top + r.height/2, Sakuga.FX.stats().items > 0];
            }""", [center, direction]) == [center, 210, True]
        page.evaluate("() => { for (let i=0; i<500; i++) react('seek',true,true,400,220,48,48,i%2?1:-1) }")
        # Let the final coalesced burst run, then check lettering cleanup without animation events.
        page.wait_for_timeout(120)
        page.evaluate("""() => {
            const el = document.createElement('div');
            el.className='sk-w';
            document.body.appendChild(el);
        }""")
        page.wait_for_timeout(3200)
        assert not errors, errors
        assert not requests, requests
        assert page.evaluate('Sakuga.FX.stats().items') == 0
        assert page.evaluate('document.querySelectorAll(".sk-w").length') == 0
        print('Older Canvas:' if legacy else 'Current Canvas:', 'Player moves and 500 rapid seeks passed. No network requests or retained effects.')
        page.close()
    browser.close()
