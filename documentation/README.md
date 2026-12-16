# Lucent Technical Documentation

This directory is an **Obsidian Vault** detailing the functional architectures, data retrieval pipelines, and core algorithms powering **Lucent Video Player**.

---

## 📚 Core Architectures & Systems

- [[HOME]]: Central Home screen architecture, global settings (`hide_watched`, `smart_recently_rows`, Incognito Mode), and widget coordinator.
  - [[WIDGET_HOME_TOP_HEADER_BAR]]: Floating brand pill, search action, more menu, and edge-to-edge safe insets.
  - [[INCOGNITO_MODE_ARCHITECTURE]]: True browser-like Incognito session, Pure Black AMOLED theme, and Ephemeral / Private Vault hybrid storage.
  - [[HERO_CAROUSEL_ARCHITECTURE]]: TMDb 6-tier Priority Ladder, library candidate matching, offline fallback, and infinite looping.
  - [[WIDGET_RECENTLY_ADDED]]: Date-added retrieval pipeline, TV show deduplication, and smart row filtering.
- [[METADATA_SCANNING_AND_MATCHING]]: Filename and folder parsing algorithms, TV show hierarchy, and online scraper queries.
- [[REALTIME_SYNC_AND_METADATA_ARCHITECTURE]]: Storage-Agnostic 3-Tier Hierarchy, Cloud Catalog, and Multi-Device Playback Sync.
- [[MEDIA_AUTOMATION_AND_WEBHOOKS]]: HTTP Webhook Receiver, real-time ingestion, deletion & rename triggers, and VPS deployment guide.

---

## 🏗️ Future Modules

- `[[NETWORK_SOURCES_AND_STREAMING]]`: SMB, SFTP, FTP, and WebDAV retrieval pipelines.
- `[[SUBTITLE_AND_AUDIO_PIPELINE]]`: Online subtitle scrapers and embedded track demuxers.
