# Home Top Header Bar (`WIDGET_HOME_TOP_HEADER_BAR`)

The **Home Top Header Bar** (`R.id.top_floating_bar`) is a sticky translucent glass control bar fixed at the top of the Home Screen above the scrollable content and Hero Carousel banner.

---

## 1. Components & Controls

```
┌─────────────────────────────────────────────────────────────┐
│  [ (Icon) Files ]                  ( [ (🔍) Search | (⋮) More ] )
└─────────────────────────────────────────────────────────────┘
```

### 1.1 Brand / Files Pill Button (`top_btn_files`)
- **Placement**: Top-left corner.
- **Visuals**: Glass pill container (`@drawable/glass_top_pill_bg`), height 38dp, featuring the native Lucent icon and bold text label.
- **Action**: Direct navigation trigger to the **Files & Network Sources** tab (`LucentFilesFragment`).

### 1.2 Right Actions Capsule Container (`top_right_capsule`)
- **Placement**: Top-right corner.
- **Visuals**: A unified glass capsule container (`@drawable/player_hud_capsule` in dark mode / `@drawable/player_hud_capsule_light` in light mode), height 38dp, matching the video player's bottom-right HUD capsule.
- **Enclosed Controls**:
  1. **Global Search Button (`top_btn_search`)**:
     - Frameless 32dp icon button inside the capsule.
     - Launches `VideoSearchActivity` for searching across local titles, cast, directors, and genres.
  2. **More Options Menu (`top_btn_more`)**:
     - Frameless 32dp icon button inside the capsule.
     - Opens the glass overflow popup menu:
       - **Rescan**: Triggers a comprehensive library rescan across **all added sources** (SMB, WebDAV, SFTP, FTP, UPnP, and custom folders via `ShortcutDbAdapter` & `ShortcutDb.STATIC`), local/removable storage (`MediaScannerConnection` & `ExtStorageManager`), Android MediaStore import (`VideoStoreImportService`), and the media scrapers (`AutoScrapeService`) with live loader refreshes. In standard mode, Private Vault sources are protected and omitted from the rescan.
       - **Incognito Mode Toggle**: Switches Incognito Mode on/off with warning & confirmation dialogs.
     - *Note*: Help / FAQ is deferred and will be added in a future update. Preferences was removed from this menu as it is accessible directly via the bottom navigation dock.

---

## 2. Incognito Mode Visual Indicator (Option 1 + Option 2)

When Incognito Mode is toggled, the Home Top Header Bar provides immediate, elegant ambient feedback combining an icon transformation with an illuminated capsule aura:

### 2.1 Visual States
- **When Incognito Mode is ON**:
  1. **Icon Transformation (Option 1)**: The 3-dots icon (`ic_infuse_more_horiz`) transforms into the Incognito hat & glasses (`@drawable/ic_incognito`) tinted in luminous Lucent Violet (`#7C5CFC`).
  2. **Ambient Capsule Aura (Option 2)**: The capsule background switches to `@drawable/player_hud_capsule_private`, introducing a deep violet glass translucent fill (`#451C0A38`) with an illuminated 1.2dp Lucent Violet stroke (`#B37C5CFC`). On press, it brightens to `#7032125A` with a `#D97C5CFC` stroke.
  3. **Pure Black AMOLED Theme**: The app background instantly switches to pure pitch black (`#000000`).
- **When Incognito Mode is OFF**:
  1. **Standard Icon**: Reverts to standard horizontal three dots (`ic_infuse_more_horiz`) tinted with primary text color.
  2. **Standard Capsule**: Reverts to neutral glassmorphic capsule (`@drawable/player_hud_capsule` or light variant).
  3. **Standard Theme**: Reverts to default dark/light theme background.

---

## 3. Sticky Positioning & Safe Insets

The Home Top Header Bar is placed directly in the root layout (`FrameLayout`) outside the `NestedScrollView`:
- **Sticky Behavior**: Remains firmly pinned at the top while the user scrolls down through the media collection.
- **Top Margin**: Dynamically positioned just below the mobile status bar:
  ```java
  lp.topMargin = statusBarHeight + 2dp;
  ```

---

## 4. Mobile Status Bar Legibility Scrim (`home_status_bar_scrim`)

To guarantee that the Android mobile status bar (clock, battery level, Wi-Fi, notification icons) is always 100% visible and crisp regardless of bright/white movie artwork in the Hero Carousel:
- **Protective Gradient Scrim**: A dedicated top-down gradient view (`@drawable/glass_status_bar_scrim`, transitioning from `#99000000` down to `#00000000`) sits fixed at the top of the root `FrameLayout`.
- **Dynamic Inset Matching**: In `LucentHomeFragment`, window insets dynamically size this scrim to `statusBarHeight + 24dp`, creating a smooth, invisible protection zone over which white status bar text and icons stand out crisply.
- **Contrast Lock**: Home screen explicitly applies `insetsController.setAppearanceLightStatusBars(false)`, rendering the mobile status bar in pure white over the top scrim.

---

## 🔗 Related Documentation

- [[HOME]]: Home screen architecture and global settings.
- [[HERO_CAROUSEL_ARCHITECTURE]]: The underlying banner over which this header floats.
