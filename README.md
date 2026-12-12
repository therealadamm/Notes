# Notes

My own Google Keep: checklists and notes, with home-screen widgets that drop you straight into typing.

- Notes are either a checklist or a block of text
- Any note can go on the home screen as a widget (Add to home screen inside the note)
- Tap + on a widget and the keyboard is up, ready for the next item
- Tick items right on the widget
- Notes stay on the phone (`notes.json`), backed up by Android's normal app backup

## Install

On the phone, open https://github.com/therealadamm/Notes/releases/latest/download/Notes.apk and install it.
The first time, Android asks to allow installs from your browser. Allow it once.

## Updates

Every push to `main` builds a new APK on GitHub Actions and publishes it as the latest release.
The app checks for a newer release when it opens and shows "New version ready". Tap Get it and install over the old one. Notes stay.

## Build

Android, Kotlin, Jetpack Compose, Glance for widgets, Haze for the glass blur. Min Android 12.
