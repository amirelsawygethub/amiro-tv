# Amiro TV

Android TV app for the TCL 43P7K (Google TV): a home screen of your video sites plus a built-in, ad-blocking TV browser, fully driven by the remote.

- Design: `docs/superpowers/specs/2026-12-03-tv-streaming-app-design.md`
- Plan: `docs/superpowers/plans/2026-12-03-amiro-tv.md`

## Build

- Core logic tests (no Android SDK needed): `./gradlew :core:test -PcoreOnly`
- Full build and tests run in GitHub Actions (`.github/workflows/ci.yml`); the debug APK is attached to each run.
