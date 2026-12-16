# Incognito Mode & Hybrid Storage Architecture (`INCOGNITO_MODE_ARCHITECTURE`)

**Incognito Mode** (`PrivateMode`) transforms Lucent into a zero-footprint, privacy-first browsing and playback environment. It replaces the legacy "Private Mode" concept with a true browser-like Incognito session that guarantees no local traces or cloud leaks remain after a session ends.

---

## 1. Core Principles

```
                    ┌─────────────────────────┐
                    │   Turn On Incognito     │
                    └───────────┬─────────────┘
                                │
                 ┌──────────────┴──────────────┐
                 ▼                             ▼
   Pure Pitch Black AMOLED       Warning Dialog Confirmation
   Theme + Violet HUD Aura       (Explains ephemeral policy)
                 │                             │
                 └──────────────┬──────────────┘
                                ▼
                     ┌─────────────────────┐
                     │  Active Session     │
                     │  • No Watch History │
                     │  • No Trakt Sync    │
                     │  • No Bookmarks     │
                     └──────────┬──────────┘
                                │
               ┌────────────────┴────────────────┐
               ▼                                 ▼
      [ Ephemeral Source ]              [ Private Vault Source ]
       • Default policy                  • Optional selection
       • Stored in memory                • Encrypted on disk
       • PURGED on exit                  • HIDDEN when Incognito OFF
               │                                 │
               └────────────────┬────────────────┘
                                ▼
                    ┌───────────────────────┐
                    │  Turn Off Incognito   │
                    └───────────┬───────────┘
                                │
                 ┌──────────────┴──────────────┐
                 ▼                             ▼
     Confirmation Dialog          Automatic Session Purge
     ("Exit & Clear" prompt)      • Erase ephemeral sources
                                  • Wipe credentials & videos
                                  • Lock Private Vault sources
```

---

## 2. Visual Identity & AMOLED Pure Black Theme

When Incognito Mode is activated:
1. **Full Dark Theme Switch (`Activity.recreate()`)**:
   - Rather than merely coloring the background, entering Incognito Mode restarts the activity hierarchy under `ArchosThemeBlackNoActionBar`.
   - All text colors across cards, metadata, and buttons switch from dark text to pure white / light grey.
   - The bottom floating dock switches from light glass to dark glass (`nothing_pill_dock_bg`).
   - All adapters (`UnifiedPosterAdapter`, `ResumeAdapter`, `PosterAdapter`, `TvshowAdapter`, `TopRatedAdapter`, `GenreAdapter`) bind with dark card backgrounds (`0xFF16181F`) and white text (`0xFFFFFFFF`).
2. **AMOLED Pure Pitch Black Background**:
   - The app background is rendered in **Pure Pitch Black (`#FF000000`)** rather than standard dark slate (`#FF0B0C10`).
   - Provides true AMOLED battery savings and dramatic visual distinction.
3. **Lucent Violet Incognito Aura**:
   - The Home Top Header Bar right capsule switches to `@drawable/player_hud_capsule_private` with an illuminated Lucent Violet border (`#B37C5CFC`) and violet glass fill (`#451C0A38`).
   - The three-dots menu icon morphs into the **Incognito hat & glasses** (`@drawable/ic_incognito`) glowing in signature `#7C5CFC`.
4. **Clean Exit & Restoration**:
   - When exiting Incognito Mode, `recreate()` restores the user's previously selected theme (whether Light or standard Dark) with full fidelity.

---

## 3. Session Dialogs & Confirmations

### 3.1 Turn ON Warning Dialog (`showTurnOnDialog`)
- **Title**: *Turn on Incognito mode?*
- **Message**:
  - Informs the user that watch history, bookmarks, and Trakt sync are disabled.
  - Informs the user that added storage sources default to Ephemeral and will automatically vanish on exit.
  - Mentions that the theme switches to Pure Black.
  - *Architecture Note*: Mentions upcoming PIN & Biometric lock feature.
- **Actions**: `Cancel` | `Turn On` (Lucent Violet action)

### 3.2 Turn OFF Exit Confirmation (`showTurnOffDialog`)
- **Title**: *Turn off Incognito mode?*
- **Message**:
  - Informs the user that exiting will end the private session.
  - Informs the user that ephemeral sources added during the session will be permanently erased.
  - Informs the user that Private Vault sources will be locked and hidden.
- **Actions**: `Stay in Incognito` | `Exit & Clear` (Destructive action)

---

## 4. Hybrid Storage Policy

When adding a source while in Incognito Mode (`LucentAddSourceFragment`), an **Incognito Storage Policy** selector card appears:

```
┌─────────────────────────────────────────────────────────────┐
│  (🕶️) Incognito Storage Policy                              │
│                                                             │
│  (●) Burn on Exit (Ephemeral) [DEFAULT]                     │
│      Automatically purged with zero footprint on exit.      │
│                                                             │
│  (○) Save to Private Vault                                  │
│      Permanently saved, but strictly visible only in        │
│      Incognito mode.                                        │
└─────────────────────────────────────────────────────────────┘
```

### 4.1 Ephemeral Sources ("Burn on Exit")
- **Behavior**: Tracked in-memory via `PrivateMode.addEphemeralSource()`.
- **Badge in Files**: Labeled with `⚡ EPHEMERAL • <SCHEME>`.
- **Exit Action**: Calling `PrivateMode.purgeEphemeralSession()` completely:
  1. Deletes the shortcut from `ShortcutDbAdapter.VIDEO`.
  2. Deletes saved server credentials from `NetworkCredentialsDatabase`.
  3. Deletes any indexed media files from `VideoStore.Video.Media`.
  4. Leaves zero trace on the device.

### 4.2 Private Vault Sources ("Keep in Private Vault")
- **Behavior**: Persisted in `PREF_PRIVATE_VAULT_URIS` in `SharedPreferences`.
- **Badge in Files**: Labeled with `🔒 PRIVATE VAULT • <SCHEME>`.
- **Visibility Filtering**:
  - When Incognito Mode is **OFF**: Hidden from `LucentFilesFragment.loadSources()`, Home Screen widgets, and search queries.
  - When Incognito Mode is **ON**: Revealed for quick browsing without re-entering credentials.

---

## 5. Security & Biometrics Roadmap

- **PIN / Biometric Lock (Planned)**:
  - Settings will allow requiring Fingerprint / Face Unlock / PIN before entering Incognito Mode or accessing Private Vault sources.
  - When locked, exiting Incognito Mode immediately locks the vault.

---

## 🔗 Related Documentation

- [[HOME]]: Home screen architecture and top header bar controls.
- [[WIDGET_HOME_TOP_HEADER_BAR]]: Pill and capsule HUD specifications.
- [[README]]: Main vault index.
