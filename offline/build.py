"""Builds offline/Work-Notes.html from the website, so both look and work the same. Run: python3 offline/build.py

Everything goes into one file with no internet access. The website's sign-in and sync parts are swapped for local.js.
A change to web/app.js that touches a swapped part stops the build here instead of breaking the page."""
import base64
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WEB, HERE = ROOT / "web", ROOT / "offline"


def swap(s, old, new, times=1):
    assert s.count(old) == times, f"expected {times} of: {old[:90]}"
    return s.replace(old, new)


def cut(s, start, end, new=""):
    assert s.count(start) == 1, f"not found once: {start}"
    a = s.index(start)
    return s[:a] + new + s[s.index(end, a):]


b64 = lambda p: base64.b64encode(p.read_bytes()).decode()

# ---- the page
page = (WEB / "index.html").read_text()
css = page[page.index("<style>") + 7:page.index("</style>")]
css = re.sub(r"url\((fonts/[\w.-]+)\)", lambda m: f"url(data:font/woff2;base64,{b64(WEB / m[1])})", css)
css = cut(css, "/* Sign in */", "/* Shared pieces */") + (HERE / "local.css").read_text()

# ---- the script
js = (WEB / "app.js").read_text()
js = cut(js, "// supabase.js is", "// Label colours")
js = swap(js, "let user = null, notes", "let notes")
js = swap(js, "const isEmpty = (n) => !n.title.trim() && !n.body.trim() && !n.items.length;",
          "const isEmpty = (n) => !n.title.trim() && !n.body.trim() && !n.items.length && !picsIn(n.html).length;")
js = cut(js, "function rowToNote(r) {", "const isEmpty")
js = cut(js, "async function load() {", "function trash(n) {")
js = cut(js, "async function purge(id) {", "/* Says what just happened")
js = cut(js, "/* ---------- sign in ---------- */", "/* ---------- touch and mouse gestures")
js = js[:js.index("/* ---------- live updates from the phone")] + (HERE / "local.js").read_text() + "\nload();\n"
js = swap(js, "  if (!user) return renderLogin();\n", "")
# Names and previews for notes that hold only a picture
js = swap(js, "preview: flat(body) || 'Empty note' }", "preview: flat(body) || noText(n) }")
js = swap(js, "if (!body) return { title: 'Empty note', preview: '' };", "if (!body) return { title: noText(n), preview: '' };")
js = swap(js, "function cardText(n) {", "const noText = (n) => picsIn(n.html).length ? 'Picture' : 'Empty note';\nfunction cardText(n) {")
js = swap(js, "${marked(card.preview, q)}</p>` : ''}\n",
          "${marked(card.preview, q)}</p>` : ''}\n    ${picsIn(n.html).length ? `<img class=\"thumb\" data-pic=\"${picsIn(n.html)[0]}\" alt=\"\">` : ''}\n")
# Lists with something urgent come first, above pinned notes
js = swap(js, "else [...shown.filter((n) => n.pinned), ...shown.filter((n) => !n.pinned)].forEach((n) => {\n    const g = n.pinned ?",
          "else [...shown.filter(hot), ...shown.filter((n) => !hot(n) && n.pinned), ...shown.filter((n) => !hot(n) && !n.pinned)].forEach((n) => {\n    const g = hot(n) ? 'Priority' : n.pinned ?")
js = swap(js, "  const groups = new Map();\n", "  const groups = new Map(), hot = (n) => n.items.some((i) => i.urgent && !i.done);\n")
# Back up and Restore instead of Sign out
js = swap(js, "(gap ? '<div class=\"end\"></div>' : '')", "(gap ? '<h3 class=\"end\">Saved on this laptop only</h3>' : '')")
js = cut(js, "    + '<button data-signout>", "\n  const search",
         """    + `<button data-backup class="${backupNote().due ? 'due' : ''}"><span class="ldot" style="visibility:hidden"></span><span class="t">Back up</span><span class="n">${backupNote().text}</span></button>
      <button data-restorefile><span class="ldot" style="visibility:hidden"></span><span class="t">Restore a backup</span></button>`;""")
js = swap(js, "app.querySelectorAll('[data-signout]').forEach((b) => b.onclick = () => sb.auth.signOut());",
          "app.querySelectorAll('[data-backup]').forEach((b) => b.onclick = () => { menu = null; backup(); });\n"
          "  app.querySelectorAll('[data-restorefile]').forEach((b) => b.onclick = () => document.getElementById('restoreFile').click());\n"
          "  showPictures(app);")
# Titles and new items wrap when they're long
js = swap(js, '<input class="title" id="title" placeholder="Title" value="${esc(n.title)}" autocomplete="off">',
          '<textarea class="title" id="title" rows="1" placeholder="Title">${esc(n.title)}</textarea>')
js = swap(js, "$('#title').oninput = (e) => { n.title = e.target.value; save(n); };",
          "const title = $('#title');\n  fit(title);\n  title.oninput = () => { oneLine(title); n.title = title.value; fit(title); save(n); };\n"
          "  title.onkeydown = (e) => { if (e.key === 'Enter') { e.preventDefault(); $('#bodytext, #addItem')?.focus(); } };")
js = swap(js, '<input id="addItem" placeholder="Add item" enterkeyhint="done" autocomplete="off">', '<textarea id="addItem" rows="1" placeholder="Add item" enterkeyhint="done"></textarea>')
js = swap(js, "  add.onkeydown = (e) => {\n    if (e.key !== 'Enter' || !add.value.trim()) return;\n",
          "  fit(add);\n  add.oninput = () => { oneLine(add); fit(add); };\n  add.onpaste = (e) => { if (e.clipboardData.files.length && !e.clipboardData.getData('text/plain')) { e.preventDefault(); toast('Pictures go in a written note, not a checklist'); } };\n"
          "  add.onkeydown = (e) => {\n    if (e.key !== 'Enter') return;\n    e.preventDefault();\n    if (!add.value.trim()) return;\n")
# Written notes get formatting and pictures
js = swap(js, """<label class="sr" for="bodytext">Note</label><textarea class="bodytext" id="bodytext" placeholder="Start writing">${esc(n.body)}</textarea>`""",
          """${toolbarHtml()}<div class="rich"><div class="bodytext" id="bodytext" contenteditable="true" role="textbox" aria-multiline="true" aria-label="Note" data-placeholder="Start writing, or paste a picture"></div></div>
         <input type="file" id="picFile" accept="image/png,image/jpeg,image/webp,image/gif" multiple hidden>`""")
js = cut(js, "    const ta = $('#bodytext');\n", "  } else {\n    renderItems(n, isNew", "    wireRich(ov, n);\n    if (isNew) $('#bodytext').focus();\n")
js = cut(js, "function continueList(ta) {", "document.addEventListener('keydown', (e) => { if (e.key !== 'Escape') return;")
js = swap(js, "document.addEventListener('keydown', (e) => { if (e.key !== 'Escape') return;\n  if (menu)",
          "document.addEventListener('keydown', (e) => { if (e.key !== 'Escape') return;\n  const v = document.querySelector('.viewer');\n  if (v) v.remove();\n"
          "  else if (document.querySelector('.pictools')) document.querySelector('.overlay').dispatchEvent(new Event('unpick'));\n  else if (menu)")
js = swap(js, "const svg = {\n", """const svg = {
  pic: '<svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true"><rect x="3.5" y="5" width="17" height="14" rx="2.5" fill="none" stroke="currentColor" stroke-width="1.7"/><circle cx="9" cy="10" r="1.6" fill="currentColor"/><path d="M4.5 17.5l5-4.5 3 2.5 3.5-3.5 4 4" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/></svg>',
  ul: '<svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true"><path d="M9 6.5h11M9 12h11M9 17.5h11" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/><circle cx="4.5" cy="6.5" r="1.4" fill="currentColor"/><circle cx="4.5" cy="12" r="1.4" fill="currentColor"/><circle cx="4.5" cy="17.5" r="1.4" fill="currentColor"/></svg>',
  ol: '<svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true"><path d="M10 6.5h10M10 12h10M10 17.5h10" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/><path d="M3.5 5l1.5-1v5M3.3 15.2c.4-1.5 3-1.3 2.6.3-.2.9-1.6 1.6-2.6 3h2.8" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round"/></svg>',
""")
js = swap(js, "esc(label || 'Notes')", "esc(label || 'Work Notes')")

for word in ("http", "fetch", "XMLHttpRequest", "WebSocket", "sendBeacon", "import ", "eval(", "supabase", "sb."):
    assert word not in js and word not in css, f"{word} must not be in the offline page"

(HERE / "Work-Notes.html").write_text(f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<!-- This line makes the browser itself block every internet connection from this page. -->
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data: blob:; font-src data:; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'none'; form-action 'none'; base-uri 'none'">
<!-- Work Notes, version 5. Everything is saved in this browser on this computer. The long lines of letters are the app icon and the fonts. -->
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover, interactive-widget=resizes-content">
<meta name="theme-color" content="#0B0E14">
<title>Work Notes</title>
<link rel="icon" href="data:image/svg+xml;base64,{b64(WEB / 'icon.svg')}">
<style>{css}</style>
</head>
<body>
<div id="app"></div>
<div class="toast" role="status" hidden></div>
<div class="status" role="status"></div>
<input type="file" id="restoreFile" accept=".json,application/json" hidden>
<script>
{js}
document.getElementById('restoreFile').onchange = (e) => {{ if (e.target.files[0]) restoreBackup(e.target.files[0]); e.target.value = ''; }};
</script>
</body>
</html>
""")
print("Built offline/Work-Notes.html")
