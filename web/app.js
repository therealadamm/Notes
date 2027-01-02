// supabase.js is supabase-js 2.121.0 from npm (dist/umd), kept here so nobody else's server can change it
const { createClient } = window.supabase;

// Same Supabase project as the phone app. The publishable key is meant to be public;
// the database only lets your signed-in account see its own notes.
const sb = createClient('https://ruiswtdduencfkbhobmh.supabase.co', 'sb_publishable_aejaLtlTh0B4R7dGgif_Yw_pvzDBG8J');

// Label colours, one per label. Coral is left out because it means urgent. Same list and order as the phone app's Glass.kt
const LABEL_COLORS = ['#F2C14E', '#E58FB0', '#A98BF0', '#7FB2F0', '#6FD1C4', '#F0A067', '#C3D86B'];
const app = document.getElementById('app');
let user = null, notes = new Map(), bin = new Map(), filter = null, query = '', openId = null;
let showLabels = false, showTicked = false, showBin = false, menu = null, editId = null;
const pending = new Set(); // notes with unsaved changes; cloud updates for them wait
let lastId = 0;
const newId = () => { const t = Date.now(); lastId = t > lastId ? t : lastId + 1; return lastId; };
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const svg = {
  list: '<svg width="24" height="24" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6.5l1.8 1.8 3.2-3.4M4 15.5l1.8 1.8 3.2-3.4M12.5 7H20M12.5 16H20" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  back: '<svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true"><path d="M15 5l-7 7 7 7" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  trash: '<svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  check: '<svg width="14" height="14" viewBox="0 0 12 12" aria-hidden="true"><path d="M2.5 6.2l2.3 2.3 4.7-5" fill="none" stroke="#0B0E14" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  x: '<svg width="16" height="16" viewBox="0 0 14 14" aria-hidden="true"><path d="M3.5 3.5l7 7M10.5 3.5l-7 7" stroke="currentColor" stroke-width="1.5" stroke-linecap="round"/></svg>',
  plus: '<svg width="22" height="22" viewBox="0 0 20 20" aria-hidden="true"><path d="M10 4v12M4 10h12" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>',
  pin: '<svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true"><path d="M9 3.5h6l-1 5.5 3.5 3.5V14h-11v-1.5L10 9z" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"/><path d="M12 14v6.5" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>',
  pinOn: '<svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true"><path d="M9 3.5h6l-1 5.5 3.5 3.5V14h-11v-1.5L10 9z" fill="currentColor" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"/><path d="M12 14v6.5" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>',
  write: '<svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 4H6a2 2 0 00-2 2v12a2 2 0 002 2h12a2 2 0 002-2v-6M18.4 3.6a2 2 0 012.9 2.9L12.5 15.200 9 16l.8-3.500z" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  more: '<svg width="24" height="24" viewBox="0 0 24 24" aria-hidden="true" fill="currentColor"><circle cx="5" cy="12" r="1.8"/><circle cx="12" cy="12" r="1.8"/><circle cx="19" cy="12" r="1.8"/></svg>',
  menu: '<svg width="24" height="24" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 9.500l6 6 6-6" fill="none" stroke="#8A93A3" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  search: '<svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="6.5" fill="none" stroke="currentColor" stroke-width="1.7"/><path d="M16 16l4 4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>',
  up: '<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><path d="M3.5 10L8 5.5 12.5 10" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  down: '<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><path d="M3.5 6L8 10.5 12.5 6" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  flag: '<svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 21V4.5M5 4.5h11l-2 4 2 4H5" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  flagOn: '<svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 4.5h11l-2 4 2 4H5z" fill="currentColor"/><path d="M5 21V4.5" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>',
  chev: '<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><path d="M6 3.5L10.5 8 6 12.5" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>',
};

/* ---------- data ---------- */
function rowToNote(r) {
  return { id: Number(r.id), kind: r.kind, title: r.title || '', body: r.body || '', items: r.items || [],
           color: r.color || 0, labels: r.labels || [], pinned: !!r.pinned, deleted: !!r.deleted, updated: Number(r.updated) };
}
const isEmpty = (n) => !n.title.trim() && !n.body.trim() && !n.items.length;
const KEEP_DELETED = 30 * 864e5;
/* Puts a note where it belongs. A deleted one with nothing in it is gone for good */
function place(n, live = notes, gone = bin) {
  live.delete(n.id); gone.delete(n.id);
  if (!n.deleted) live.set(n.id, n); else if (!isEmpty(n)) gone.set(n.id, n);
}
async function load() {
  const { data, error } = await sb.from('notes_app').select('*');
  if (error) return toast('Could not load your notes. Check your connection');
  const live = new Map(), gone = new Map();
  data.forEach((r) => place(rowToNote(r), live, gone));
  pending.forEach((id) => { const mine = notes.get(id) || bin.get(id); if (mine) place(mine, live, gone); });
  notes = live; bin = gone;
  [...bin.values()].filter((n) => !pending.has(n.id) && n.updated < Date.now() - KEEP_DELETED).forEach((n) => purge(n.id));
  render(openId == null);
}
const saveTimers = new Map(), lastSave = new Map();
let sending = Promise.resolve(); // one save at a time, so an older copy can never land after a newer one
function save(n, now = false) {
  n.updated = Date.now(); // for sorting until the server sends its own stamp back
  pending.add(n.id);
  clearTimeout(saveTimers.get(n.id));
  const mark = {};
  lastSave.set(n.id, mark);
  const push = async () => {
    if (lastSave.get(n.id) !== mark) return;
    setStatus('Saving...');
    const { data, error } = await sb.from('notes_app').upsert({
      user_id: user.id, id: n.id, kind: n.kind, title: n.title, body: n.body, items: n.items,
      color: n.color, labels: n.labels, pinned: !!n.pinned, updated: 0, deleted: !!n.deleted,
    }, { onConflict: 'user_id,id' }).select('updated').single();
    if (lastSave.get(n.id) !== mark) return; // changed again meanwhile; that save is on its way
    if (error) {
      toast('Not saved yet. Trying again');
      saveTimers.set(n.id, setTimeout(send, 5000));
      return;
    }
    saveTimers.delete(n.id);
    pending.delete(n.id);
    n.updated = Number(data.updated);
    setStatus('Saved');
    if (openId === n.id) render(false); // the list beside the open note
  };
  const send = () => { sending = sending.then(push, push); };
  if (now) send(); else saveTimers.set(n.id, setTimeout(send, 600));
}
window.addEventListener('beforeunload', (e) => { if (pending.size) e.preventDefault(); });
function trash(n) {
  n.deleted = true;
  place(n);
  save(n, true);
  toast('Note moved to Recently deleted', () => restore(n));
}
function restore(n) {
  n.deleted = false;
  place(n);
  save(n, true);
  render(false);
}
async function purge(id) {
  bin.delete(id);
  await sb.from('notes_app').upsert({
    user_id: user.id, id, kind: 'TEXT', title: '', body: '', items: [], color: 0, labels: [], pinned: false, updated: 0, deleted: true,
  }, { onConflict: 'user_id,id' });
}
/* Says what just happened, with Undo when it can be taken back */
function toast(text, undo) {
  const el = document.querySelector('.toast');
  el.innerHTML = `<span>${esc(text)}</span>${undo ? '<button class="link">Undo</button>' : ''}`;
  el.hidden = false;
  if (undo) el.querySelector('button').onclick = () => { el.hidden = true; undo(); };
  clearTimeout(toast.t);
  toast.t = setTimeout(() => { el.hidden = true; }, 5000);
}
function setStatus(t) {
  let el = document.querySelector('.status');
  if (!el) return;
  el.textContent = t;
  clearTimeout(setStatus.t);
  setStatus.t = setTimeout(() => { el.textContent = ''; }, 2500);
}
const allLabels = () => [...new Map([...notes.values()].flatMap((n) => n.labels).map((l) => [l.toLowerCase(), l])).values()]
  .sort((a, b) => a.toLowerCase().localeCompare(b.toLowerCase()));

/* ---------- what a card says ----------
   Display only: nothing here is written back. Same rules as the phone app's NoteText.kt, so change both together. */
const flat = (t) => t.slice(0, 400).replace(/\s+/g, ' ').trim();
/* A note without a title borrows its first item, first line, or first sentence if that line is long */
function cardText(n) {
  const named = n.title.trim();
  if (n.kind === 'LIST') {
    const open = n.items.filter((i) => !i.done);
    const rows = [...open.filter((i) => i.urgent), ...open.filter((i) => !i.urgent)].map((i) => i.text.trim()).filter(Boolean);
    const join = (l) => flat(l.join(', ').replace(/([?!.,;:]), /g, '$1 '));
    if (named) return { title: named, preview: n.items.length ? join(rows) : 'Empty list' };
    return { title: rows[0] || n.items.find((i) => i.done && i.text.trim())?.text.trim() || 'Empty list', preview: join(rows.slice(1)) };
  }
  const body = n.body.trim();
  if (named) return { title: named, preview: flat(body) || 'Empty note' };
  if (!body) return { title: 'Empty note', preview: '' };
  const [raw, ...more] = body.split('\n'), rest = more.join('\n');
  const line = raw.replace(/^\s*(?:[-•*]|\d+[.)])\s+/, '').trim() || raw.trim();
  const at = line.length > 80 ? line.slice(15).search(/[.!?]\s/) : -1;
  if (at < 0) return { title: line, preview: flat(rest) };
  return { title: line.slice(0, at + 16).replace(/\.$/, ''), preview: flat(line.slice(at + 16) + ' ' + rest) };
}
const has = (t, q) => t.toLowerCase().includes(q.toLowerCase());
const matches = (n, q) => [n.title, n.body, ...n.items.map((i) => i.text), ...n.labels].some((t) => has(t, q));
/* For search results: swap the preview for the line that matched, unless the heading already shows the match */
function searchText(n, q) {
  const card = cardText(n);
  if (has(card.title, q)) return card;
  const lines = n.kind === 'LIST' ? [...n.items.filter((i) => !i.done), ...n.items.filter((i) => i.done)].map((i) => i.text) : n.body.split('\n');
  const hit = lines.find((l) => has(l, q))?.trim();
  if (!hit) return card;
  const at = hit.toLowerCase().indexOf(q.toLowerCase());
  const cut = at > 24 ? hit.lastIndexOf(' ', at - 12) : -1;
  return { ...card, preview: cut < 0 ? hit.slice(0, 400) : '…' + hit.slice(cut + 1).slice(0, 400) };
}
const marked = (t, q) => q
  ? t.split(new RegExp('(' + q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + ')', 'gi')).map((p, i) => i % 2 ? `<mark>${esc(p)}</mark>` : esc(p)).join('')
  : esc(t);
/* One colour slot per label. The name picks the slot, and when two names want the same one, the label with the
   oldest note keeps it. So the phone and the website agree without storing anything. */
function labelSlots(list, count) {
  const oldest = new Map(), out = new Map();
  list.forEach((n) => n.labels.forEach((l) => { const k = l.toLowerCase(); oldest.set(k, Math.min(oldest.get(k) ?? n.id, n.id)); }));
  [...oldest].sort((a, b) => a[1] - b[1] || (a[0] < b[0] ? -1 : 1)).forEach(([label]) => {
    let h = 0;
    for (let i = 0; i < label.length; i++) h = (Math.imul(h, 31) + label.charCodeAt(i)) | 0;
    let slot = ((h % count) + count) % count;
    const used = [...out.values()];
    if (out.size < count) while (used.includes(slot)) slot = (slot + 1) % count;
    out.set(label, slot);
  });
  return out;
}
/* Today, Previous 7 days, then the month. Same rules as NoteText.kt */
const daysAgo = (at) => Math.round((new Date().setHours(0, 0, 0, 0) - new Date(at).setHours(0, 0, 0, 0)) / 864e5);
const part = (at, o) => new Date(at).toLocaleDateString('en-US', o);
function dateGroup(at) {
  const ago = daysAgo(at), year = new Date(at).getFullYear();
  return ago <= 0 ? 'Today' : ago <= 7 ? 'Previous 7 days' : part(at, { month: 'long' }) + (year === new Date().getFullYear() ? '' : ' ' + year);
}
function whenText(at) {
  const ago = daysAgo(at);
  return ago <= 0 ? new Date(at).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })
    : ago <= 7 ? part(at, { weekday: 'short' }) : new Date(at).getDate() + ' ' + part(at, { month: 'short' });
}
let slots = new Map(); // refreshed on every render
const labelColor = (l) => LABEL_COLORS[slots.get(l.toLowerCase())] || 'var(--secondary)';
const dot = (l) => `<span class="ldot" style="--c:${labelColor(l)}"></span>`;
const boxColor = (n) => n.labels.length ? labelColor(n.labels[0]) : 'var(--muted)';

/* ---------- sign in ---------- */
function renderLogin(msg = '') {
  app.innerHTML = `
  <main class="login">
    <form class="glass" id="login">
      <h1>Notes</h1>
      <p>Sign in with the same email and password as Pocket Reader.</p>
      <label class="sr" for="email">Email</label>
      <input class="field" id="email" type="email" autocomplete="username" placeholder="Email" required>
      <label class="sr" for="pw">Password</label>
      <input class="field" id="pw" type="password" autocomplete="current-password" placeholder="Password" required>
      <div class="error" role="alert">${esc(msg)}</div>
      <button class="primary" type="submit">Sign in</button>
      <button class="textbtn" type="button" id="forgot" style="align-self:center;border:0;background:none">Forgot password?</button>
    </form>
  </main>`;
  document.getElementById('forgot').onclick = async () => {
    const em = document.getElementById('email').value.trim();
    const err = document.querySelector('.error');
    if (!em) { err.textContent = 'Type your email first'; return; }
    const { error } = await sb.auth.resetPasswordForEmail(em, { redirectTo: location.origin + location.pathname });
    err.style.color = error ? '' : 'var(--secondary)';
    err.textContent = error ? error.message : 'Check your email for a reset link';
  };
  document.getElementById('login').onsubmit = async (e) => {
    e.preventDefault();
    const btn = e.target.querySelector('button');
    btn.disabled = true; btn.textContent = 'Signing in...';
    const { error } = await sb.auth.signInWithPassword({ email: document.getElementById('email').value.trim(), password: document.getElementById('pw').value });
    if (error) renderLogin(error.message.includes('Invalid') ? 'Wrong email or password' : error.message);
  };
}

function renderNewPassword(msg = '') {
  app.innerHTML = `
  <main class="login">
    <form class="glass" id="setpw">
      <h1>New password</h1>
      <p>Pick a new password. It works for Notes and Pocket Reader.</p>
      <label class="sr" for="npw">New password</label>
      <input class="field" id="npw" type="password" autocomplete="new-password" placeholder="New password, 8+ characters" minlength="8" required>
      <div class="error" role="alert">${esc(msg)}</div>
      <button class="primary" type="submit">Save password</button>
    </form>
  </main>`;
  document.getElementById('setpw').onsubmit = async (e) => {
    e.preventDefault();
    const { error } = await sb.auth.updateUser({ password: document.getElementById('npw').value });
    if (error) return renderNewPassword(error.message);
    recovering = false;
    history.replaceState(null, '', location.pathname);
    load(); listen();
  };
}
let recovering = false;

/* ---------- touch and mouse gestures ---------- */
let movedAt = 0;
/* Swipe a row sideways to run an action. With onDrag, hold it (or pull it up or down with a mouse) to move it. */
function gestures(el, { left, right, onDrag, onDrop }) {
  const face = el.querySelector('.face'), under = el.querySelector('.under');
  el.addEventListener('click', (e) => { if (Date.now() - movedAt < 350) { e.stopPropagation(); e.preventDefault(); } }, true);
  el.addEventListener('pointerdown', (e) => {
    if (e.button || e.target.closest('textarea')) return;
    let x = e.clientX, y = e.clientY, dx = 0, mode = null, hold = null;
    const lift = () => { mode = 'drag'; el.classList.add('held'); navigator.vibrate?.(12); };
    if (onDrag && e.pointerType !== 'mouse') hold = setTimeout(lift, 320);
    const noScroll = (t) => { if (mode === 'drag' && t.cancelable) t.preventDefault(); };
    const move = (m) => {
      const mx = m.clientX - x, my = m.clientY - y;
      if (!mode) {
        if (Math.abs(my) > 8 && Math.abs(my) > Math.abs(mx)) { if (onDrag && e.pointerType === 'mouse') lift(); else return end(); }
        else if (Math.abs(mx) > 10) { mode = 'swipe'; clearTimeout(hold); face.style.transition = 'none'; }
        else return;
      }
      if (mode === 'drag') { y += onDrag(m.clientY - y); el.style.transform = `translateY(${m.clientY - y}px)`; return; }
      dx = right ? mx : Math.min(0, mx);
      const act = dx > 0 ? right : left;
      face.style.transform = `translateX(${dx}px)`;
      under.style.cssText = `visibility:visible;justify-content:${dx > 0 ? 'flex-start' : 'flex-end'};background:var(--${dx > 0 ? 'accent' : 'danger'})`;
      under.textContent = act.name;
    };
    const end = (u) => {
      clearTimeout(hold);
      removeEventListener('pointermove', move); removeEventListener('pointerup', end); removeEventListener('pointercancel', end); removeEventListener('touchmove', noScroll);
      if (!mode) return;
      movedAt = Date.now();
      if (mode === 'drag') { el.classList.remove('held'); el.style.transform = ''; onDrop(); return; }
      face.style.transition = ''; face.style.transform = '';
      if (u?.type === 'pointerup' && Math.abs(dx) > 88) (dx > 0 ? right : left).run();
      else setTimeout(() => { under.style.visibility = ''; }, 220);
    };
    addEventListener('pointermove', move); addEventListener('pointerup', end); addEventListener('pointercancel', end);
    addEventListener('touchmove', noScroll, { passive: false });
  });
}

/* ---------- home ---------- */
/* Ticking in the list counts as an edit. Notes ticked on this visit keep their place, and the ticked item
   stays a moment, so nothing jumps under your finger. */
const held = new Map(), justTicked = new Set();
const at = (n) => held.get(n.id) ?? n.updated;
function tickInList(n, item) {
  if (!held.has(n.id)) held.set(n.id, n.updated);
  item.done = !item.done;
  if (item.done) { justTicked.add(item.id); setTimeout(() => { justTicked.delete(item.id); render(false); }, 800); } else justTicked.delete(item.id);
  save(n, true);
  render(openId === n.id);
}
const same = (a, b) => a?.toLowerCase() === b?.toLowerCase();
const navRow = (act, color, text, count, on) => `<button ${act} aria-current="${!!on}"><span class="ldot" style="--c:${color}"></span><span class="t">${esc(text)}</span><span class="n">${count}</span></button>`;

function render(withEditor = true) {
  if (!user) return renderLogin();
  const all = [...notes.values()], labels = allLabels();
  slots = labelSlots(all, LABEL_COLORS.length);
  const label = labels.find((l) => same(l, filter));
  if (!label) filter = null;
  const q = query.trim();
  const shown = all.filter((n) => (!label || n.labels.some((l) => same(l, label))) && (!q || matches(n, q))).sort((a, b) => at(b) - at(a));
  const groups = new Map();
  if (q) { if (shown.length) groups.set(`${shown.length} found`, shown); }
  else [...shown.filter((n) => n.pinned), ...shown.filter((n) => !n.pinned)].forEach((n) => {
    const g = n.pinned ? 'Pinned' : dateGroup(at(n));
    groups.set(g, [...(groups.get(g) || []), n]);
  });
  const urgent = q ? [] : shown.flatMap((n) => n.items.filter((i) => i.urgent && (!i.done || justTicked.has(i.id))).map((i) => ({ n, i })));
  const nav = (gap) => navRow('data-filter=""', 'var(--text)', 'All notes', all.length, !label && !showBin) + gap
    + labels.map((l) => navRow(`data-filter="${esc(l)}"`, labelColor(l), l, all.filter((n) => n.labels.some((x) => same(x, l))).length, l === label && !showBin)).join('')
    + (gap ? '<div class="end"></div>' : '')
    + navRow('data-bin', 'var(--faint)', 'Recently deleted', bin.size, showBin)
    + '<button data-signout><span class="ldot" style="visibility:hidden"></span><span class="t">Sign out</span></button>';
  const search = document.activeElement?.id === 'search' ? document.activeElement.selectionStart : null;

  app.innerHTML = `
  <div class="home">
    <nav class="side" aria-label="Labels">${nav(labels.length ? '<h3>Labels</h3>' : ' ')}</nav>
    <main>
      ${showBin ? binHtml() : `
      <div class="titlerow"><h1><button class="plain big" id="labelBtn" aria-haspopup="true" aria-expanded="${menu === 'labels'}"><span>${esc(label || 'Notes')}</span>${svg.menu}</button></h1>
        ${menu === 'labels' ? `<button class="scrim" aria-label="Close menu"></button><div class="menu">${nav('')}</div>` : ''}</div>
      ${urgent.length ? `<section><h2 class="hot">Urgent</h2>${urgent.map(({ n, i }) => `<div class="hotrow urgent ${i.done ? 'done' : ''}" data-note="${n.id}" data-item="${i.id}">
        <button class="check" aria-label="${i.done ? 'Untick' : 'Tick'} ${esc(i.text)}"><span class="box">${i.done ? svg.check : ''}</span></button>
        <button class="plain"><span class="what">${esc(i.text)}</span><span class="from">${esc(n.title)}</span></button></div>`).join('')}</section>` : ''}
      ${[...groups].map(([name, rows]) => `<section><h2>${name}</h2><div class="group">${rows.map((n) => rowHtml(n, q, label)).join('')}</div></section>`).join('')}
      <div class="foot">${!all.length ? '<strong>Nothing jotted yet</strong>Use the green button to write, or the one beside it for a checklist'
        : !shown.length ? `${label ? `Nothing in ${esc(label)} matches` : 'No note matches'} "${esc(q)}"${label ? '<br><button class="link" data-filter="" data-keep>Search all notes</button>' : ''}`
        : q ? '' : 'Swipe a note right to pin it, left to delete it'}</div>`}
    </main>
    <div class="pane-empty">Pick a note to open it here</div>
  </div>
  <div class="dock frost">
    <label for="search">${svg.search}<span class="sr">Search notes</span><input id="search" type="search" enterkeyhint="search" placeholder="${label ? `Search in ${esc(label)}` : 'Search'}" value="${esc(query)}" autocomplete="off"></label>
    ${query ? `<button class="icon" id="clear" aria-label="Clear search">${svg.x}</button>`
      : `<button class="icon" id="newList" aria-label="New checklist">${svg.list}</button><button class="icon go" id="newText" aria-label="New note">${svg.write}</button>`}
  </div>`;

  const $ = (id) => document.getElementById(id);
  const to = (change) => { change(); menu = null; held.clear(); scrollTo(0, 0); render(false); };
  app.querySelectorAll('[data-filter]').forEach((b) => b.onclick = () => to(() => { filter = b.dataset.filter || null; showBin = false; }));
  app.querySelectorAll('[data-bin]').forEach((b) => b.onclick = () => to(() => { showBin = true; }));
  app.querySelectorAll('[data-signout]').forEach((b) => b.onclick = () => sb.auth.signOut());
  if ($('labelBtn')) $('labelBtn').onclick = () => { if (!matchMedia('(min-width: 1000px)').matches) { menu = 'labels'; render(false); } };
  app.querySelector('.scrim')?.addEventListener('click', () => { menu = null; render(false); });
  const box = $('search');
  box.oninput = () => { query = box.value; showBin = false; scrollTo(0, 0); render(false); };
  box.onkeydown = (e) => { if (e.key === 'Enter') box.blur(); };
  if (search != null) { box.focus(); box.setSelectionRange(search, search); }
  if ($('clear')) $('clear').onclick = () => { query = ''; render(false); };
  if ($('newText')) { $('newText').onclick = () => create('TEXT'); $('newList').onclick = () => create('LIST'); }
  if ($('binBack')) $('binBack').onclick = () => to(() => { showBin = false; });
  app.querySelectorAll('[data-restore]').forEach((b) => b.onclick = () => { restore(bin.get(Number(b.dataset.restore))); toast('Note restored'); });
  app.querySelectorAll('.hotrow').forEach((el) => {
    const n = notes.get(Number(el.dataset.note));
    el.querySelector('.check').onclick = () => tickInList(n, n.items.find((i) => i.id === Number(el.dataset.item)));
    el.querySelector('.plain').onclick = () => openNote(n.id);
  });
  app.querySelectorAll('.row').forEach((el) => {
    const n = notes.get(Number(el.dataset.id));
    el.querySelector('.face').onclick = () => openNote(n.id);
    el.querySelectorAll('.check').forEach((c) => c.onclick = (e) => { e.stopPropagation(); tickInList(n, n.items.find((i) => i.id === Number(c.dataset.item))); });
    gestures(el, {
      left: { name: 'Delete', run: () => { if (openId === n.id) shut(); trash(n); render(false); } },
      right: { name: n.pinned ? 'Unpin' : 'Pin', run: () => { n.pinned = !n.pinned; save(n, true); toast(n.pinned ? 'Pinned to the top' : 'Unpinned'); render(openId === n.id); } },
    });
  });
  document.body.classList.toggle('editing-note', openId != null);
  if (openId == null) document.querySelector('.overlay')?.remove();
  else if (withEditor) renderEditor();
}
/* A checklist shows its first items with boxes you can tick. A text note shows its first lines as writing. */
function rowHtml(n, q, openLabel) {
  const list = n.kind === 'LIST', card = q ? searchText(n, q) : cardText(n);
  const live = n.items.filter((i) => !i.done || justTicked.has(i.id)), hits = q ? n.items.filter((i) => has(i.text, q)) : [];
  const items = (hits.length ? hits : live).slice(0, 3);
  const more = !list ? '' : !n.items.length ? 'Empty list' : !live.length ? 'All done' : !q && live.length > 3 ? `${live.length - 3} more` : '';
  // Inside a label its own name would be on every note, so only the others are shown
  const labels = n.labels.filter((l) => !same(l, openLabel));
  const bare = list && !n.title.trim();
  return `<div class="row swipe" data-id="${n.id}" aria-current="${n.id === openId}"><div class="under" aria-hidden="true"></div><div class="face">
    <button class="plain head"><span class="name ${bare ? 'none' : ''}">${bare ? 'Untitled list' : marked(card.title, q)}</span><span class="when">${whenText(at(n))}</span></button>
    ${list ? items.map((i) => `<div class="todo ${i.done ? 'done' : ''} ${i.urgent && !i.done ? 'urgent' : ''}" style="--c:${boxColor(n)}">
      <button class="check" data-item="${i.id}" aria-label="${i.done ? 'Untick' : 'Tick'} ${esc(i.text)}"><span class="box">${i.done ? svg.check : ''}</span></button><span class="what">${marked(i.text, q)}</span></div>`).join('')
      : card.preview ? `<p class="text">${marked(card.preview, q)}</p>` : ''}
    ${labels.length || more ? `<div class="meta">${labels.map((l) => dot(l) + `<span>${esc(l)}</span>`).join('')}${more ? `<span class="more">${more}</span>` : ''}</div>` : ''}
  </div></div>`;
}
function binHtml() {
  const rows = [...bin.values()].sort((a, b) => b.updated - a.updated);
  return `<div style="display:flex;align-items:center;margin-left:-14px"><button class="icon" id="binBack" aria-label="Back to notes">${svg.back}</button></div>
    <h1 class="big">Recently deleted</h1>
    <p class="sub">${rows.length ? 'Notes stay here for 30 days, then they are removed' : 'Nothing here. Deleted notes stay for 30 days'}</p>
    ${rows.map((n) => {
      const left = Math.min(30, Math.floor((n.updated + KEEP_DELETED - Date.now()) / 864e5) + 1);
      return `<div class="binrow"><div><strong>${esc(cardText(n).title)}</strong><small>${left <= 1 ? 'Last day' : `${left} days left`}</small></div><button class="link" data-restore="${n.id}">Restore</button></div>`;
    }).join('')}`;
}

/* ---------- editor ---------- */
function create(kind) {
  const n = { id: newId(), kind, title: '', body: '', items: [], color: 0, labels: filter ? [filter] : [], pinned: false, updated: Date.now() };
  finish();
  notes.set(n.id, n);
  openNote(n.id, true);
}
/* Wraps up the open note: keeps a half-typed item, drops blank items and an empty note */
function finish() {
  const n = notes.get(openId);
  if (!n) return;
  const add = document.getElementById('addItem')?.value.trim();
  if (add) n.items.push({ id: newId(), text: add, done: false });
  const blank = n.items.some((i) => !i.text.trim());
  if (blank) n.items = n.items.filter((i) => i.text.trim());
  if (isEmpty(n)) { notes.delete(n.id); if (lastSave.has(n.id)) { n.deleted = true; save(n, true); } }
  else if (add || blank || pending.has(n.id)) save(n, true);
}
function shut() { openId = null; editId = null; menu = null; document.querySelector('.overlay')?.remove(); }
function openNote(id, isNew = false) {
  if (openId != null && openId !== id) finish();
  shut();
  openId = id; showLabels = false; showTicked = false;
  held.clear();
  document.querySelector('.toast').hidden = true;
  render(false);
  renderEditor(isNew, true);
}
function closeNote() { finish(); shut(); render(); }
function renderEditor(isNew = false, fresh = false) {
  const was = document.querySelector('.overlay'), scroll = fresh ? 0 : was?.scrollTop || 0, draft = !fresh && was?.querySelector('#addItem')?.value;
  was?.remove();
  const n = notes.get(openId);
  if (!n) { openId = null; return; }
  const ov = document.createElement('div');
  ov.className = 'overlay' + (fresh ? '' : ' still');
  ov.innerHTML = `
  <div class="editor" role="region" aria-label="Note">
    <div class="ed-top">
      <button class="icon" id="close" aria-label="Back to notes">${svg.back}</button>
      <span class="gap"></span>
      <button class="icon" id="pinBtn" aria-label="${n.pinned ? 'Unpin' : 'Pin'}" aria-pressed="${!!n.pinned}">${n.pinned ? svg.pinOn : svg.pin}</button>
      <button class="icon" id="moreBtn" aria-label="More" aria-haspopup="true" aria-expanded="${menu === 'more'}">${svg.more}</button>
      ${menu === 'more' ? `<button class="scrim" aria-label="Close menu"></button><div class="menu">
        <button id="labelsItem"><span class="t">Labels</span><span class="n">${esc(n.labels.join(', ') || 'None')}</span></button>
        <button id="del" class="bad"><span class="t">Delete note</span></button></div>` : ''}
    </div>
    <label class="sr" for="title">Title</label>
    <input class="title" id="title" placeholder="Title" value="${esc(n.title)}" autocomplete="off">
    <button class="plain metarow" id="metaBtn" aria-expanded="${showLabels}">${n.labels.map((l) => dot(l) + `<b>${esc(l)}</b>`).join('')}<span>Edited ${daysAgo(n.updated) <= 0 ? 'today, ' : ''}${whenText(n.updated)}</span></button>
    ${showLabels ? labelsHtml(n) : ''}
    ${n.kind === 'TEXT'
      ? `<label class="sr" for="bodytext">Note</label><textarea class="bodytext" id="bodytext" placeholder="Start writing">${esc(n.body)}</textarea>`
      : '<div id="items"></div>'}
  </div>`;
  document.body.appendChild(ov);
  const $ = (s) => ov.querySelector(s);
  $('#close').onclick = closeNote;
  $('#pinBtn').onclick = () => { n.pinned = !n.pinned; save(n, true); render(); };
  $('#moreBtn').onclick = () => { menu = 'more'; renderEditor(); };
  $('.scrim')?.addEventListener('click', () => { menu = null; renderEditor(); });
  $('#labelsItem')?.addEventListener('click', () => { menu = null; showLabels = true; renderEditor(); });
  $('#del')?.addEventListener('click', () => { shut(); if (isEmpty(n)) notes.delete(n.id); else trash(n); render(); });
  $('#metaBtn').onclick = () => { showLabels = !showLabels; renderEditor(); };
  $('#title').oninput = (e) => { n.title = e.target.value; save(n); };
  if (showLabels) wireLabels(ov, n);
  if (n.kind === 'TEXT') {
    const ta = $('#bodytext');
    const grow = () => { ta.style.height = 'auto'; ta.style.height = ta.scrollHeight + 'px'; };
    grow();
    ta.oninput = () => { n.body = ta.value; grow(); save(n); };
    ta.onkeydown = (e) => { if (e.key === 'Enter' && !e.shiftKey && continueList(ta)) { e.preventDefault(); n.body = ta.value; grow(); save(n); } };
    if (isNew) ta.focus();
  } else {
    renderItems(n, isNew ? 'addItem' : null);
    if (draft) $('#addItem').value = draft;
  }
  ov.scrollTop = scroll;
}
/* Box and text only. The tools show up under the one item being edited. */
function renderItems(n, focus = null) {
  const box = document.getElementById('items');
  if (!box) return;
  const draft = document.getElementById('addItem')?.value || '';
  const open = n.items.filter((i) => !i.done), ticked = n.items.filter((i) => i.done);
  const row = (i) => {
    const on = i.id === editId && !i.done;
    return `<div class="item swipe ${i.done ? 'done' : ''} ${i.urgent && !i.done ? 'urgent' : ''} ${on ? 'editing' : ''}" data-id="${i.id}" style="--c:${i.done ? 'var(--faint)' : boxColor(n)}"><div class="under" aria-hidden="true"></div><div class="face">
      <div class="line"><button class="check" aria-label="${i.done ? 'Untick' : 'Tick'} ${esc(i.text)}"><span class="box">${i.done ? svg.check : ''}</span></button>
        ${on ? `<label class="sr" for="edit">Edit item</label><textarea id="edit" rows="1">${esc(i.text)}</textarea>`
             : `<button class="plain what">${esc(i.text)}</button>${i.urgent && !i.done ? svg.flagOn : ''}`}</div>
      ${on ? `<div class="tools"><button class="flag" aria-pressed="${!!i.urgent}">${i.urgent ? svg.flagOn : svg.flag}Urgent</button>
        <button class="icon up" aria-label="Move up">${svg.up}</button><button class="icon down" aria-label="Move down">${svg.down}</button>
        <button class="icon del" aria-label="Delete item">${svg.trash}</button><span class="gap"></span><button class="link ok">Done</button></div>` : ''}
    </div></div>`;
  };
  box.innerHTML = open.map(row).join('') + `
    <label class="add" for="addItem">${svg.plus}<span class="sr">Add item</span><input id="addItem" placeholder="Add item" enterkeyhint="done" autocomplete="off"></label>
    ${ticked.length ? `<button class="ticked-toggle" id="tickedToggle" aria-expanded="${showTicked}"><span style="display:grid;width:24px;place-items:center;transform:rotate(${showTicked ? 90 : 0}deg)">${svg.chev}</span>${ticked.length} ticked</button>` : ''}
    ${showTicked ? ticked.map(row).join('') : ''}`;
  const endEdit = () => {
    const i = n.items.find((x) => x.id === editId);
    editId = null;
    if (i && !i.text.trim()) { n.items = n.items.filter((x) => x !== i); save(n, true); }
  };
  const drop = (item) => {
    const k = n.items.indexOf(item);
    if (editId === item.id) editId = null;
    n.items = n.items.filter((i) => i !== item);
    save(n, true); renderItems(n);
    toast('Item deleted', () => { n.items.splice(k, 0, item); save(n, true); if (openId === n.id) renderItems(n); render(false); });
  };
  // Swaps with the next open item up or down; ticked items keep their place
  const step = (item, dir) => {
    const live = n.items.filter((i) => !i.done), other = live[live.indexOf(item) + dir];
    if (!other) return null;
    const a = n.items.indexOf(item), b = n.items.indexOf(other);
    [n.items[a], n.items[b]] = [other, item];
    return other;
  };
  box.querySelectorAll('.item').forEach((el) => {
    const item = n.items.find((i) => i.id === Number(el.dataset.id));
    el.querySelector('.check').onclick = () => { endEdit(); item.done = !item.done; save(n, true); renderItems(n); };
    el.querySelector('.what')?.addEventListener('click', () => {
      if (item.done) { item.done = false; save(n, true); return renderItems(n); }
      endEdit(); editId = item.id; renderItems(n, 'edit');
    });
    const swipe = { left: { name: 'Delete', run: () => drop(item) } };
    if (!item.done) Object.assign(swipe, {
      // Only the neighbour's row moves in the page, so the held one never loses the finger
      onDrag: (dy) => {
        let used = 0;
        for (;;) {
          const dir = dy - used > 0 ? 1 : -1, next = dir > 0 ? el.nextElementSibling : el.previousElementSibling;
          if (!next?.classList.contains('item') || next.classList.contains('done') || Math.abs(dy - used) < next.offsetHeight * 0.6) return used;
          if (!step(item, dir)) return used;
          used += dir * next.offsetHeight;
          if (dir > 0) el.before(next); else el.after(next);
        }
      },
      onDrop: () => { save(n, true); render(false); },
    });
    gestures(el, swipe);
    const ta = el.querySelector('textarea');
    if (!ta) return;
    const grow = () => { ta.style.height = 'auto'; ta.style.height = ta.scrollHeight + 'px'; };
    const move = (dir) => { if (step(item, dir)) { save(n, true); renderItems(n, 'edit'); } };
    grow();
    ta.oninput = () => { item.text = ta.value.replace(/\n+/g, ' '); grow(); save(n); };
    ta.onkeydown = (e) => {
      if (e.key === 'Enter') { e.preventDefault(); endEdit(); renderItems(n); }
      if (e.altKey && (e.key === 'ArrowUp' || e.key === 'ArrowDown')) { e.preventDefault(); move(e.key === 'ArrowUp' ? -1 : 1); }
    };
    el.querySelector('.flag').onclick = () => {
      // Flagged items jump to the top of the list; unflagged ones drop to just below the flagged group
      endEdit();
      item.urgent = !item.urgent;
      const rest = n.items.filter((i) => i !== item);
      rest.splice(item.urgent ? 0 : rest.findLastIndex((i) => i.urgent && !i.done) + 1, 0, item);
      n.items = rest;
      save(n, true); renderItems(n);
    };
    el.querySelector('.up').onclick = () => move(-1);
    el.querySelector('.down').onclick = () => move(1);
    el.querySelector('.del').onclick = () => drop(item);
    el.querySelector('.ok').onclick = () => { endEdit(); renderItems(n); };
  });
  const add = document.getElementById('addItem');
  add.value = draft;
  add.onfocus = () => { if (editId != null) { endEdit(); renderItems(n, 'addItem'); } };
  add.onkeydown = (e) => {
    if (e.key !== 'Enter' || !add.value.trim()) return;
    n.items.push({ id: newId(), text: add.value.trim(), done: false });
    add.value = '';
    save(n, true); renderItems(n, 'addItem');
  };
  document.getElementById('tickedToggle')?.addEventListener('click', () => { showTicked = !showTicked; renderItems(n); });
  if (focus) { const f = document.getElementById(focus); f.focus(); f.setSelectionRange(f.value.length, f.value.length); }
}
function labelsHtml(n) {
  const labels = [...new Map([...allLabels(), ...n.labels].map((l) => [l.toLowerCase(), l])).values()];
  return `<div class="labels">${labels.map((l) => `<button class="chip" data-label="${esc(l)}" aria-pressed="${n.labels.some((x) => same(x, l))}" style="--c:${labelColor(l)}">${dot(l)}${esc(l)}</button>`).join('')}
    <label class="sr" for="newLabel">New label</label><input class="newlabel" id="newLabel" placeholder="New label, then Enter" autocomplete="off"></div>`;
}
function wireLabels(ov, n) {
  ov.querySelectorAll('[data-label]').forEach((b) => b.onclick = () => toggleLabel(n, b.dataset.label));
  const nl = ov.querySelector('#newLabel');
  nl.onkeydown = (e) => { if (e.key === 'Enter' && nl.value.trim()) toggleLabel(n, nl.value.trim(), true); };
}
function toggleLabel(n, l, onlyAdd = false) {
  const on = n.labels.some((x) => same(x, l));
  if (on && onlyAdd) return renderEditor();
  n.labels = on ? n.labels.filter((x) => !same(x, l)) : [...n.labels, l];
  save(n, true);
  render();
}

/* "1. " -> "2. ", "a) " -> "b) ", "- " -> "- ". Enter on an empty item ends the list. */
function continueList(ta) {
  const { value: v, selectionStart: s, selectionEnd: e } = ta;
  if (s !== e) return false;
  const lineStart = v.lastIndexOf('\n', s - 1) + 1;
  const line = v.slice(lineStart, s);
  let m, next;
  if ((m = line.match(/^(\s*)(\d+)([.)])\s+(.*)$/))) next = m[1] + (Number(m[2]) + 1) + m[3] + ' ';
  else if ((m = line.match(/^(\s*)([a-yA-Y])([.)])\s+(.*)$/))) next = m[1] + String.fromCharCode(m[2].charCodeAt(0) + 1) + m[3] + ' ';
  else if ((m = line.match(/^(\s*)([-•*])\s+(.*)$/))) next = m[1] + m[2] + ' ';
  else return false;
  const rest = m[m.length - 1];
  if (!rest.trim()) {
    ta.value = v.slice(0, lineStart) + v.slice(s);
    ta.selectionStart = ta.selectionEnd = lineStart;
  } else {
    ta.value = v.slice(0, s) + '\n' + next + v.slice(s);
    ta.selectionStart = ta.selectionEnd = s + 1 + next.length;
  }
  return true;
}

document.addEventListener('keydown', (e) => { if (e.key !== 'Escape') return;
  if (menu) { menu = null; render(); } else if (openId != null) closeNote();
});

/* ---------- live updates from the phone ---------- */
function listen() {
  sb.channel('notes_app').on('postgres_changes', { event: '*', schema: 'public', table: 'notes_app' }, ({ new: r }) => {
    if (!r || r.id == null) return;
    const id = Number(r.id);
    if (pending.has(id)) return; // our own unsaved change wins; it will be sent shortly
    place(rowToNote(r));
    if (openId === id) {
      const typing = document.querySelector('.overlay')?.contains(document.activeElement);
      if (r.deleted) shut();
      render(r.deleted || !typing);
    } else render(false);
  }).subscribe();
}

sb.auth.onAuthStateChange((event, session) => {
  const was = user?.id;
  user = session?.user ?? null;
  if (event === 'PASSWORD_RECOVERY') { recovering = true; return renderNewPassword(); }
  if (recovering) return;
  if (!user) { notes = new Map(); bin = new Map(); shut(); return renderLogin(); }
  if (was !== user.id) { load(); listen(); }
});
window.addEventListener('focus', () => { if (user && openId == null && document.activeElement?.id !== 'search') load(); });
