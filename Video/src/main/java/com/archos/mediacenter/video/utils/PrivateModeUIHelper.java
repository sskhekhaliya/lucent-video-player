// Copyright 2025 Nova Video Player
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
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.player.PrivateMode;

/**
 * Utility class to manage private mode UI indicators across fragments
 */
public class PrivateModeUIHelper {

    /**
     * Add a private mode indicator icon to the fragment's root view
     * Call this from onViewCreated() of fragments that need the indicator
     * 
     * @param activity The host activity
     * @param rootView The root view of the fragment (must be a ViewGroup)
     * @return The created ImageView, or null if rootView is not a ViewGroup
     */
    public static ImageView addPrivateModeIndicator(Activity activity, View rootView) {
        // Disabled per UI design
        return null;
    }
    
    /**
     * Update the visibility of the private mode indicator
     * Call this whenever the background is updated or private mode is toggled
     * 
     * @param rootView The root view containing the indicator
     */
    public static void updatePrivateModeIndicator(View rootView) {
        // Disabled per UI design
    }
}