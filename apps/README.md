# AirDone Suite Sources (`apps/`)

Pure source snapshots for the three companion Android apps alongside the root Reminders (`:todo`) app:

- `apps/notes/` — Notes (`com.moss.notes`, module `:notes` + Notes-specific `rust/` crates)
- `apps/calendar/` — Calendar (`com.moss.calendar`, module `:calendar`; reuses `glasmio-*`)
- `apps/photos/` — Photos (`com.moss.photos`, module `:photos` + Photos-specific `rust/` crates)

## Isolation from releases

- Root `todo/`, `update.json`, `update-notes.json`, `README.md`, `main`, tags, and GitHub Releases remain untouched so existing app versions continue updating cleanly.
- Build artifacts (`build/`, `.gradle/`, `.kotlin/`, `rust/target*`, `jniLibs/*.so`, `uniffi/`, `references/`, `*.apk`, `*.jks`, `local.properties`) are excluded via `apps/.gitignore`.
