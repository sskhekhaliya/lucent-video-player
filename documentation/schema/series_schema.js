{
  // --- Source: GET /3/tv/{tv_id}?append_to_response=content_ratings,aggregate_credits,images,external_ids&include_image_language=en,null ---
  "id": "data.id",
  "type": "data.type", // e.g., "Scripted", "Miniseries"
  "title": "data.name",
  "originalTitle": "data.original_name",
  "overview": "data.overview",

  // IMDb ID for universal search
  "imdbId": "data.external_ids?.imdb_id || null",

  // Standard localized artwork (with title text)
  "thumbnail": "data.poster_path || null",

  // Extra clean/textless artwork (iso_639_1 === null)
  // Priority: no_lang_poster -> no_lang_backdrop -> any_poster -> any_backdrop -> null
  "posterNoLang": "data.images?.posters?.find(p => p.iso_639_1 === null)?.file_path || data.images?.backdrops?.find(b => b.iso_639_1 === null)?.file_path || data.poster_path || data.images?.posters?.[0]?.file_path || data.backdrop_path || data.images?.backdrops?.[0]?.file_path || null",
  // Priority: no_lang_backdrop -> any_backdrop -> null
  "backdropNoLang": "data.images?.backdrops?.find(b => b.iso_639_1 === null)?.file_path || data.backdrop_path || data.images?.backdrops?.[0]?.file_path || null",

  // Clearlogo artwork (PNG with transparency)
  "logo": "data.images?.logos?.find(l => l.iso_639_1 === 'en')?.file_path || data.images?.logos?.[0]?.file_path || null",

  "genreIds": "data.genres.map(g => g.id)",
  "originalLanguage": "data.original_language",
  "originCountry": "data.origin_country",
  "adult": "data.adult",

  "status": "data.status",
  "releaseDate": "data.first_air_date || null",
  "lastAirDate": "data.last_air_date || null",
  "numberOfSeasons": "data.number_of_seasons || 0",
  "numberOfEpisodes": "data.number_of_episodes || 0",
  "runtime": "seasons.flatMap(s => s.episodes).reduce((sum, ep) => sum + (ep.runtime || 0), 0)",

  // --- Merged from GET /3/tv/{tv_id}/season/{season_number} (filter out season_number === 0 if skipping Specials) ---
  "seasons": [
    {
      "seasonNumber": "data.seasons[i].season_number",
      "name": "data.seasons[i].name",
      "episodeCount": "data.seasons[i].episode_count",
      "episodes": [
        {
          "id": "seasonData.episodes[j].id",
          "episodeNumber": "seasonData.episodes[j].episode_number",
          "title": "seasonData.episodes[j].name",
          "overview": "seasonData.episodes[j].overview",
          "airDate": "seasonData.episodes[j].air_date || null",
          "runtime": "seasonData.episodes[j].runtime || null",
          "stillPath": "seasonData.episodes[j].still_path || null"
        }
      ]
    }
  ],

  // --- Source: content_ratings.results (Mapped to { [iso_3166_1]: rating }) ---
  "certifications": {
    "GB": "15",
    "US": "TV-MA",
    "AU": "MA 15+",
    "DE": "16"
  },

  // --- Merged: data.created_by (character: "Creator") + top 15 aggregate_credits.cast (sorted by total_episode_count desc, order asc) ---
  "cast": [
    {
      "id": "person.id",
      "name": "person.name",
      "profilePath": "person.profile_path || null",
      "character": "'Creator' (if from created_by) || person.roles.map(r => r.character).join(' / ') || person.character",
      "episodeCount": "person.total_episode_count || null" // null for non-acting creators
    }
  ]
}