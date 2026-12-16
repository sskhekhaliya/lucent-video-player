# Hero Carousel Architecture in Lucent

This document details the mechanics, ranking ladder, data sources, and UI behaviors of the **Hero Carousel** at the top of the Lucent Home screen (`LucentHomeFragment`).

---

## 1. Overview & Purpose

The Hero Carousel provides a cinematic, full-bleed presentation of featured **Movies and TV Shows**. Instead of displaying a hardcoded or purely random set of items, Lucent evaluates the user's **actual local library** against real-time global popularity and ratings data from TMDb.

---

## 2. Priority Ladder Algorithm

The candidate selection algorithm (`LucentTrendingManager.selectHeroCandidates`) enforces a strict multi-tier priority ladder to pick up to **8 featured items (Movies and TV Shows)**:

```
                              [User's Local Movie Library]
                                           │
  ┌────────────────────────────────────────┴────────────────────────────────────────┐
  ▼                                                                                 ▼
[Step 1: TMDb Trending Today]                                                  Has >= 8?
  Matches movies in library against TMDb /trending/movie/day                       ├──► YES ──► Output 8
  │                                                                                │
  ▼ If < 8                                                                         ▼
[Step 2: TMDb Trending Weekly]                                                 Has >= 8?
  Fills remaining slots from TMDb /trending/movie/week                             ├──► YES ──► Output 8
  │                                                                                │
  ▼ If < 8                                                                         ▼
[Step 3: What's Popular for Streaming]                                         Has >= 8?
  Fills from /discover/movie with US flatrate/rent/buy (excluding theatre-only)   ├──► YES ──► Output 8
  │                                                                                │
  ▼ If < 8                                                                         ▼
[Step 4: Top Rated in Library]                                                 Has >= 8?
  Fills with user's highest rated movies (mTopRatedList & rating DESC)             ├──► YES ──► Output 8
  │                                                                                │
  ▼ If < 8                                                                         ▼
[Step 5 & 6: Library Fallbacks]
  Recently added videos -> Any remaining movies in collection
```

### 2.1 Ladder Tiers Breakdown

| Priority | Source | TMDb Endpoint / Logic | Description |
|:---:|:---|:---|:---|
| **1** | **Trending Today** | `/trending/movie/day` & `/trending/tv/day` | Real-time global trending movies and TV series of the day that exist in the user's library. |
| **2** | **Trending Weekly** | `/trending/movie/week` & `/trending/tv/week` | Broader weekly trending hits across both movies and TV series. |
| **3** | **Popular on Streaming** | `/discover/movie` & `/tv/popular` | Top trending home releases and series. |
| **4** | **Top Rated in Library** | Local Media DB / `LOADER_TOP_RATED` & `mTvshowsList` | Highest-rated titles in the user's collection sorted by rating descending. |
| **5** | **Recently Added** | Local Media DB / `LOADER_RECENTLY_ADDED` | Most recent additions (episodes/shows/movies) to ensure the carousel is never empty. |
| **6** | **All Media** | Local Media DB | Fallback if unscraped or unrated media is present. |

---

## 3. Asynchronous Execution & Caching

To guarantee instant UI rendering without stutter or blocking the main thread:
1. **Instant Initial Render**:
   - `updateHeroCandidates()` first runs immediately against available local memory lists (`mMoviesList`, `mTopRatedList`, `mRecentlyAddedList`).
2. **Background TMDb Sync (`ensureTrendingDataAsync`)**:
   - Spawns background worker thread (`ThreadPoolExecutor`).
   - Fetches TMDb Day, Week, and Popular IDs over HTTPS.
   - Caches responses in static lists with a **6-hour TTL** (`CACHE_TTL_MS = 6 * 60 * 60 * 1000L`).
   - Once completed, seamlessly notifies the main thread to re-rank the carousel if new matches are found.
3. **Reactive Content Observer**:
   - When `LOADER_TOP_RATED` or `LOADER_MOVIES` finishes, `updateHeroCandidates()` re-evaluates automatically.

---

## 4. Infinite Looping Carousel

The carousel supports seamless bidirectional sliding without dead ends:

### 4.1 Virtual Infinite Size
- `HeroCarouselAdapter.getItemCount()` returns `10,000` when the list has more than 1 item.
- Position mapping inside `onBindViewHolder`:
  ```java
  int actualIndex = position % mList.size();
  ```
- **Centered Initial Scroll**:
  - The carousel begins at the center of the virtual range, aligned with index 0:
    ```java
    int startPos = (count > 1) ? ((10000 / 2) - ((10000 / 2) % count)) : 0;
    mHeroRecyclerView.scrollToPosition(startPos);
    ```
  - This allows the user to swipe left (negative) or right (positive) thousands of times smoothly.

### 4.2 Auto-Scroll Timer
- Managed via `mCarouselHandler` and `mCarouselRunnable`:
  ```java
  mCurrentHeroIndex++;
  mHeroRecyclerView.smoothScrollToPosition(mCurrentHeroIndex);
  mCarouselHandler.postDelayed(this, 8000); // 8-second interval
  ```
- Automatically pauses on fragment `onPause()` and resumes on `onResume()`.

### 4.3 Pager Snapping & Modulo Indicator Dots
- A `PagerSnapHelper` ensures one item snaps firmly into place per scroll.
- Modulo arithmetic maps infinite positions (`position % mList.size()`) to active indicator dots seamlessly without edge jumps.
