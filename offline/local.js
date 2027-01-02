// Work Notes: everything the offline version does differently from web/app.js. build.py joins the two.
// Text is in this browser's local storage and pictures in IndexedDB, on this computer only. Nothing is sent anywhere.

/* ---------- saving ---------- */
// These names never change: they are where the notes from every earlier version are
const STORE = 'work-notes-v1', BACKUP_AT = 'work-notes-last-backup';
const blankNote = { pinned: false, deleted: false, labels: [], items: [], color: 0, body: '', title: '', kind: 'TEXT' };
let loadedOk = false, unsafe = false;
function readStore() {
  const raw = localStorage.getItem(STORE);
  const live = new Map(), gone = new Map();
  try {
    JSON.parse(raw || '[]').forEach((n) => place({ ...blankNote, ...n }, live, gone));
    loadedOk = true;
  } catch {
    // Never write over notes we could not read: keep the original aside
    try { localStorage.setItem(STORE + '-unreadable', raw); } catch { unsafe = true; }
    toast('Could not read the saved notes. Use Restore with your latest backup');
  }
  notes = live; bin = gone;
}
function load() {
  // The notes as the older version left them, kept once before this version writes anything
  const raw = localStorage.getItem(STORE), before = STORE + '-before-v5';
  try { if (raw && !localStorage.getItem(before)) localStorage.setItem(before, raw); } catch {}
  readStore();
  [...bin.values()].filter((n) => n.updated < Date.now() - KEEP_DELETED).forEach((n) => purge(n.id));
  render();
  tidyPictures();
}
const changed = new Set(), lastSave = new Set(); // ids still to write, and ids written on this visit
let timer = null;
function writeNow() {
  clearTimeout(timer);
  if (!changed.size || unsafe) return;
  try {
    // Only the notes changed here are replaced, so a second tab's notes stay as they are
    let all = new Map();
    try { all = new Map(JSON.parse(localStorage.getItem(STORE) || '[]').map((n) => [n.id, n])); } catch {}
    changed.forEach((id) => { const n = notes.get(id) || bin.get(id); if (n) all.set(id, n); else all.delete(id); });
    localStorage.setItem(STORE, JSON.stringify([...all.values()]));
    changed.clear();
    setStatus('Saved');
    if (openId != null) render(false); // the list beside the open note
  } catch { toast('Not saved: browser storage is full. Click Back up now'); }
}
function save(n, now = false) {
  n.updated = Date.now();
  changed.add(n.id); lastSave.add(n.id);
  clearTimeout(timer);
  if (now) writeNow(); else timer = setTimeout(writeNow, 250);
}
function purge(id) { bin.delete(id); changed.add(id); writeNow(); }
addEventListener('beforeunload', writeNow);
addEventListener('pagehide', writeNow);
// Another Work Notes tab saved something
addEventListener('storage', (e) => { if (e.key === STORE && !changed.size && openId == null) { readStore(); render(false); } });

/* ---------- pictures ---------- */
const PIC_DB = 'work-notes-pictures';
let picDb = null;
function openPics() {
  return picDb ??= new Promise((ok, bad) => {
    const r = indexedDB.open(PIC_DB, 1);
    r.onupgradeneeded = () => r.result.createObjectStore('pics', { keyPath: 'id' });
    r.onsuccess = () => ok(r.result);
    r.onerror = () => { picDb = null; bad(r.error); };
  });
}
async function picStore(mode, work) {
  const db = await openPics();
  return new Promise((ok, bad) => {
    const t = db.transaction('pics', mode), req = work(t.objectStore('pics'));
    t.oncomplete = () => ok(req?.result);
    t.onerror = t.onabort = () => bad(t.error);
  });
}
const picUrls = new Map();
async function picUrl(id) {
  if (!picUrls.has(id)) {
    const r = await picStore('readonly', (st) => st.get(id));
    if (!r) return null;
    picUrls.set(id, URL.createObjectURL(new Blob([r.data], { type: r.type })));
  }
  return picUrls.get(id);
}
/* Fill in every picture placeholder under root */
function showPictures(root) {
  root.querySelectorAll('img[data-pic]').forEach(async (img) => {
    if (img.getAttribute('src')) return;
    const url = await picUrl(img.dataset.pic).catch(() => null);
    if (url) img.src = url;
    else { img.classList.add('lost'); img.alt = 'Picture not found on this laptop'; }
  });
}
const PIC_TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/gif', 'image/bmp'];
const loadImage = (url) => new Promise((ok, bad) => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => bad(new Error('bad image')); i.src = url; });
/* Save a pasted picture. Very large ones are shrunk so storage and backups stay small. */
async function addPicture(blob) {
  if (!PIC_TYPES.includes(blob.type)) throw new Error('type');
  const url = URL.createObjectURL(blob);
  let out = blob;
  try {
    const im = await loadImage(url), MAX = 2200;
    const scale = Math.min(1, MAX / Math.max(im.naturalWidth, im.naturalHeight));
    if (blob.type !== 'image/gif' && (scale < 1 || blob.size > 500000)) {
      const cv = document.createElement('canvas');
      cv.width = Math.max(1, Math.round(im.naturalWidth * scale)); cv.height = Math.max(1, Math.round(im.naturalHeight * scale));
      cv.getContext('2d').drawImage(im, 0, 0, cv.width, cv.height);
      const small = await new Promise((r) => cv.toBlob(r, 'image/webp', 0.92));
      if (small && (scale < 1 || small.size < blob.size)) out = small;
    }
  } finally { URL.revokeObjectURL(url); }
  const id = 'p' + newId() + Math.random().toString(36).slice(2, 7);
  const data = await out.arrayBuffer();
  await picStore('readwrite', (st) => st.put({ id, type: out.type, data, at: Date.now() }));
  return id;
}
const picsIn = (html) => [...String(html || '').matchAll(/data-pic="([\w-]+)"/g)].map((m) => m[1]);
/* Drop pictures no note uses any more (only ones older than a day, and only if notes loaded properly) */
async function tidyPictures() {
  if (!loadedOk || !notes.size) return;
  try {
    const used = new Set([...notes.values(), ...bin.values()].flatMap((n) => picsIn(n.html)));
    const all = await picStore('readonly', (st) => st.getAll());
    for (const r of all) if (!used.has(r.id) && Date.now() - r.at > 86400000) await picStore('readwrite', (st) => st.delete(r.id));
  } catch {}
}

/* ---------- rich text ---------- */
const textToHtml = (t) => String(t || '').split('\n').map((l) => `<p>${esc(l) || '<br>'}</p>`).join('');
const KEEP = { P: 'p', DIV: 'p', BLOCKQUOTE: 'p', PRE: 'p', SECTION: 'p', ARTICLE: 'p', H1: 'h1', H2: 'h2', H3: 'h3', H4: 'h3', H5: 'h3', H6: 'h3',
  B: 'b', STRONG: 'b', I: 'i', EM: 'i', U: 'u', S: 's', STRIKE: 's', DEL: 's', UL: 'ul', OL: 'ol', LI: 'li', BR: 'br',
  TABLE: 'table', THEAD: 'thead', TBODY: 'tbody', TR: 'tr', TD: 'td', TH: 'th' };
const DROP = new Set(['SCRIPT', 'STYLE', 'META', 'LINK', 'TITLE', 'HEAD', 'IFRAME', 'OBJECT', 'EMBED', 'SVG', 'NOSCRIPT', 'TEMPLATE', 'BUTTON', 'SELECT']);
const BLOCK = /^(P|H1|H2|H3|UL|OL|TABLE)$/;
/* Rebuild HTML keeping only plain formatting and our own pictures: no scripts, links, styles or remote images */
function cleanInto(from, to, foreign) {
  from.childNodes.forEach((c) => {
    if (c.nodeType === 3) {
      const t = foreign ? c.data.replace(/[\t\r\n ]+/g, ' ') : c.data;
      if (t) to.append(t);
      return;
    }
    if (c.nodeType !== 1 || DROP.has(c.tagName.toUpperCase())) return;
    const tag = c.tagName.toUpperCase();
    if (tag === 'IMG') {
      if (!/^[\w-]+$/.test(c.dataset.pic || '')) return;
      const img = document.createElement('img');
      img.dataset.pic = c.dataset.pic;
      if (/^[sml]$/.test(c.dataset.size || '')) img.dataset.size = c.dataset.size;
      to.append(img);
      return;
    }
    let target = to;
    const name = KEEP[tag];
    if (name) {
      target = document.createElement(name);
      if (tag === 'OL' && Number(c.getAttribute('start')) > 1) target.setAttribute('start', Number(c.getAttribute('start')));
      if (tag === 'TD' || tag === 'TH') ['colspan', 'rowspan'].forEach((k) => { const v = Number(c.getAttribute(k)); if (v > 1 && v < 100) target.setAttribute(k, v); });
      to.append(target);
    }
    if (foreign && c.style && !/^H[1-6]$/.test(tag)) {
      const st = c.style, wrap = (el) => { const e = document.createElement(el); target.append(e); target = e; };
      if (/^(bold|[6-9]00)$/.test(st.fontWeight) && name !== 'b') wrap('b');
      if (st.fontStyle === 'italic' && name !== 'i') wrap('i');
    }
    cleanInto(c, target, foreign);
  });
}
/* Top level must be blocks; loose text gets its own paragraph, nested paragraphs are flattened */
function toBlocks(root) {
  root.querySelectorAll('p').forEach((p) => { if (p.querySelector('p,h1,h2,h3,ul,ol,table')) p.replaceWith(...p.childNodes); });
  const out = document.createElement('div');
  let run = null;
  [...root.childNodes].forEach((c) => {
    if (c.nodeType === 1 && BLOCK.test(c.tagName)) { run = null; out.append(c); return; }
    if (c.nodeType === 1 && c.tagName === 'BR') { if (!run) { const p = document.createElement('p'); p.append(c); out.append(p); } run = null; return; }
    if (!run && c.nodeType === 3 && !c.data.trim()) return;
    if (!run) { run = document.createElement('p'); out.append(run); }
    run.append(c);
  });
  out.querySelectorAll('p,h1,h2,h3').forEach((p) => { if (!p.textContent && !p.querySelector('img,br')) p.append(document.createElement('br')); });
  return out;
}
function cleanHtml(node, foreign = false) {
  const box = document.createElement('div');
  cleanInto(node, box, foreign);
  return toBlocks(box).innerHTML;
}
const parseHtml = (h) => new DOMParser().parseFromString(String(h || ''), 'text/html').body;
/* Plain text of a note, for search and the card preview */
function htmlToText(html) {
  const lines = [];
  const walk = (el) => [...el.children].forEach((c) => {
    if (c.tagName === 'UL' || c.tagName === 'OL') {
      let k = Number(c.getAttribute('start')) || 1;
      [...c.children].forEach((li) => { lines.push((c.tagName === 'OL' ? k++ + '. ' : '• ') + li.textContent); });
    } else if (c.tagName === 'TABLE') c.querySelectorAll('tr').forEach((r) => lines.push([...r.children].map((d) => d.textContent.trim()).join('  ')));
    else { c.querySelectorAll('br').forEach((b) => { if (b.nextSibling) b.replaceWith('\n'); }); if (c.textContent || !c.querySelector('img')) lines.push(c.textContent); }
  });
  walk(parseHtml(html));
  return lines.join('\n').replace(/\u00a0/g, ' ').trimEnd();
}

/* ---------- backup ---------- */
const toBase64 = (buf) => new Promise((ok) => { const r = new FileReader(); r.onload = () => ok(r.result.slice(r.result.indexOf(',') + 1)); r.readAsDataURL(new Blob([buf])); });
async function backup() {
  writeNow();
  const pictures = {};
  try {
    const used = new Set([...notes.values(), ...bin.values()].flatMap((n) => picsIn(n.html)));
    for (const id of used) {
      const r = await picStore('readonly', (st) => st.get(id));
      if (r) pictures[id] = { type: r.type, data: await toBase64(r.data) };
    }
  } catch { if (!confirm('The pictures could not be read. Back up the text only?')) return; }
  const blob = new Blob([JSON.stringify({ app: 'work-notes', version: 2, saved: new Date().toISOString(), notes: [...notes.values(), ...bin.values()], pictures })], { type: 'application/json' });
  const a = document.createElement('a');
  const d = new Date();
  a.href = URL.createObjectURL(blob);
  a.download = `work-notes-backup-${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}.json`;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 10000);
  localStorage.setItem(BACKUP_AT, String(Date.now()));
  render(false);
}
async function restoreBackup(file) {
  let data, list;
  try {
    data = JSON.parse(await file.text());
    list = Array.isArray(data) ? data : data.notes;
    if (!Array.isArray(list)) throw new Error();
  } catch { alert('That file is not a Work Notes backup.'); return; }
  if (!confirm(`Restore ${list.length} notes from this backup? Notes with the same ID are replaced, others are kept.`)) return;
  try {
    for (const [id, p] of Object.entries(data.pictures || {})) {
      if (!/^[\w-]+$/.test(id) || !PIC_TYPES.includes(p.type)) continue;
      const bytes = Uint8Array.from(atob(p.data), (c) => c.charCodeAt(0));
      await picStore('readwrite', (st) => st.put({ id, type: p.type, data: bytes.buffer, at: Date.now() }));
    }
  } catch { toast('Some pictures could not be restored'); }
  list.forEach((n) => {
    if (!n || n.id == null) return;
    const id = Number(n.id);
    if (!id) return;
    const note = { ...blankNote, ...n, id, kind: n.kind === 'LIST' ? 'LIST' : 'TEXT', title: String(n.title ?? ''), body: String(n.body ?? ''), labels: (n.labels || []).map(String), updated: Number(n.updated) || Date.now(),
      items: (n.items || []).map((i) => ({ id: Number(i.id) || newId(), text: String(i.text ?? ''), done: !!i.done, urgent: !!i.urgent })) };
    if (note.html != null) note.html = cleanHtml(parseHtml(note.html));
    place(note);
    changed.add(id);
  });
  writeNow();
  render();
  toast('Backup restored');
}
function backupNote() {
  const at = Number(localStorage.getItem(BACKUP_AT) || 0), days = Math.floor((Date.now() - at) / 864e5);
  return !at ? { text: 'Not yet', due: notes.size > 0 } : { text: days < 1 ? 'Today' : days === 1 ? 'Yesterday' : `${days} days ago`, due: days >= 7 };
}

/* ---------- text boxes that grow, so long lines wrap ---------- */
function fit(t) { t.style.height = 'auto'; t.style.height = t.scrollHeight + 'px'; }
function oneLine(t) {
  if (!/[\r\n]/.test(t.value)) return;
  const at = t.selectionStart;
  t.value = t.value.replace(/\r?\n|\r/g, ' ');
  t.selectionStart = t.selectionEnd = at;
}
window.addEventListener('resize', () => document.querySelectorAll('.overlay textarea').forEach(fit));

/* ---------- rich note editor ---------- */
function toolbarHtml() {
  const b = (cmd, label, inner, key = '') => `<button type="button" data-cmd="${cmd}" aria-pressed="false" aria-label="${label}" title="${label}${key ? ' (' + key + ')' : ''}">${inner}</button>`;
  return `<div class="fmt" role="toolbar" aria-label="Formatting">
    ${b('p', 'Normal text', 'Text')}${b('h1', 'Heading 1', 'H1')}${b('h2', 'Heading 2', 'H2')}${b('h3', 'Heading 3', 'H3')}<i class="sep"></i>
    ${b('bold', 'Bold', '<b>B</b>', 'Ctrl+B')}${b('italic', 'Italic', '<em>I</em>', 'Ctrl+I')}${b('underline', 'Underline', '<u>U</u>', 'Ctrl+U')}${b('strikeThrough', 'Strikethrough', '<s>S</s>')}<i class="sep"></i>
    ${b('insertUnorderedList', 'Bullet list', svg.ul)}${b('insertOrderedList', 'Numbered list', svg.ol)}<i class="sep"></i>
    <button type="button" data-cmd="picture" aria-label="Insert picture" title="Insert picture (or just paste one)">${svg.pic}</button>
  </div>`;
}
function wireRich(ov, n) {
  const ed = ov.querySelector('#bodytext'), bar = ov.querySelector('.fmt'), inner = ov.querySelector('.rich');
  const run = (cmd, val) => document.execCommand(cmd, false, val);
  run('defaultParagraphSeparator', 'p');
  ed.innerHTML = cleanHtml(parseHtml(n.html ?? textToHtml(n.body)));
  const blank = () => ed.classList.toggle('blank', !ed.textContent && !ed.querySelector('img,li,table,h1,h2,h3') && ed.children.length < 2);
  if (!ed.firstChild) ed.innerHTML = '<p><br></p>';
  // Always leave a line after a picture or table, so there is somewhere to type
  const tail = () => { const l = ed.lastElementChild; if (l && (l.tagName === 'TABLE' || (l.querySelector('img') && !l.textContent.trim()))) { const p = document.createElement('p'); p.append(document.createElement('br')); ed.append(p); } };
  const changed = () => {
    if (!ed.isConnected) return;
    liftLists(); tail(); showPictures(ed); blank();
    n.html = cleanHtml(ed); n.body = htmlToText(n.html);
    save(n); remember();
  };
  // The browser puts a new list inside the paragraph; make it stand on its own and keep the caret
  const liftLists = () => ed.querySelectorAll('p > ul, p > ol, h1 > ul, h1 > ol, h2 > ul, h2 > ol, h3 > ul, h3 > ol').forEach((l) => {
    const s = getSelection(), a = s.anchorNode, o = s.anchorOffset;
    l.parentNode.replaceWith(...l.parentNode.childNodes);
    if (a?.isConnected && ed.contains(a)) s.collapse(a, o);
  });

  /* Undo and redo that also cover pictures, sizes and moves */
  const pathTo = (node, off) => { const path = [off]; while (node && node !== ed) { path.unshift([...node.parentNode.childNodes].indexOf(node)); node = node.parentNode; } return node ? path : null; };
  const snap = () => { const s = getSelection(); return { html: ed.innerHTML, caret: ed.contains(s.anchorNode) ? pathTo(s.anchorNode, s.anchorOffset) : null }; };
  let past = [], future = [], now = null, lastAt = 0, lastLen = 0;
  const remember = () => {
    const next = snap();
    if (now && next.html === now.html) { now = next; return; }
    const len = ed.textContent.length, typing = Date.now() - lastAt < 700 && Math.abs(len - lastLen) === 1;
    if (now && !(typing && past.length)) { past.push(now); if (past.length > 200) past.shift(); }
    now = next; future = []; lastAt = Date.now(); lastLen = len;
  };
  const travel = (from, to) => {
    if (!from.length) return;
    to.push(now); now = from.pop(); lastAt = 0;
    ed.innerHTML = now.html;
    ed.querySelectorAll('img').forEach((i) => i.classList.remove('sel'));
    unpick(); showPictures(ed); blank();
    if (now.caret) {
      let el = ed; const path = [...now.caret], off = path.pop();
      for (const k of path) el = el.childNodes[k] || el;
      getSelection().collapse(el, Math.min(off, el.nodeType === 3 ? el.length : el.childNodes.length));
    }
    n.html = cleanHtml(ed); n.body = htmlToText(n.html); save(n);
  };
  ed.addEventListener('beforeinput', (e) => {
    if (e.inputType === 'historyUndo') { e.preventDefault(); travel(past, future); }
    if (e.inputType === 'historyRedo') { e.preventDefault(); travel(future, past); }
  });
  ed.addEventListener('keydown', (e) => {
    if (!(e.ctrlKey || e.metaKey) || e.altKey) return;
    const k = e.key.toLowerCase();
    if (k === 'z' || k === 'y') { e.preventDefault(); k === 'y' || e.shiftKey ? travel(future, past) : travel(past, future); }
  });
  tail(); showPictures(ed); blank(); now = snap();

  const caretBlock = () => {
    let el = getSelection().anchorNode;
    if (!el || !ed.contains(el)) return null;
    while (el && el !== ed && !(el.nodeType === 1 && /^(P|H1|H2|H3|LI|DIV|TD|TH)$/.test(el.tagName))) el = el.parentNode;
    return el === ed ? null : el;
  };
  const refresh = () => {
    if (!ed.isConnected) { document.removeEventListener('selectionchange', refresh); return; }
    if (!ed.contains(getSelection().anchorNode)) return;
    const block = caretBlock(), tag = block && /^H[123]$/.test(block.tagName) ? block.tagName.toLowerCase() : 'p';
    bar.querySelectorAll('[aria-pressed]').forEach((b) => {
      const c = b.dataset.cmd;
      b.setAttribute('aria-pressed', /^(p|h[123])$/.test(c) ? c === tag : c === 'bold' && tag !== 'p' ? false : document.queryCommandState(c));
    });
  };
  document.addEventListener('selectionchange', refresh);
  ed.addEventListener('input', changed);

  bar.onmousedown = (e) => e.preventDefault(); // keep the text selected while clicking a button
  bar.onclick = (e) => {
    const b = e.target.closest('[data-cmd]');
    if (!b) return;
    const c = b.dataset.cmd;
    if (!ed.contains(getSelection().anchorNode)) { ed.focus(); getSelection().selectAllChildren(ed); getSelection().collapseToEnd(); }
    if (c === 'picture') { keepRange(); ov.querySelector('#picFile').click(); return; }
    const was = Object.fromEntries(['bold', 'italic', 'underline', 'strikeThrough'].map((k) => [k, document.queryCommandState(k)]));
    if (/^(p|h[123])$/.test(c)) run('formatBlock', b.getAttribute('aria-pressed') === 'true' ? 'p' : c);
    else run(c);
    const marks = /^insert/.test(c) ? Object.keys(was) : [];
    changed();
    marks.forEach((k) => { if (document.queryCommandState(k) !== was[k]) run(k); }); // starting a list keeps bold/italic as they were
    refresh();
  };

  /* "1. " -> "2. ", "a) " -> "b) ", "- " -> "- ". Enter on an empty item ends the list. */
  ed.addEventListener('keydown', (e) => {
    if (e.key === 'Tab' && caretBlock()?.tagName === 'LI') { e.preventDefault(); run(e.shiftKey ? 'outdent' : 'indent'); return; }
    if (e.key !== 'Enter' || e.shiftKey || e.isComposing) return;
    const sel = getSelection(), p = caretBlock();
    if (!sel.isCollapsed || !p || p.tagName !== 'P') return;
    const r = document.createRange();
    r.setStart(p, 0); r.setEnd(sel.anchorNode, sel.anchorOffset);
    const line = r.toString().replace(/\u00a0/g, ' ');
    let m, next;
    if ((m = line.match(/^(\s*)(\d+)([.)])\s+(.*)$/))) next = m[1] + (Number(m[2]) + 1) + m[3] + ' ';
    else if ((m = line.match(/^(\s*)([a-yA-Y])([.)])\s+(.*)$/))) next = m[1] + String.fromCharCode(m[2].charCodeAt(0) + 1) + m[3] + ' ';
    else if ((m = line.match(/^(\s*)([-•*])\s+(.*)$/))) next = m[1] + m[2] + ' ';
    else return;
    e.preventDefault();
    if (!m[m.length - 1].trim() && !r.cloneContents().querySelector('img')) { sel.removeAllRanges(); sel.addRange(r); run('delete'); }
    else { run('insertParagraph'); run('insertText', next.replace(/ $/, '\u00a0')); }
  });

  /* ----- pasting and dropping ----- */
  let kept = null;
  const keepRange = () => { const s = getSelection(); kept = s.rangeCount && ed.contains(s.anchorNode) ? s.getRangeAt(0).cloneRange() : null; };
  const backToRange = () => { ed.focus(); if (kept && ed.contains(kept.startContainer)) { const s = getSelection(); s.removeAllRanges(); s.addRange(kept); } kept = null; };
  const insertPictures = async (blobs) => {
    let html = '';
    for (const b of blobs) {
      try { html += `<p><img data-pic="${await addPicture(b)}"></p>`; }
      catch (err) { toast(err.message === 'type' ? 'That picture type is not supported. Use PNG or JPG' : 'Could not save that picture. Browser storage may be full'); }
    }
    if (!html || !ed.isConnected) return;
    backToRange();
    putBlocks(html);
  };
  /* Insert whole paragraphs at the caret, splitting the paragraph it is in */
  const putBlocks = (html) => {
    const block = caretBlock();
    if (block && block.parentNode === ed) {
      if (!getSelection().isCollapsed) run('delete');
      const s = getSelection(), here = caretBlock() || block;
      const before = document.createRange(), after = document.createRange();
      before.selectNodeContents(here); before.setEnd(s.anchorNode, s.anchorOffset);
      after.selectNodeContents(here); after.setStart(s.anchorNode, s.anchorOffset);
      const has = (r) => { const f = r.cloneContents(); return !!f.textContent || !!f.querySelector?.('img'); };
      const frag = document.createElement('div');
      frag.innerHTML = html;
      const nodes = [...frag.childNodes], last = nodes[nodes.length - 1];
      if (has(before) && has(after)) { const second = here.cloneNode(false); second.append(after.extractContents()); here.after(...nodes, second); }
      else if (has(before)) here.after(...nodes);
      else if (has(after)) here.before(...nodes);
      else here.replaceWith(...nodes);
      changed();
      // Caret goes to the line after what was inserted
      let to = last.nextElementSibling;
      if (!to) { to = document.createElement('p'); to.append(document.createElement('br')); last.after(to); }
      s.collapse(to, 0);
      last.scrollIntoView({ block: 'nearest' });
    } else { run('insertHTML', html); changed(); }
  };
  const pasteHtml = async (raw) => {
    const doc = parseHtml(raw.replace(/<!--(StartFragment|EndFragment)-->/g, ''));
    let missed = 0;
    for (const img of [...doc.querySelectorAll('img')]) {
      if (/^[\w-]+$/.test(img.dataset.pic || '')) continue;
      const m = (img.getAttribute('src') || '').match(/^data:(image\/[a-z]+);base64,(.+)$/s);
      try {
        if (!m) throw new Error();
        img.dataset.pic = await addPicture(new Blob([Uint8Array.from(atob(m[2]), (c) => c.charCodeAt(0))], { type: m[1] }));
      } catch { missed++; }
    }
    const ours = /data-pic=/.test(raw);
    const box = parseHtml(cleanHtml(doc, !ours));
    if (!ed.isConnected) return;
    backToRange();
    if (box.children.length === 1 && box.firstElementChild.tagName === 'P' && !box.querySelector('img')) run('insertHTML', box.firstElementChild.innerHTML);
    else putBlocks(box.innerHTML);
    if (missed) toast('Text pasted. Copy the picture on its own, then paste it too');
  };
  ed.addEventListener('paste', (e) => {
    const d = e.clipboardData;
    const files = [...d.files].filter((f) => f.type.startsWith('image/'));
    const html = d.getData('text/html'), text = d.getData('text/plain');
    e.preventDefault();
    keepRange();
    const doc = html ? parseHtml(html) : null;
    if (doc && (doc.textContent.trim() || doc.querySelector('img[data-pic]'))) pasteHtml(html);
    else if (files.length) insertPictures(files);
    else if (/[\r\n]/.test(text)) { run('insertHTML', textToHtml(text.replace(/\r\n?/g, '\n').replace(/\n$/, ''))); changed(); }
    else if (text) run('insertText', text);
  });
  ed.addEventListener('dragover', (e) => { if ([...e.dataTransfer.types].includes('Files')) e.preventDefault(); });
  ed.addEventListener('drop', (e) => {
    const files = [...e.dataTransfer.files].filter((f) => f.type.startsWith('image/'));
    if (![...e.dataTransfer.types].includes('Files')) return;
    e.preventDefault();
    if (!files.length) return;
    const r = document.caretRangeFromPoint?.(e.clientX, e.clientY);
    kept = r && ed.contains(r.startContainer) ? r : null;
    insertPictures(files);
  });
  const file = ov.querySelector('#picFile');
  file.onchange = () => { insertPictures([...file.files]); file.value = ''; };

  /* ----- click a picture: size, move, view, delete ----- */
  let tools = null, picked = null;
  const unpick = () => { tools?.remove(); picked?.classList.remove('sel'); tools = picked = null; };
  const place = () => { if (tools) { const a = picked.getBoundingClientRect(), b = inner.getBoundingClientRect(); tools.style.left = Math.max(0, a.left - b.left) + 'px'; tools.style.top = Math.max(0, a.top - b.top + 8) + 'px'; } };
  const pick = (img) => {
    unpick();
    picked = img; img.classList.add('sel');
    tools = document.createElement('div');
    tools.className = 'pictools';
    const size = img.dataset.size || '';
    tools.innerHTML = [['s', 'Small'], ['m', 'Medium'], ['l', 'Full width']].map(([k, t]) => `<button type="button" data-s="${k}" aria-pressed="${size === k}">${t}</button>`).join('')
      + '<button type="button" data-a="up">Move up</button><button type="button" data-a="down">Move down</button><button type="button" data-a="view">View</button><button type="button" data-a="del" class="danger">Delete</button>';
    inner.append(tools); place();
    tools.onmousedown = (e) => e.preventDefault();
    tools.onclick = (e) => {
      const b = e.target.closest('button');
      if (!b) return;
      if (b.dataset.s) { img.dataset.size = b.dataset.s; changed(); pick(img); return; }
      let block = img;
      while (block.parentNode !== ed) block = block.parentNode;
      const go = b.dataset.a;
      if (go === 'view') return viewPicture(img);
      if (go === 'del') { unpick(); img.remove(); if (!block.textContent && !block.querySelector('img')) block.remove(); if (!ed.firstChild) ed.innerHTML = '<p><br></p>'; changed(); return; }
      // A picture sharing a line with text gets its own line before it moves
      if (block.textContent.trim() || block.querySelectorAll('img').length > 1) { const p = document.createElement('p'); go === 'up' ? block.before(p) : block.after(p); p.append(img); }
      else if (go === 'up') block.previousElementSibling?.before(block);
      else block.nextElementSibling?.after(block);
      changed(); pick(img); img.scrollIntoView({ block: 'nearest' });
    };
  };
  ed.addEventListener('click', (e) => { if (e.target.tagName === 'IMG') pick(e.target); else unpick(); });
  ed.addEventListener('dblclick', (e) => { if (e.target.tagName === 'IMG') viewPicture(e.target); });
  ed.addEventListener('input', unpick);
  ov.addEventListener('unpick', unpick);
}
function viewPicture(img) {
  const v = document.createElement('div');
  v.className = 'viewer';
  v.setAttribute('role', 'dialog'); v.setAttribute('aria-label', 'Picture');
  const big = document.createElement('img');
  big.src = img.src; big.alt = '';
  v.append(big);
  v.onclick = () => v.remove();
  document.body.append(v);
}
