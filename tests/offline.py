"""Opens old Work Notes data with the new file, the way it happens on the laptop: same folder, same name, same browser profile.
Run: python3 tests/offline.py   (needs the git history, for the older versions)"""
import base64, json, shutil, subprocess, tempfile
from pathlib import Path
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
NEW = ROOT / "offline" / "Work-Notes.html"
OLD = {"v1": "e0bb75b", "v3": "2ee46af", "v4": "fa9c0af"}
PNG = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAYAAACNMs+9AAAAFUlEQVR42mNk+M9Qz0AEYBxVSF+FAAhKDveksOjmAAAAAElFTkSuQmCC")
RAW = "localStorage.getItem('work-notes-v1')"


def notes(pg):
    got = {n["title"]: n for n in json.loads(pg.evaluate(RAW))}
    for n in got.values():
        n.setdefault("deleted", False)
        for i in n["items"]: i.setdefault("urgent", False)
    return got


def open_page(ctx, path, log):
    pg = ctx.new_page()
    pg.on("pageerror", lambda e: log.append("error: " + str(e)))
    pg.on("request", lambda r: log.append("net: " + r.url) if not r.url.startswith(("file:", "data:", "blob:")) else None)
    pg.on("dialog", lambda d: d.accept())
    pg.goto(path.as_uri())
    return pg


def fill_old(pg, ver):
    pg.click("#newText"); pg.fill("#title", "Site survey")
    pg.click("#bodytext"); pg.keyboard.type("Rack 4 is full"); pg.keyboard.press("Enter"); pg.keyboard.type("Port 12 is free")
    if ver == "v4":
        pg.keyboard.press("Enter"); pg.keyboard.press("Control+b"); pg.keyboard.type("Ask for the key")
        pg.set_input_files("#picFile", {"name": "a.png", "mimeType": "image/png", "buffer": PNG}); pg.wait_for_selector("#bodytext img[src]")
    pg.click("#close")
    if ver == "v4":  # a note that is only a picture, no title
        pg.click("#newText"); pg.set_input_files("#picFile", {"name": "b.png", "mimeType": "image/png", "buffer": PNG}); pg.wait_for_selector("#bodytext img[src]"); pg.wait_for_timeout(400); pg.click("#close")
    pg.click("#newList"); pg.fill("#title", "ODF tasks")
    for t in ("Call vendor", "Label <b>fibres</b>", "Send report"): pg.fill("#addItem", t); pg.press("#addItem", "Enter")
    if ver != "v1": pg.hover(".item:nth-child(3)"); pg.click(".item:nth-child(3) .flag")
    pg.click("#styleBtn"); pg.click("[data-color='3']"); pg.fill("#newLabel", "TM project"); pg.press("#newLabel", "Enter")
    pg.click("#pinBtn"); pg.click("#close"); pg.wait_for_timeout(500)


with sync_playwright() as p:
    for ver, commit in OLD.items():
        tmp = Path(tempfile.mkdtemp()); page = tmp / "Work-Notes" / "Work-Notes.html"; page.parent.mkdir()
        page.write_bytes(subprocess.check_output(["git", "-C", ROOT, "show", f"{commit}:offline/Work-Notes.html"]))
        ctx = p.chromium.launch_persistent_context(tmp / "profile", viewport={"width": 1400, "height": 850}, accept_downloads=True)
        log = []
        pg = open_page(ctx, page, log); fill_old(pg, ver); before = pg.evaluate(RAW); old = notes(pg); pg.close()
        pics = len([n for n in old.values() if "data-pic" in n.get("html", "")])
        ctx.close()

        shutil.copy(NEW, page)  # the swap
        ctx = p.chromium.launch_persistent_context(tmp / "profile", viewport={"width": 1400, "height": 850}, accept_downloads=True)
        pg = open_page(ctx, page, log)
        assert pg.evaluate(RAW) == before, "opening the new version must not change anything"
        assert pg.evaluate("localStorage.getItem('work-notes-v1-before-v5')") == before
        assert pg.locator(".row").count() == len(old), ver
        assert pg.locator(".row .thumb[src^='blob:']").count() == pics, "pictures"
        if ver != "v1": assert pg.locator("h2").first.inner_text() == "Urgent" and pg.locator("section h2").nth(1).inner_text() == "Priority"
        pg.screenshot(path=f"/tmp/off-{ver}.png")

        # Edit: everything else in the store stays the same
        pg.click(".row:has-text('Site survey') .head"); pg.click("#bodytext p:first-child"); pg.keyboard.press("End"); pg.keyboard.type(" now"); pg.wait_for_timeout(500)
        new = notes(pg)
        assert new["Site survey"]["body"].startswith("Rack 4 is full now\nPort 12 is free"), new["Site survey"]["body"]
        if ver == "v4": assert "<b>Ask for the key</b>" in new["Site survey"]["html"] and "data-pic" in new["Site survey"]["html"]; pg.screenshot(path="/tmp/off-edit.png")
        assert new["ODF tasks"] == old["ODF tasks"]
        pg.click(".row:has-text('ODF tasks') .head"); assert pg.locator("#items .what").all_inner_texts().count("Label <b>fibres</b>") == 1

        # Long titles and items wrap
        pg.fill("#title", "ODF tasks " + "very long title " * 12); assert pg.evaluate("document.querySelector('#title').offsetHeight") > 70
        pg.fill("#title", "ODF tasks")
        pg.fill("#addItem", "long item " * 30); assert pg.evaluate("document.querySelector('#addItem').offsetHeight") > 70
        pg.fill("#addItem", "New one"); pg.press("#addItem", "Enter"); pg.wait_for_timeout(300)
        assert [i["text"] for i in notes(pg)["ODF tasks"]["items"]][-1] == "New one"

        # A second tab's note survives a save from this tab
        two = open_page(ctx, page, log); two.click("#newText"); two.fill("#title", "From tab two"); two.wait_for_timeout(400); two.close()
        pg.fill("#title", "ODF tasks 2"); pg.wait_for_timeout(400)
        assert {"From tab two", "ODF tasks 2", "Site survey"} <= set(notes(pg))

        # Delete goes to Recently deleted, and comes back with its picture
        pg.reload(); pg.click(".row:has-text('Site survey') .head"); pg.click("#moreBtn"); pg.click("#del")
        assert notes(pg)["Site survey"]["deleted"] is True
        pg.click(".side [data-bin]"); pg.click("[data-restore]"); assert not notes(pg)["Site survey"]["deleted"]
        pg.click(".side [data-filter='']")

        # Back up, lose everything, restore
        with pg.expect_download() as d: pg.click(".side [data-backup]")
        file = tmp / "backup.json"; d.value.save_as(file); full = notes(pg)
        assert "Today" in pg.inner_text(".side [data-backup]")
        pg.evaluate("localStorage.clear()"); pg.evaluate("new Promise(r => { const q = indexedDB.open('work-notes-pictures'); q.onsuccess = () => { const t = q.result.transaction('pics', 'readwrite'); t.objectStore('pics').clear(); t.oncomplete = r; } })")
        pg.reload(); assert pg.locator(".row").count() == 0
        pg.set_input_files("#restoreFile", file); pg.wait_for_selector(".row"); back = notes(pg); assert back == full, [(a, full[a], back.get(a)) for a in full if back.get(a) != full[a]]
        pg.reload(); pg.wait_for_timeout(300); assert pg.locator(".thumb[src^='blob:']").count() == pics

        # Going back to the old file still works
        page.write_bytes(subprocess.check_output(["git", "-C", ROOT, "show", "fa9c0af:offline/Work-Notes.html"]))
        pg.goto(page.as_uri()); assert pg.locator(".card").count() == len(full)
        assert not log, log
        ctx.close(); shutil.rmtree(tmp); print(ver, "to v5 OK")

    # Unreadable store: kept aside, never lost
    b = p.chromium.launch(); pg = b.new_page(); pg.goto(NEW.as_uri()); pg.evaluate("localStorage.setItem('work-notes-v1', '[{broken')"); pg.reload()
    pg.click("#newText"); pg.fill("#title", "x"); pg.wait_for_timeout(400)
    assert pg.evaluate("localStorage.getItem('work-notes-v1-unreadable')") == "[{broken"
    assert pg.evaluate("fetch('https://example.com').then(() => 'sent', () => 'stopped')") == "stopped"
    b.close()
print("offline OK")
