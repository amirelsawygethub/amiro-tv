# Testing Amiro TV on an Android tablet

The same app runs on a 10-inch Android tablet (Android 9 or newer) so you can check the screens and sites
before the TV arrives. On the tablet you use your finger; on the TV you use the remote.

## Install

1. Copy `AmiroTV-tablet-test.apk` to the tablet (download it, or use a USB cable).
2. Open it from the Files or Downloads app. If Android asks, allow "Install unknown apps" for that app.
3. Open **Amiro TV** from the app drawer. It always runs in landscape.

This test copy is signed differently from the TV release. To move to the release on the same tablet later,
uninstall this copy first (your sites and lists on the tablet are reset).

## Finger controls

| On the TV remote | On the tablet |
| --- | --- |
| OK on a tile or button | Tap it |
| Hold OK (or Menu) on a tile | Long-press the tile: Edit, Move, Remove |
| Hold OK on a web page (top bar) | Tap **☰** at the top right; tap **✕** to close |
| Back | Android Back gesture or button |
| Arrow keys on a page | Scroll and tap the page directly |

## What to check

Work through `ACCEPTANCE-CHECKLIST.md` with the table above. On the tablet, pay most attention to:

- cno.to and ok.ru open, videos play, and tapping a title or episode opens it.
- Ads are hidden; tapping empty space does not open ad sites. When a jump is blocked, a note appears at the
  bottom right, and **☰ → Allow once** opens it if you wanted it.
- After 10 seconds of a video, Back to Home shows it under **Continue Watching**.
- Add Site: type `fmoviess.org`, Save; the tile appears and opens.
- Settings: PIN on and off, Clear Continue Watching.

## Not covered by a tablet

Remote-only behaviour (link jumping with the arrows, the pointer, hold OK, TV-sized text from across the
room, Google TV launcher banner) still needs the TV and the 18-point checklist.
