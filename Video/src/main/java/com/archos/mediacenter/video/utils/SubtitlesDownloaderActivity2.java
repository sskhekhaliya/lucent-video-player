// Copyright 2023 Courville Software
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

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.archos.mediacenter.video.browser.TorrentObserverService;

/**
 * Activity wrapper around {@link LucentSubtitleDownloaderDialog} for non-player screens.
 */
public class SubtitlesDownloaderActivity2 extends AppCompatActivity {

    public static final String FILE_URL = "fileUrl";
    public static final String FILE_NAME = "fileName"; // friendly name for Upnp
    public static final String FILE_SIZE = "fileSize";

    private Dialog mDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Intent intent = getIntent();
        if (intent == null || !intent.hasExtra(FILE_URL)) {
            finish();
            return;
        }
        String fileUrl = intent.getStringExtra(FILE_URL);
        String friendlyName = intent.hasExtra(FILE_NAME) ? intent.getStringExtra(FILE_NAME) : null;

        mDialog = LucentSubtitleDownloaderDialog.show(
                this,
                fileUrl,
                friendlyName,
                () -> setResult(Activity.RESULT_OK),
                () -> {
                    if (!isFinishing() && !isDestroyed()) {
                        finish();
                    }
                }
        );
        if (mDialog == null) {
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        TorrentObserverService.resumed(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        TorrentObserverService.paused(this);
    }

    @Override
    protected void onDestroy() {
        if (mDialog != null && mDialog.isShowing()) {
            mDialog.dismiss();
        }
        super.onDestroy();
    }
}
