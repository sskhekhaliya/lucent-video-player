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

package com.archos.mediacenter.video.player;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ProcessLifecycleOwner;
import androidx.preference.PreferenceManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PlayerBrightnessManager implements DefaultLifecycleObserver {

    private static final Logger log = LoggerFactory.getLogger(PlayerBrightnessManager.class);

    private static PlayerBrightnessManager sPlayerBrightnessManager;
    private static int mBrightness = -1; // 0 to 30
    private View mBrightnessOverlay;

    private static volatile boolean isForeground = true;

    public static PlayerBrightnessManager getInstance(){
        if(sPlayerBrightnessManager==null) {
            sPlayerBrightnessManager = new PlayerBrightnessManager();
            ProcessLifecycleOwner.get().getLifecycle().addObserver(sPlayerBrightnessManager);
        }
        return sPlayerBrightnessManager;
    }

    public void setBrightnessOverlay(View overlay) {
        mBrightnessOverlay = overlay;
        if (mBrightness >= 0) {
            applyOverlay(mBrightness);
        }
    }

    public void setBrightness(Activity activity, int brightness){
        if (brightness == -1) {
            mBrightness = -1;
            WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            activity.getWindow().setAttributes(lp);
            applyOverlay(-1);
        } else {
            int level = Math.round((brightness * 30.0f) / 255.0f);
            level = Math.max(0, Math.min(30, level));
            mBrightness = level;
            WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
            lp.screenBrightness = 1.0f;
            activity.getWindow().setAttributes(lp);
            applyOverlay(level);
        }
        saveCurrentBrightness(activity, brightness);
    }
    
    public static void saveCurrentBrightness(Context context, int brightness) {
        PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext())
                .edit().putInt("brightness_saved", brightness).apply();
    }

    public void restoreBrightness(Activity activity){
        mBrightness = PreferenceManager.getDefaultSharedPreferences(activity.getApplicationContext())
                .getInt("brightness_saved_level", 25);
        if (mBrightness < 0 || mBrightness > 30) mBrightness = 25;

        // Ensure maximum window dynamic range so software overlay has full headroom
        WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
        lp.screenBrightness = 1.0f;
        activity.getWindow().setAttributes(lp);

        applyOverlay(mBrightness);
    }

    public static float getBrightness(Window window) {
        return (float) getLinearBrightness(window) / 30.0f;
    }

    public static int getLinearBrightness(Window window) {
        if (mBrightness < 0) {
            return 25;
        }
        return mBrightness;
    }

    public static void setLinearBrightness(int level, boolean direction, Window window) {
        level = Math.max(0, Math.min(30, level));
        mBrightness = level;
        if (sPlayerBrightnessManager != null) {
            sPlayerBrightnessManager.applyOverlay(level);
        }
    }

    public void applyOverlay(int level) {
        if (mBrightnessOverlay == null) return;
        if (level < 0 || level >= 30) {
            mBrightnessOverlay.setAlpha(0.0f);
            mBrightnessOverlay.setVisibility(View.GONE);
        } else {
            // Level 0: 90% black scrim (comfortable dark viewing)
            // Level 15: 45% black scrim
            // Level 29: 3% black scrim
            float fraction = (float) level / 30.0f;
            float alpha = (1.0f - fraction) * 0.90f;
            mBrightnessOverlay.setVisibility(View.VISIBLE);
            mBrightnessOverlay.setAlpha(alpha);
        }
    }

    public void saveBrightnessLevel(Context context) {
        if (context != null && mBrightness >= 0) {
            PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext())
                    .edit()
                    .putInt("brightness_saved_level", mBrightness)
                    .putInt("brightness_saved", Math.round((mBrightness * 255.0f) / 30.0f))
                    .apply();
        }
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        isForeground = false;
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        isForeground = true;
    }
}
