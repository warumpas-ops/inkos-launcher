# InkOS Launcher

A minimalist, zero-animation **E-Ink Android Launcher** built for high-contrast distraction-free use (adapted for Samsung Galaxy M55s 5G / Android 7.0–14+).

## Features

- **Monospace Ink UI**: Sharp high-contrast borders, zero gradients, zero animations, instant **Paper White ↔ OLED Black** (`INV`) toggle.
- **Home Screen**: Live connectivity & battery status strip, toggleable `HH:mm` clock & date, and numbered pinned apps (`01`–`08`). Long-press any pinned app to reorder, unpin, or enable Mindful Pause.
- **Paginated All Apps**: Instant `> filter apps...` search (`Enter` launches top match), 8-per-page pagination (`‹ PREV` / `NEXT ›`), and right-edge `A–Z` jump rail.
- **Built-in `[ NOTIFS ]` Feed** *(v1.1.0+)*: Monochrome notification inbox inside the launcher via `NotificationListenerService`, with one-tap open and long-press dismiss.
- **Fullscreen Status Bar Hiding** *(v1.1.0+)*: Hides the Android system status bar inside InkOS so only the InkOS bar is shown.
- **Quick Tools** *(v1.1.0+)*: `TORCH` (flashlight), `WIFI` panel, `BT` settings, and `RING` mode cycle inside `CFG`.
- **Mindful Pause**: Optional 3-second countdown modal before opening distracting apps.

## Releases

- **v1.0.0** — Initial Monospace Ink Launcher (Home, Paginated All Apps + A–Z rail, Paper/OLED Invert, Mindful Pause, CFG).
- **v1.1.0** — Fullscreen status bar hiding, built-in `[ NOTIFS ]` feed, and `[ QUICK TOOLS ]` (`TORCH`, `WIFI`, `BT`, `RING`).

## Setup on Android

1. Install `InkOS-v1.1.0.apk` from [Releases](https://github.com/warumpas-ops/inkos-launcher/releases).
2. Open **InkOS → `CFG` → `[ SET AS DEFAULT LAUNCHER ]`** and select **InkOS**.
3. *(Optional)* Open **`NOTIF`** → **`[ GRANT NOTIFICATION ACCESS ]`** to show notifications inside InkOS.
4. *(Tip for Samsung)* Enable **Settings → Accessibility → Vision enhancements → Color correction → Grayscale** for a full phone E-Ink look.
