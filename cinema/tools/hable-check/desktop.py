"""Test the assembled desktop frontend against an offline API boundary in Chromium."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import argparse
import shutil

parser = argparse.ArgumentParser()
parser.add_argument('output',type=Path)
args = parser.parse_args()
args.output.mkdir(parents=True,exist_ok=True)
dist = Path('meetube-windows/dist').resolve()
origin = "http://127.0.0.1:1420/"

def local(route):
    url = route.request.url
    if url.startswith(origin):
        asset = (dist / (url[len(origin):] or 'index.html')).resolve()
        if asset.is_relative_to(dist) and asset.is_file():
            return route.fulfill(path=asset)
    route.abort()

with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=shutil.which("chromium"),headless=True)
    for width in (1280,960):
        page = browser.new_page(viewport={'width':width,'height':760},reduced_motion="reduce")
        errors = []
        page.on("pageerror",lambda error:errors.append(str(error)))
        page.route("**/*",local)
        page.goto(origin)
        page.set_default_timeout(15000)
        page.get_by_role('button',name='Open Hable',exact=True).click()
        form=page.get_by_role('dialog',name='Hable')
        form.wait_for()
        assert form.bounding_box()['width'] <= 370
        page.screenshot(path=args.output / f'desktop-{width}.png')
        field=form.get_by_role('textbox',name='Hable command')
        field.fill('open https://example.com')
        field.press('Enter')
        assert 'Try' in form.get_by_role('status').inner_text()
        field.fill('pause')
        field.press('Enter')
        assert 'first' in form.get_by_role('status').inner_text()
        form.get_by_role('button',name='Settings',exact=True).click()
        form.wait_for(state='hidden')
        page.get_by_role('main').get_by_text('Liquid Glass & Appearance',exact=True).first.wait_for()
        for i in range(15):
            page.keyboard.press('Control+Shift+h')
            field.wait_for()
            if i==0: page.screenshot(path=args.output / f'desktop-settings-{width}.png')
            assert field.input_value() == ''
            page.keyboard.press('Escape')
            form.wait_for(state='hidden')
        assert not errors,errors
        print(width,'Desktop Hable keyboard, cancel, command and navigation checks passed',flush=True)
        page.close()
    browser.close()
