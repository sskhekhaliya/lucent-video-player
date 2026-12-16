{
  // --- Source: GET /3/movie/{movie_id}?append_to_response=release_dates,credits,images,external_ids&include_image_language=en,null ---
  "id": "data.id",
  "type": "movie",
  "title": "data.title",
  "originalTitle": "data.original_title",
  "overview": "data.overview",

  // IMDb ID for universal search
  "imdbId": "data.external_ids?.imdb_id || data.imdb_id || null",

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

  "releaseDate": "data.release_date || null",
  "runtime": "data.runtime || null",

  // Reference to normalized collection document in /catalog/collection_{collectionId}. Null if standalone movie
  "collectionId": "data.belongs_to_collection ? data.belongs_to_collection.id : null",

  // --- Source: release_dates.results (Mapped to { [iso_3166_1]: first non-empty certification }) ---
  "certifications": {
    "US": "PG-13",
    "IN": "UA",
    "GB": "12A"
  },

  // --- Merged: credits.crew (job === 'Director', character: 'Director') + top 15 credits.cast (sorted by order asc) ---
  "cast": [
    {
      "id": "person.id",
      "name": "person.name",
      "profilePath": "person.profile_path || null",
      "character": "'Director' (if job === 'Director') || person.character"
    }
  ]
}
