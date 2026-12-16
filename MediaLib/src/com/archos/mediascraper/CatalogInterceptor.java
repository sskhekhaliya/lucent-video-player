package com.archos.mediascraper;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.archos.mediascraper.preprocess.SearchInfo;

/**
 * Interceptor interface allowing cloud catalog check & synchronization
 * before falling back to local scraping.
 */
public interface CatalogInterceptor {
    /**
     * Attempts to resolve media metadata from the cloud catalog first,
     * or scrapes full metadata and saves it to the cloud catalog.
     *
     * @param fileUri    URI of the media file
     * @param searchInfo Preprocessed search information (title, year, season, episode)
     * @param videoId    Local SQLite database video _ID
     * @return true if successfully handled and saved to local DB; false to proceed with standard scrape
     */
    boolean resolveOrSaveCatalog(@NonNull Uri fileUri, @NonNull SearchInfo searchInfo, long videoId);
}
