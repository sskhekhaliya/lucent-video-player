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

package com.archos.mediacenter.video.info;

import android.os.Bundle;
import android.view.View;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.adapters.object.Base;
import com.archos.mediacenter.video.browser.adapters.object.Collection;
import com.archos.mediacenter.video.browser.adapters.object.Episode;
import com.archos.mediacenter.video.browser.adapters.object.Movie;
import com.archos.mediacenter.video.browser.adapters.object.Tvshow;
import com.archos.mediacenter.video.utils.MiscUtils;
import com.archos.mediascraper.BaseTags;
import com.archos.mediascraper.EpisodeTags;

public class VideoInfoPosterBackdropActivity extends FragmentActivity {
    public static final String EXTRA_VIDEO = "extra_video";
    public static final String EXTRA_CHOOSE_BACKDROP = "choose_backdrop";
    public static final String EXTRA_IS_HERO = "extra_is_hero";
    public static final String EXTRA_IS_POSTER = "extra_is_poster";
    public static final String EXTRA_IS_LOGO = "extra_is_logo";
    public static final String EXTRA_IS_THUMBNAIL = "extra_is_thumbnail";
    public static final String EXTRA_IS_COLLECTION = "extra_is_collection";
    public static final String EXTRA_ONLINE_ID = "extra_online_id";
    public static final String EXTRA_IS_MOVIE = "extra_is_movie";
    public static final String RESULT_SELECTED_HERO_URL = "selected_hero_url";
    public static final String RESULT_RESET_ARTWORK = "reset_artwork";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_video_info_posterandbackdrop);
        boolean isHero = getIntent().getBooleanExtra(EXTRA_IS_HERO, false);
        boolean isChooseBackdrop = getIntent().getBooleanExtra(EXTRA_CHOOSE_BACKDROP, false);
        if (isHero || !isChooseBackdrop) {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        } else {
            applySystemInsets(findViewById(R.id.root));
        }
        Fragment frag = null;
        if (isHero) {
            long onlineId = getIntent().getLongExtra(EXTRA_ONLINE_ID, -1);
            boolean isMovie = getIntent().getBooleanExtra(EXTRA_IS_MOVIE, true);
            boolean isPoster = getIntent().getBooleanExtra(EXTRA_IS_POSTER, true);
            boolean isLogo = getIntent().getBooleanExtra(EXTRA_IS_LOGO, false);
            frag = LucentHeroArtworkChooserFragment.newInstance(onlineId, isMovie, isPoster, isLogo);
        } else if (isChooseBackdrop) {
            frag = new VideoInfoBackdropChooserFragment();
        } else {
            long onlineId = getIntent().getLongExtra(EXTRA_ONLINE_ID, -1);
            boolean isMovie = getIntent().getBooleanExtra(EXTRA_IS_MOVIE, true);
            boolean isCollection = false;
            Base video = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                    ? getIntent().getSerializableExtra(EXTRA_VIDEO, Base.class)
                    : (Base) getIntent().getSerializableExtra(EXTRA_VIDEO);
            if (video instanceof Movie movie) {
                onlineId = movie.getOnlineId();
                isMovie = true;
            } else if (video instanceof Tvshow tvshow) {
                onlineId = tvshow.getOnlineId();
                isMovie = false;
            } else if (video instanceof Episode ep) {
                isMovie = false;
                BaseTags tags = ep.getFullScraperTags(this);
                if (tags instanceof EpisodeTags epTags && epTags.getShowTags() != null && epTags.getShowTags().getOnlineId() > 0) {
                    onlineId = epTags.getShowTags().getOnlineId();
                } else {
                    onlineId = ep.getOnlineId();
                }
            } else if (video instanceof Collection coll) {
                onlineId = coll.getCollectionId();
                isMovie = false;
                isCollection = true;
            }
            frag = LucentHeroArtworkChooserFragment.newInstanceForThumbnail(onlineId, isMovie, isCollection);
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.root, frag)
                .commit();
    }

    private void applySystemInsets(View root) {
        MiscUtils.applySystemWindowInsets(root, true, (v, left, top, right, bottom) ->
                v.setPadding(left, top, right, bottom));
    }
}
