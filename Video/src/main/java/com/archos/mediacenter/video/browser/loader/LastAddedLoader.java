// Copyright 2017 Archos SA
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.archos.mediacenter.video.browser.loader;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import com.archos.mediaprovider.video.LoaderUtils;
import com.archos.mediaprovider.video.VideoStore;

/**
 * Load the 100 latest videos
 * Created by vapillon on 10/04/15.
 */
public class LastAddedLoader extends VideoLoader {

    private static final String TAG = "LastAddedLoader";
    private static final boolean DBG = false;
    private final int mLimit;

    public LastAddedLoader(Context context) {
        this(context, 50, true);
    }

    public LastAddedLoader(Context context, int limit) {
        this(context, limit, true);
    }

    public LastAddedLoader(Context context, int limit, boolean throttle) {
        super(context);
        mLimit = limit > 0 ? limit : 50;
        init();
        // cf. https://github.com/nova-video-player/aos-AVP/issues/134 reduce strain
        // only updates the CursorLoader on data change every 10s since used only in MainFragment as nonScraped box presence
        if (throttle && VideoLoader.ALLVIDEO_THROTTLE) setUpdateThrottle(VideoLoader.ALLVIDEO_THROTTLE_DELAY);
        // When smart mode is enabled, group show episodes together by show id so Recently Added shows latest shows & movies
        if (LoaderUtils.isSmartRecentlyRows()) {
            Uri baseUri = getUri();
            Uri.Builder builder = baseUri.buildUpon();
            builder.appendQueryParameter("group", "CASE WHEN " + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID
                    + " IS NOT NULL AND " + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " > 0 THEN 's_' || "
                    + VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID + " WHEN "
                    + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " IS NOT NULL AND "
                    + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " > 0 THEN 'so_' || "
                    + VideoStore.Video.VideoColumns.SCRAPER_S_ONLINE_ID + " ELSE 'v_' || "
                    + VideoStore.Video.VideoColumns._ID + " END");
            setUri(builder.build());
            if (DBG) Log.d(TAG, "Modified URI: " + builder.build());
        }
    }

    @Override
    public String getSelection() {
        StringBuilder sb = new StringBuilder();
        String superSel = super.getSelection();
        if (superSel != null && !superSel.trim().isEmpty()) {
            sb.append(superSel).append(" AND ");
        }
        // Exclude synthetic season stubs so Recently Added ranks shows by actual episodes (matching Lucent-Window)
        sb.append(VideoStore.MediaColumns.DATA).append(" NOT LIKE '%/season\\_%' ESCAPE '\\' AND ")
          .append(VideoStore.MediaColumns.DATA).append(" NOT LIKE '%#season%'");
        return sb.toString();
    }

    @Override
    public String getSortOrder() {
        // Sort strictly by the latest timestamp (date_added or date_modified) of the media file or episode,
        // and using ID DESC as the deterministic tie-breaker for items added in the same sync batch.
        if (LoaderUtils.isSmartRecentlyRows()) {
            return "MAX(CASE WHEN " + VideoStore.MediaColumns.DATE_ADDED + " > 0 THEN "
                    + VideoStore.MediaColumns.DATE_ADDED + " ELSE "
                    + VideoStore.MediaColumns.DATE_MODIFIED + " END) DESC, "
                    + VideoStore.Video.VideoColumns._ID + " DESC LIMIT " + mLimit;
        } else {
            return "CASE WHEN " + VideoStore.MediaColumns.DATE_ADDED + " > 0 THEN "
                    + VideoStore.MediaColumns.DATE_ADDED + " ELSE "
                    + VideoStore.MediaColumns.DATE_MODIFIED + " END DESC, "
                    + VideoStore.Video.VideoColumns._ID + " DESC LIMIT " + mLimit;
        }
    }
}
