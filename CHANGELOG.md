# Changelog

All notable changes to Super! Browser are listed here. Each version's section
is also used as the notes on its GitHub release.

## [0.1.2] - 2026-12-19

### Added
- A choice of three app icons: Color Tiles, Stacked Tabs and Front of the Line.
  Each one also has a single-color version for Android's themed icons.
- A Settings screen, opened with the gear on the start screen or in the top bar
  while tiles are open. Pick the app icon there.

### Changed
- Color Tiles is the new default app icon. It keeps the four colored squares of
  the first icon, redrawn as small browser windows in blue, green, orange and
  red.

### Notes
- After you change the icon, your phone can take a few seconds to show it. If
  the icon was on your home screen, you may need to add it again from your app
  list.
- Changing the icon while tiles are open can close the app on some phones, so
  Settings asks you to confirm first.

### Known issues
- Builds are signed with a temporary key for now. Installing a new version may
  require uninstalling the previous one first, which closes any open tiles.

## [0.1.1] - 2026-12-19

### Added
- Share, Copy and Edit buttons for each tile's address. Tap a tile's address
  line, or choose "Address" in the tile's menu, to open them. Edit loads the new
  address only when you tap Open.
- "Copy all queue IDs" and "Copy all Costco links" in the top menu.

### Changed
- The tile grid now picks its number of columns from the space available, so
  it suits small and large phones, tablets, foldables (folded or open), split
  screen and both orientations.
- When there are more tiles than fit, the grid scrolls. Tabs view and a
  full-screen tile always fit the screen.
- On narrow tiles, the less-used header buttons move into the tile's menu.
- On narrow screens, the copy-all buttons move into the top menu.
- The setup screen stays a comfortable width on tablets and unfolded foldables.

### Fixed
- The top bar no longer draws under the status bar, and the bottom row of tiles
  is no longer covered by the navigation bar (Android 15 edge-to-edge screens,
  camera cutouts, gesture and 3-button navigation).

### Known issues
- Builds are signed with a temporary key for now. Installing a new version may
  require uninstalling the previous one first, which closes any open tiles.

## [0.1.0] - 2026-12-19

### Added
- Tiles that each run as a separate browser session with their own cookies and
  storage, so every tile gets its own waiting-room queue ID.
- Grid and tabs views, and full screen for any tile. Switching views, rotating
  or folding the phone never reloads a page.
- No automatic refresh. A tile reloads only from its menu, after you confirm.
- "Copy QID" and "Copy link" on every tile, plus copy-all for both. "Copy link"
  builds a Costco waiting-room resume link and appears only on Costco pages.
- Alerts when a tile's estimated wait drops under an hour and under 30 minutes,
  and a sound and vibration when a tile gets through the line. Tile borders
  show the state: blue in line, orange under an hour, red under 30 minutes,
  green through.
- Tiles present themselves to sites as regular Chrome on Android (can be turned
  off before opening tiles).
- A background notification keeps tiles running while the screen is off.
- "Reopen last tiles" after the app has been closed.

### Notes
- The app never taps, types or solves anything on a page. It only reads the
  page text every 15 seconds to find the queue ID and the estimated wait.
- No ads and no tracking.

### Known issues
- Builds are signed with a temporary key for now. Installing a new version may
  require uninstalling the previous one first.
