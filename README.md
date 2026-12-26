<p align="center"><img src="screenshots/icon.png" width="88" alt="Notes app icon"></p>

<h1 align="center">Notes</h1>

<p align="center">My own Google Keep: checklists and notes, with home screen widgets that open straight into typing.</p>

<p align="center">
  <img src="screenshots/home.png" width="170" alt="All notes with an urgent box on top">
  <img src="screenshots/list.png" width="170" alt="A checklist">
  <img src="screenshots/text.png" width="170" alt="A text note">
</p>

<p align="center"><img src="screenshots/desktop.png" width="700" alt="Notes on a computer, with labels on the left"></p>

<p align="center"><sub>These are from the web version, with made-up notes. The Android app follows the same design and adds the widgets.</sub></p>

## What it does

- A note is either a checklist or a block of text.
- Any note can sit on the Android home screen as a widget. Tap + and the keyboard is up, ready for the next item. You can tick items right on the widget.
- Notes can have colours, labels and a pin. Items flagged urgent collect in a box at the top.
- Sync between the phone and the web version is optional. Without signing in, the phone app keeps everything on the phone.

There are three versions in this repo:

| Version | Where | Good for |
|---|---|---|
| Android app | `app/` | Daily use, widgets |
| Website | `web/` | iPhone or computer, needs sync set up |
| Offline page | `offline/Work-Notes.html` | A computer with no sync. One file, and it blocks all internet connections |

## Make your own copy

### The quick way: the offline page

Download [`offline/Work-Notes.html`](offline/Work-Notes.html) and open it in a browser. There's nothing to set up. Notes are saved in that browser on that computer.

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

3. Copy your project URL and publishable key into `app/src/main/java/com/adam/catat/sync/Sync.kt` (`BASE` and `PUBLISHABLE_KEY`) and into the `createClient(...)` line in `web/index.html`. Don't use the secret key.
4. For the website, go to **Settings > Pages** and set the source to **GitHub Actions**, then run **Actions > Publish website**. It opens at `https://<your-username>.github.io/Notes/`.

The sign-in page mentions Pocket Reader, another app of mine that shares my login. Change that text in `web/index.html`.

## Built with

Kotlin, Jetpack Compose, Glance for the widgets and Haze for the glass blur. The website and the offline page are plain HTML, CSS and JavaScript.
