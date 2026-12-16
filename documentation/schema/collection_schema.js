{
  // --- Source: /catalog/collection_{collection_id} ---
  // Dedicated franchise/collection document created from movie belongs_to_collection or GET /3/collection/{id}
  "id": "data.id",
  "type": "collection",
  "name": "data.name",
  "overview": "data.overview || null",
  "posterPath": "data.poster_path || null",
  "backdropPath": "data.backdrop_path || null",
  "parts": "data.parts || []" // array of movie IDs belonging to this collection
}
