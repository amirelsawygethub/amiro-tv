# Amiro TV

A Netflix-style home screen and ad-blocking TV browser for Google TV (built for the TCL 43P7K).
Open any video site you add, with ads, popups and redirects blocked, fully driven by the TV remote.

- Design: `docs/superpowers/specs/2026-12-03-tv-streaming-app-design.md`
- Plan: `docs/superpowers/plans/2026-12-03-amiro-tv.md`
- Install on the TV: `docs/INSTALL.md`

## Build

- Logic module (any machine with JDK 17+): `./gradlew :core:test`
- Android app (needs the Android SDK; CI does this): `./gradlew :app:assembleDebug`
