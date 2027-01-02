<p align="center"><img src="screenshots/icon.png" width="88" alt="Notes app icon"></p>

<h1 align="center">Notes</h1>

<p align="center">My own Google Keep: checklists and notes, with home screen widgets that open straight into typing.</p>

<p align="center">
  <img src="screenshots/home.png" width="170" alt="Notes grouped by date, with urgent items on top">
  <img src="screenshots/label.png" width="170" alt="The label menu under the title">
  <img src="screenshots/search.png" width="170" alt="Search results with the matching words marked">
  <img src="screenshots/list.png" width="170" alt="A checklist">
</p>

<p align="center"><img src="screenshots/desktop.png" width="700" alt="Notes on a computer: labels, the list, and the open note side by side"></p>

<p align="center"><sub>The website on a phone and on a computer, with made-up notes. The Android app looks the same.</sub></p>

## What it does

- A note is either a checklist or a block of text.
- Any note can sit on the Android home screen as a widget. Tap + and the keyboard is up, ready for the next item. You can tick items right on the widget.
- Notes are listed by date: Pinned, Today, Previous 7 days, then by month. Checklists show items you can tick right there, and written notes show their first lines in a different font.
- Swipe a note right to pin it, or left to delete it. Undo shows for a few seconds.
- Deleted notes stay in Recently deleted for 30 days and can be restored.
- In a checklist, hold an item to drag it, swipe it left to delete it, or tap it to edit. Urgent, move and delete only show for the item being edited.
- The title is also the label menu. Each label gets its own colour, the same on the phone and the website, and its checkboxes take that colour. Red means urgent. Colours start repeating after seven labels.
- Search is at the bottom, within reach of your thumb. It looks through titles, text, checklist items and labels, and marks what matched.
- The Android app has a Quick Settings tile called New note. It opens a blank note from anywhere.
- Sync between the phone and the web version is optional. Without signing in, the phone app keeps everything on the phone.

There are three versions in this repo:

| Version | Where | Good for |
|---|---|---|
| Android app | `app/` | Daily use, widgets |
| Website | `web/` | iPhone or computer, needs sync set up |
| Offline page | `offline/Work-Notes.html` | A computer with no sync. One file, and it blocks all internet connections. Same look as the website, plus formatted text, pasted pictures, and a backup file |

## Make your own copy

### The quick way: the offline page

Download [`offline/Work-Notes.html`](offline/Work-Notes.html) and open it in a browser. There's nothing to set up. Notes are saved in that browser on that computer, so keep the file in the same folder with the same name when you replace it with a newer one. Click **Back up** now and then: clearing the browser's data erases the notes.

### The Android app

1. Tap **Fork** at the top of this page, then open the **Actions** tab in your fork and turn workflows on.
2. In `app/src/main/java/com/adam/catat/MainActivity.kt`, change `REPO` from `therealadamm/Notes` to your own. If you skip this, the app will offer you my updates instead of yours.
3. Make your own signing key to replace `app/catat.jks`, and update the passwords in `app/build.gradle.kts`. The key here is public, so anyone could sign an app with it.
4. Go to **Actions > Build Notes > Run workflow**. When it finishes, open **Releases** in your fork on your phone and install `Notes.apk`. It needs Android 12 or newer.

After that, every push to `main` that touches more than the website builds a new version, and the app shows "New version ready" when you open it.

### Sync and the website

Sync uses a [Supabase](https://supabase.com) database, and mine only accepts my account, so you need your own. The free plan is enough.

1. Create a project. Under **Authentication**, add yourself as a user with an email and password, and turn off new sign-ups.
2. Open the **SQL Editor** and run this:

<details>
<summary>SQL to create the notes table</summary>

```sql
create table public.notes_app (
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  id bigint not null,
  kind text not null default 'TEXT' check (kind in ('LIST', 'TEXT')),
  title text not null default '',
  body text not null default '',
  items jsonb not null default '[]',
  color integer not null default 0,
  labels jsonb not null default '[]',
  updated bigint not null,
  deleted boolean not null default false,
  pinned boolean not null default false,
  primary key (user_id, id)
);

-- Each signed-in person can only see and change their own notes
alter table public.notes_app enable row level security;
create policy "own notes" on public.notes_app for all to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);
grant select, insert, update, delete on public.notes_app to authenticated;

-- The server sets the time, so two devices never disagree about which copy is newer
create function public.notes_app_stamp() returns trigger
language plpgsql set search_path = '' as $$
begin
  new.updated := (extract(epoch from clock_timestamp()) * 1000)::bigint;
  return new;
end;
$$;
create trigger notes_app_stamp before insert or update on public.notes_app
  for each row execute function public.notes_app_stamp();

-- Live updates on the website
alter publication supabase_realtime add table public.notes_app;
```

</details>

3. Copy your project URL and publishable key into `app/src/main/java/com/adam/catat/sync/Sync.kt` (`BASE` and `PUBLISHABLE_KEY`) and into the `createClient(...)` line in `web/app.js`. Put the same project address in the `Content-Security-Policy` line at the top of `web/index.html`, or the browser will block it. Don't use the secret key.
4. For the website, go to **Settings > Pages** and set the source to **GitHub Actions**, then run **Actions > Publish website**. It opens at `https://<your-username>.github.io/Notes/`.

The sign-in page mentions Pocket Reader, another app of mine that shares my login. Change that text in `web/app.js`.

## Working on the code

The rules for note headings, dates, search results and label colours are written twice, in `app/src/main/java/com/adam/catat/data/NoteText.kt` and in `web/app.js`. Change both together, or the phone and the website will show different things. `gradle testReleaseUnitTest` checks the Android side.

`offline/Work-Notes.html` is built from the website, so don't edit it by hand. Run `python3 offline/build.py` after changing `web/`. What only the offline page does is in `offline/local.js` and `offline/local.css`.

`python3 tests/web.py` and `python3 tests/offline.py` check both in a real browser (they need Playwright). The second one fills older versions of the offline page with notes and opens them with the new one.

`web/supabase.js` is an unchanged copy of supabase-js from npm. To update it, take `dist/umd/supabase.js` from the new version.

The `color` column holds colours picked by hand before labels had their own. The app and website keep it and sync it, but no longer show it.

## Built with

Kotlin, Jetpack Compose, Glance for the widgets and Haze for the glass blur. The website and the offline page are plain HTML, CSS and JavaScript. Fonts are Figtree and Newsreader, both under the Open Font License.
