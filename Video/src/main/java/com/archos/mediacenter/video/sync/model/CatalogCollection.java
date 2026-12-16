package com.archos.mediacenter.video.sync.model;

import androidx.annotation.Keep;
import com.google.firebase.firestore.PropertyName;
import java.util.List;
import java.util.Map;

/**
 * Tier 1: Global Catalog Collection Document (/catalog/collection_{id})
 */
@Keep
public class CatalogCollection {

    @PropertyName("id")
    public long collectionId;

    @PropertyName("name")
    public String name;

    @PropertyName("overview")
    public String overview;

    @PropertyName("posterPath")
    public String posterPath;

    @PropertyName("backdropPath")
    public String backdropPath;

    @PropertyName("parts")
    public List<Long> parts;

    public CatalogCollection() {
        // Required for Firestore deserialization
    }

    public static CatalogCollection fromMap(Map<String, Object> map) {
        if (map == null) return null;
        CatalogCollection c = new CatalogCollection();
        Object id = map.containsKey("id") ? map.get("id") : map.get("m_coll_id");
        if (id instanceof Number) c.collectionId = ((Number) id).longValue();
        else if (id != null) {
            try { c.collectionId = Long.parseLong(String.valueOf(id)); } catch (Exception ignored) {}
        }
        Object name = map.containsKey("name") ? map.get("name") : map.get("m_coll_name");
        if (name != null) c.name = String.valueOf(name);
        Object ov = map.containsKey("overview") ? map.get("overview") : map.get("m_coll_description");
        if (ov != null) c.overview = String.valueOf(ov);
        Object p = map.containsKey("posterPath") ? map.get("posterPath") : map.get("m_coll_po_large_url");
        if (p != null) c.posterPath = String.valueOf(p);
        Object b = map.containsKey("backdropPath") ? map.get("backdropPath") : map.get("m_coll_bd_large_url");
        if (b != null) c.backdropPath = String.valueOf(b);
        return c;
    }
}
