# Metadata Scanning & Matching Architecture in Lucent

This document details how Lucent (and the underlying Nova Video Player engine) identifies, scans, and parses files and directory structures to retrieve rich metadata (posters, backdrops, plot summaries, ratings, cast, genres) from online databases such as TMDb.

---

## 1. Overview: Filename vs. Folder Name

**Does Lucent use folder names or just filenames?**

> **Answer:** Lucent uses **both** folder names and filenames extensively. In fact, for TV shows and structured movie libraries, folder names are critical for accurate disambiguation, show name deduction, season mapping, and release year extraction.

```
/Media/
├── Movies/
│   └── Inception (2010)/                <-- Folder: Movie title + Release year
│       └── movie.mkv                    <-- Generic filename resolved via parent folder
└── TV Shows/
    └── Breaking Bad/                    <-- Grandparent: Show Title
        └── Season 01/                   <-- Parent: Season Number
            └── s01e01.mp4               <-- Filename: Episode & Season identifier
```

---

## 2. TV Show Matching Architecture

TV show scraping is orchestrated by `com.archos.mediascraper.preprocess.TvShowPathMatcher` and `TvShowFolderMatcher`.

### 2.1 Directory Hierarchy Detection
When scanning a video file, the engine inspects its path hierarchy:

1. **Grandparent Directory = Show Title**:
   - `.../<ShowName>/Season 02/episode01.mkv`
   - The engine extracts the grandparent folder name as the primary TV show title candidate.
2. **Parent Directory = Season Identifier**:
   - Matches standard naming conventions:
     - `Season 1`, `Season 02`, `S1`, `S02`, `Stamm 1`, `Saison 3`, `Temporada 2`
   - Also handles "Specials":
     - `Specials`, `Season 0`, `Season 00` -> Automatically mapped to **Season 0**.
3. **Multi-Part Episode Detection**:
   - Parses tokens such as `s01e01-e02`, `1x01-02`, `s01e01.s01e02`.

### 2.2 Filename Parsing Fallbacks
If the folder structure is flat (e.g., all episodes in one generic folder), the engine falls back to `TvShowSearchInfo` filename regexes:
- `Show.Name.S01E05.720p.mkv`
- `Show.Name.1x05.mkv`
- `Show Name - 105 - Episode Title.avi`

---

## 3. Movie Matching Architecture

Movie parsing is handled by `com.archos.mediascraper.preprocess.MoviePathMatcher` and `MovieDVDMatcher`.

### 3.1 Parent Folder Matching
When a movie is stored in its own folder:
- **Pattern**: `.../<MovieTitle> (<Year>)/<filename>.<ext>`
  - Example: `/Movies/Oppenheimer (2023)/cd1.mkv`
  - The parent directory `Oppenheimer (2023)` provides both the clean title (`Oppenheimer`) and the release year (`2023`), preventing ambiguous matches on remakes or identically titled films.
- **Generic File Disambiguation**:
  - Filenames like `movie.mp4`, `video.mkv`, `cd1.avi`, `part1.mkv`, or `main.mkv` ignore the filename and rely 100% on the parent folder name.

### 3.2 DVD & Blu-ray Structure Detection (`MovieDVDMatcher`)
- Recognizes disc rip directory structures:
  - `.../<MovieTitle>/VIDEO_TS/VIDEO_TS.IFO` (DVD)
  - `.../<MovieTitle>/BDMV/index.bdmv` (Blu-ray)
- In these cases, the disc format folders (`VIDEO_TS`, `BDMV`) are skipped, and the title is taken from the enclosing folder.

---

## 4. Normalization and Cleaning (`ParseUtils`)

Before querying TMDb, names extracted from folders and files undergo rigorous sanitization:

1. **Scene Tag Stripping**:
   - Strips resolutions: `2160p`, `4k`, `1080p`, `720p`, `480p`, etc.
   - Strips codecs & formats: `x264`, `x265`, `HEVC`, `AVC`, `Remux`, `BluRay`, `WEBRip`, `HDTV`, `DVDRip`.
   - Strips audio tags: `AAC`, `DTS-HD`, `TrueHD`, `Atmos`, `5.1`, `7.1`.
   - Strips release groups: `-[YTS]`, `-[SPARKS]`, `-[RARBG]`, etc.
2. **Punctuation Clean-up**:
   - Replaces dots (`.`), underscores (`_`), and plus signs (`+`) with standard spaces.
3. **Year Isolation**:
   - Extracts 4-digit years `(19xx|20xx)` in parentheses or delimited by dots/spaces.

---

## 5. Non-Scrapable Directory Exclusions

To avoid indexing unwanted media, `ParseUtils.isNonScrapableFolder()` ignores folders containing:
- `extras`
- `bonus`
- `featurettes`
- `sample` / `samples`
- `trailers`
- Hidden directories starting with `.` (e.g., `.actors`, `.thumb`)

---

## 6. Scraper Engine Flow

```
[Raw File Added]
       │
       ▼
[Path Extraction: Folder + Filename]
       │
       ├─► Is DVD / BDMV? ─────────────► Use Enclosing Title Folder
       ├─► Is TV Hierarchy? ───────────► Grandparent = Show, Parent = Season
       └─► Is Standalone File/Folder? ──► Extract Title + (Year)
       │
       ▼
[Sanitization & ParseUtils: strip scene tags, codecs, audio]
       │
       ▼
[Query Online Scrapers: TMDb API]
       │
       ▼
[Cache Metadata & Download Posters/Backdrops to Local DB]
```
