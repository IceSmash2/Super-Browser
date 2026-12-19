# Super! Browser

An Android browser that opens many web pages at once, each in its own separate
browser session, built for waiting rooms (Queue-it) such as Costco and
Crunchyroll drops.

## Features

- **Separate sessions:** every tile has its own cookies and storage, so each one
  gets its own queue ID.
- **Never reloads by itself:** no auto refresh. Switching tiles, opening a tile
  full screen or turning the phone never reloads a page. Reload is only in each
  tile's menu, behind a confirmation.
- **Grid or tabs:** see all tiles at once, or use Chrome-style tabs: swipe the
  tab bar to switch, tap the tab count for an overview of every tab, open new
  tabs and close old ones.
- **Copy QID / Copy link:** copy a tile's queue ID, or a Costco resume link built
  from it. "Copy QIDs" and "Copy links" copy every tile at once.
- **Alerts:** a notification when a tile's estimated wait drops under an hour,
  another with vibration under 30 minutes, another at 10 minutes or less, and a
  sound plus vibration when a tile gets through the line. Tile borders turn blue
  (in line), orange (under an hour), red (under 30 minutes) and green (10 minutes
  or less, or through).
- **Looks like Chrome:** tiles can present themselves to sites as regular Chrome
  on Android (on by default, can be turned off before opening tiles).
- **Hands-off pages:** the app never clicks, types or solves anything on a page.
  It only reads the page text every 15 seconds to find the queue ID and the
  estimated wait.
- **Three app icons:** Color Tiles (default), Stacked Tabs or Front of the Line.
  Tap the gear on the start screen or in the top bar to open Settings and pick one.
- **No ads, no tracking.**

## Requirements

Android 8.0 or newer. Separate sessions need a recent "Android System WebView"
(update it from the Play Store if the app says it's too old).

## Install

Download `SuperBrowser_vX.Y.Z.apk` from the latest release and open it on your
phone. Android will ask you to allow installs from your browser or file app.

## Build

GitHub Actions builds the APK on every push. To build locally:

```
./gradlew assembleRelease
```
