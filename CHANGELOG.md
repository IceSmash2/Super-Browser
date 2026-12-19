# Changelog

All notable changes to Super! Browser are listed here. Each version's section
is also used as the notes on its GitHub release.

## [0.2.2] - 2026-12-19

### Changed
- Releases are now signed with one permanent key. From this version on, each
  new version installs straight over the one on your phone, and your settings
  stay in place.

### Fixed
- Updating no longer fails with "App not installed" because each build had
  been signed with a different temporary key.

### Known issues
- This version is the last one that needs the old app uninstalled first,
  because earlier builds used the temporary key. Later versions update in
  place.

## [0.2.1] - 2026-12-19

### Changed
- Each tile's menu now opens with a row of Share, Copy and Edit icons for the
  tile's address, like Chrome's menu, in place of the "Address: share, copy,
  edit" menu item. Each icon acts right away: Share opens Android's share menu,
  Copy copies the address, and Edit lets you type a new address for that tile.
- "Copy page address" is now the Copy icon at the top of the tile menu.

### Known issues
- Builds are signed with a temporary key for now. Installing a new version may
  require uninstalling the previous one first, which closes any open tiles.

## [0.2.0] - 2026-12-19

### Added
- Chrome-style tabs. In tabs view, a bar at the top shows the current tab with
  its queue colour. Swipe left or right on that bar to move between tabs, or tap
  it to open the tab's Share, Copy and Edit row.
- Tab overview. Tap the tab count square to see a card for every tab with a
  picture of its page and its queue colour. Tap a card to open it, tap X to
  close it, or tap New tab.
- New tab, which opens an address in a new tab with its own separate session.
- "Close this tile" in each tile's menu, and "Tab overview" in the top menu.
- Green alert at 10 minutes or less: when a tile's estimated wait reaches 10
  minutes or less, its border turns green and you get a notification with
  vibration. Getting through the line still plays the louder sound and opens
  that tile full screen.
- Place in line on each tile, shown next to the wait time whenever the
  waiting-room page itself shows that number on screen. It reads only what the
  page already shows and sends nothing extra to the site.
- Tiles also listen to the messages a page writes to its own console (the same
  output Chrome's inspect logging shows). If a page logs a place-in-line number
  there, the tile shows it. Nothing is added to the page for this.
- Experimental inspector: "Read place in line from queue updates" in Settings,
  off by default. It uses the app's built-in DevTools inspector, the same kind
  Chrome uses for remote debugging, to watch the waiting room's own status
  updates for a place-in-line number when the page keeps it out of sight.
  Nothing is added to the page and nothing extra is sent. Numbers found this
  way are marked "(exp.)". It turns on and off right away on open tiles without
  reloading them, from Settings, the top menu, or a single tile's menu. Turning
  it on the first time asks you to confirm, because a waiting room might notice
  the inspector, which could make a tile look automated and get its queue ID
  flagged or removed. If a phone doesn't allow it, Settings says it isn't
  available.

### Changed
- Queue colours are now blue (in line), orange (under 1 hour), red (under 30
  minutes) and green (10 minutes or less, or through the line).
- Switching tabs, swiping and opening the tab overview never reload a page.

### Fixed
- Switching from tabs back to grid now shows every tile, instead of leaving the
  first tab filling the screen.
- The view button now reads "Show tabs" or "Show grid", and the chip that
  returns from a full-screen tile reads "All tiles", so the two are easy to
  tell apart.

### Notes
- Costco's waiting room currently shows only an estimated time on screen, so the
  place in line may not appear there unless the experimental inspector finds it.

### Known issues
- Builds are signed with a temporary key for now. Installing a new version may
  require uninstalling the previous one first, which closes any open tiles.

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
