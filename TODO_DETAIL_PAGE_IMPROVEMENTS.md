# Detail Page Improvements & Fixes (For Tomorrow)

This document tracks the tasks planned for the next session regarding the Lucent Detail Page.

---

## 1. Frieren: Beyond Journey's End - Episodes 26 & 27 Missing
- **Problem**: In the series detail page for *Frieren: Beyond Journey's End*, episodes 26 and 27 are not appearing even though they exist on the server/source.
- **Investigation Plan**:
  - Check SQLite database (`media.db`) for Frieren's show ID (`show_id` / `scraper_online_id`).
  - Verify whether episodes 26 and 27 were scraped, or if they were skipped, filtered by query limits, or have differing season/episode numbering (e.g. Season 1 vs Season 0 / Specials).
  - Inspect `VideoStore.Video.VideoColumns.SCRAPER_EPISODE_ID` and the season query in `VideoInfoActivityFragment.java` / `EpisodeListing`.

---

## 2. Series Detail Page Date Flicker (Full Date -> Year Range)
- **Problem**: When opening a series detail page, it briefly flashes the full date (e.g., `YYYY-MM-DD` or localized format) and then milliseconds later updates to the desired year format (e.g., `2022-` or `2022-2025`).
- **Investigation Plan**:
  - Look at initial layout population in `VideoInfoActivityFragment.java` (e.g., `onCreateView`, `onLoadFinished`, or cursor loaders).
  - The TextView for release date/year (`mYear` or similar) is initially populated with raw cursor date before the formatting helper/async scraper runs.
  - Set the initial text directly to the formatted year / year range or hide/placeholder it until properly formatted so no jarring flicker occurs.

---

## 3. Original Audio Pill: Position & Gradient Border
- **Problem / Requirement**:
  - The **Original Audio** track should appear first in the audio list before other audio tracks.
  - The Original Language pill should have a stylish gradient border matching the Lucent app icon gradient.
- **Investigation Plan**:
  - Inspect audio track enumeration in `VideoInfoActivityFragment.java` (audio track chips / pills).
  - Sort audio tracks so that `isOriginalLanguage` (or track language matching the show's original language) is hoisted to index 0.
  - Create a custom drawable or gradient outline wrapper (`ShapeDrawable` / gradient stroke) themed to Lucent's signature gradient colors (`#FF3366` / `#FF6B00` / `#7928CA` or app branding gradient).

---

## 4. Dynamic Color for Floating Play Button on Scroll
- **Problem / Requirement**:
  - When scrolling down the detail page, a floating Play button overlay appears at the bottom right.
  - Its color is currently static or generic; make its background / tint dynamic, matching the dominant palette color of the page (extracted from the poster / backdrop).
- **Investigation Plan**:
  - Locate the floating Play FAB / button in `video_info2.xml` and `VideoInfoActivityFragment.java`.
  - When Palette generates the dominant / vibrant / muted color for the detail page backdrop, apply the same tint or complementary accent color to the floating play button's `backgroundTint` or icon color.

---

## 5. Thin Artifact Line Visible During Scroll
- **Problem**:
  - When scrolling, a thin horizontal line is visible (likely the bottom edge of the poster / backdrop image view or container).
  - As scrolling stops, it vanishes (or sometimes remains slightly visible), but is mostly noticeable during the scroll transition.
- **Investigation Plan**:
  - Inspect the layout hierarchy in `video_info2.xml` and parallax / scroll listeners in `VideoInfoActivityFragment.java`.
  - Check for sub-pixel anti-aliasing / rounding issues between the backdrop `ImageView`, gradient scrim overlay (`View`), and the content container below it.
  - Fix by adding a 1-2dp overlap (`translationY` or negative top margin), disabling clipping (`clipChildren="false"`), or ensuring the gradient overlay bleeds seamlessly over the seam.

---
