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

package com.archos.mediacenter.video.utils;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import android.view.MenuItem;

import com.archos.mediacenter.video.R;

public class VideoPreferencesLicencesActivity extends AppCompatActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        ThemeManager themeManager = ThemeManager.getInstance(this);
        boolean isIncognito = com.archos.mediacenter.video.player.PrivateMode.isActive();
        boolean isDark = themeManager.isBlackTheme();
        if (isIncognito) {
            setTheme(R.style.LucentSettingsTheme_Incognito);
        } else if (isDark) {
            setTheme(R.style.LucentSettingsTheme_Dark);
        } else {
            setTheme(R.style.LucentSettingsTheme_Light);
        }
        super.onCreate(savedInstanceState);
        setContentView(R.layout.preferences_licences);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setHomeButtonEnabled(true);
        }
    }
    
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
