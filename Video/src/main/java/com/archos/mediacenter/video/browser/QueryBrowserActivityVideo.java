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

package com.archos.mediacenter.video.browser;

import android.app.SearchManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import android.util.Log;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.info.VideoInfoActivity;
import com.archos.mediacenter.video.utils.ThemeManager;

public class QueryBrowserActivityVideo extends AppCompatActivity {
    private final static String TAG = "QueryBrowserActivityVideo";

    public static final String EXTRA_SEARCH_MODE = "extra_search_mode";
    public static final int MODE_DEFAULT = 0;
    public static final int MODE_CAST = 1;
    public static final int MODE_GENRE = 2;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        supportRequestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        ThemeManager themeManager = ThemeManager.getInstance(this);
        if (themeManager.isBlackTheme()) {
            setTheme(R.style.ArchosThemeBlackNoActionBar);
        } else {
            setTheme(R.style.ArchosThemeBlueNoActionBar);
        }
        themeManager.applyWindowTheme(this);
        super.onCreate(savedInstanceState);
        setTitle("");
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        // Ensure edge-to-edge transparent system windows matching MainActivity
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        setContentView(R.layout.activity_query_browser);

        Intent intent = getIntent();
        String action = intent != null ? intent.getAction() : null;
        Log.d(TAG, "onCreate : intent action=" + action);

        if (Intent.ACTION_VIEW.equals(action)) {
            // this is something we got from the search bar
            Uri uri = intent != null ? intent.getData() : null;
            resumeVideo(uri);
            finish();
            return;
        }

        if (savedInstanceState == null) {
            int mode = intent != null ? intent.getIntExtra(EXTRA_SEARCH_MODE, MODE_DEFAULT) : MODE_DEFAULT;
            String query = intent != null ? intent.getStringExtra(SearchManager.QUERY) : null;
            if (query == null || query.trim().isEmpty()) {
                query = intent != null ? intent.getStringExtra("filter_string") : null;
            }
            if (query == null) {
                query = "";
            }

            Fragment fragment;
            if (mode == MODE_CAST) {
                fragment = LucentCategoryDetailFragment.newInstanceForCast(query);
            } else if (mode == MODE_GENRE) {
                long genreId = intent != null ? intent.getLongExtra("extra_genre_id", -1) : -1;
                String movieIds = intent != null ? intent.getStringExtra("extra_genre_movie_ids") : null;
                fragment = LucentCategoryDetailFragment.newInstanceForGenre(genreId, query, movieIds);
            } else {
                fragment = LucentCategoryDetailFragment.newInstanceForCast(query);
            }

            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.content, fragment)
                    .commit();
        }
    }

    private void resumeVideo(Uri uri) {
        VideoInfoActivity.startInstance(this, null, uri, -1L);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
