# Recently Added Widget (`WIDGET_RECENTLY_ADDED`)

The **Recently Added** widget displays the newest media files indexed into the user's local or network collection.

---

## 1. Loader & Data Source

- **Loader**: `LastAddedLoader` (extends `VideoLoader`)
- **Loader ID**: `LOADER_RECENTLY_ADDED`
- **Content URI**: `VideoStore.Video.Media.EXTERNAL_CONTENT_URI`
- **Observer**: Monitored reactively via `ContentObserver` on `VideoStore` and `ScraperStore`.

---

## 2. Selection & Eligibility Criteria (Smart Mode Built-In)

Smart Mode is permanently active across Lucent without requiring a toggle switch. For a title to appear in Recently Added, it must satisfy:

1. **Valid Video**: Must be an indexed video file in the MediaStore database.
2. **Hidden Filter**: Excludes files manually marked as hidden by the user (`HIDE_USER_HIDDEN_FILTER`).
3. **Watched Filter (Conditional)**: If the user toggles "Hide Watched Videos" in settings, completed videos are excluded.
4. **Smart Mode Exclusion**:
   - Any video that has already been started or played (`ARCHOS_LAST_TIME_PLAYED > 0`) is excluded from this row.
   - Reason: Content with active playback progress belongs strictly in the **Resume / Up Next** row, keeping Recently Added reserved for brand-new, unplayed arrivals.

---

## 3. Sort Order & Ranking

```sql
ORDER BY MAX(date_added) DESC, COALESCE(scraper_m_release_date, date(scraper_e_aired/1000, 'unixepoch')) DESC LIMIT 50
```
- Groups TV show episodes and movies by TMDb/IMDb ID (`scraper_m_imdb_id`, `scraper_s_imdb_id`).
- Orders by the newest `date_added` timestamp (`MAX(date_added)`), with release date or episode air date as a tie-breaker.
- The title with the most recently added file is placed at **Index 0 (first card on the left)**.

---

## 4. TV Show Episode Deduplication

To prevent a newly imported TV season from overwhelming the row with dozens of repeated cards for the same show:
1. `processRecentlyAddedCursor(Cursor data)` inspects each record.
2. If `v instanceof Episode`, it extracts `showName`.
3. If `showName` has already been processed in this cycle, subsequent episodes are **skipped**.
4. The first episode resolves or constructs a collective `Tvshow` card displaying the series poster, total episode tally, and overall watched status.
5. Clicking the card opens the complete TV show season/episode browser.

---

## 5. Scenario: Watching Season 1 When Season 2 is Added

**Question**: *"If we are currently watching an episode of Season 1, and only Season 1 was in the library, what happens when Season 2 is added?"*

Here is the exact lifecycle and interaction between **Recently Added** and **Resume / Up Next**:

### In Recently Added:
1. **Unplayed Match**: Season 2 episodes are newly imported and have `ARCHOS_LAST_TIME_PLAYED = 0` (unplayed). They pass the Smart filter.
2. **Newest Timestamp (`MAX(date_added)`)**: The database evaluates `MAX(date_added)` for this series. Because Season 2 was just imported today, its timestamp is brand new (newer than Season 1).
3. **Jumps to Position 0**: The TV Show's card immediately jumps to the **#1 spot (leftmost card)** in Recently Added.
4. **Updated Card Metadata**: The card updates its episode badge to reflect the combined total of Season 1 + Season 2.

### In Resume / Up Next:
1. **Spot Preserved**: Your current viewing progress in Season 1 (e.g., S01E03 at 18:42, or Up Next S01E04) **remains in Resume / Up Next**.
2. **No Interruption**: You do not lose your spot in Season 1.
3. **Seamless Transition to Season 2**: Once you finish the Season 1 finale, `WatchingUpNextLoader` will automatically advance and propose **S02E01** as your next episode in Resume / Up Next!

---

## 6. Lifespan: How Long Do Items Stay in Recently Added?

Titles do **not** disappear based on a calendar countdown (e.g., they don't expire after 7 or 30 days). Instead, their presence is managed by **queue capacity** and **user actions**:

### 1. Capacity Limit (FIFO Queue of 50)
- The query enforces a hard limit: `LIMIT 50`.
- An item stays in Recently Added until **50 newer items** are added/indexed to your library, which gradually pushes older items off the right edge.
- If no new media is imported, items will remain indefinitely.

### 2. Early Exits Triggered by User Actions
Items can leave the row earlier in three specific scenarios:
1. **Started Watching (when Smart Mode is ON)**:
   - Starting playback sets `ARCHOS_LAST_TIME_PLAYED > 0`.
   - In Smart Mode, `ARCHOS_LAST_TIME_PLAYED = 0` is required. The video is instantly removed from Recently Added and promoted to **Resume / Up Next**.
2. **Completed Watching (when Hide Watched is ON)**:
   - Finishing a video marks `BOOKMARK = -2`.
   - If the "Hide Watched" preference is active, it drops out of the row immediately.
3. **Manual File Deletion or Hiding**:
   - Deleting the file or selecting "Hide from Library" purges it from the query cursor.

---

## 6. Integration with Hero Carousel

The candidate list from Recently Added also serves as **Step 5** in the [[HERO_CAROUSEL_ARCHITECTURE]] priority ladder, providing an instant fallback if trending or top-rated candidates are fewer than 8.

---

## 🔗 Related Documentation

- [[HOME]]: Overall Home architecture and configuration settings.
- [[HERO_CAROUSEL_ARCHITECTURE]]: Priority ladder candidate selection.
- [[METADATA_SCANNING_AND_MATCHING]]: How titles and metadata are retrieved and indexed.
