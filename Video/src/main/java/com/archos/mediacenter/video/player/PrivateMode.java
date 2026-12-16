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
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.CheckBox;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.archos.filecorelibrary.samba.NetworkCredentialsDatabase;
import com.archos.mediacenter.utils.ShortcutDbAdapter;
import com.archos.mediacenter.video.R;
import com.archos.mediaprovider.video.VideoStore;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class PrivateMode {

    private static String DONT_SHOW_PRIVATE_MODE_DIALOG = "dont_show_private_mode_dialog";
    private static boolean DONT_SHOW_PRIVATE_MODE_DIALOG_DEFAULT = false;

    private static final String PREF_PRIVATE_MODE = "PREF_PRIVATE_MODE";
    private static final String PREF_PRIVATE_VAULT_URIS = "PREF_PRIVATE_VAULT_URIS";

    private static boolean mActivated = false;

    // Ephemeral shortcut URIs added during the current Incognito session (Burn on Exit)
    private static final Set<String> sEphemeralShortcutUris = Collections.synchronizedSet(new HashSet<>());

    public static void init(Context context) {
        mActivated = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_PRIVATE_MODE, false);
    }

    public static void setActive(Context context, boolean activate) {
        mActivated = activate;
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(PREF_PRIVATE_MODE, mActivated).apply();
    }

    public static boolean isActive() {
        return mActivated;
    }

    public static void toggle(Context context) {
        setActive(context, !mActivated);
    }

    // -------------------------------------------------------------------------
    // HYBRID INCOGNITO STORAGE: Ephemeral Session & Private Vault Tracking
    // -------------------------------------------------------------------------

    public static void addEphemeralSource(Context context, String uri) {
        if (uri != null && !uri.isEmpty()) {
            sEphemeralShortcutUris.add(uri);
        }
    }

    public static boolean isEphemeralSource(String uri) {
        return uri != null && sEphemeralShortcutUris.contains(uri);
    }

    public static int getEphemeralSourceCount() {
        return sEphemeralShortcutUris.size();
    }

    public static void addPrivateVaultSource(Context context, String uri) {
        if (context == null || uri == null || uri.isEmpty()) return;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        Set<String> current = new HashSet<>(prefs.getStringSet(PREF_PRIVATE_VAULT_URIS, Collections.emptySet()));
        current.add(uri);
        prefs.edit().putStringSet(PREF_PRIVATE_VAULT_URIS, current).apply();
    }

    public static void removePrivateVaultSource(Context context, String uri) {
        if (context == null || uri == null || uri.isEmpty()) return;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        Set<String> current = new HashSet<>(prefs.getStringSet(PREF_PRIVATE_VAULT_URIS, Collections.emptySet()));
        if (current.remove(uri)) {
            prefs.edit().putStringSet(PREF_PRIVATE_VAULT_URIS, current).apply();
        }
    }

    public static boolean isPrivateVaultSource(Context context, String uri) {
        if (context == null || uri == null || uri.isEmpty()) return false;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        Set<String> current = prefs.getStringSet(PREF_PRIVATE_VAULT_URIS, Collections.emptySet());
        return current.contains(uri);
    }

    public static Set<String> getPrivateVaultUris(Context context) {
        if (context == null) return Collections.emptySet();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getStringSet(PREF_PRIVATE_VAULT_URIS, Collections.emptySet());
    }

    /**
     * Purges all ephemeral sources added during this Incognito session:
     * Deletes shortcuts, saved credentials, and any indexed video records from the database.
     */
    public static void purgeEphemeralSession(Context context) {
        if (context == null) return;
        synchronized (sEphemeralShortcutUris) {
            for (String uri : sEphemeralShortcutUris) {
                try {
                    ShortcutDbAdapter.VIDEO.deleteShortcut(context, uri);
                } catch (Throwable ignored) {}

                try {
                    NetworkCredentialsDatabase.getInstance().deleteCredential(uri);
                } catch (Throwable ignored) {}

                try {
                    context.getContentResolver().delete(
                            VideoStore.Video.Media.EXTERNAL_CONTENT_URI,
                            VideoStore.Video.Media.DATA + " LIKE ?",
                            new String[]{uri + "%"}
                    );
                } catch (Throwable ignored) {}
            }
            sEphemeralShortcutUris.clear();
        }
    }

    // -------------------------------------------------------------------------
    // INCOGNITO DIALOGS: Turn ON Warning & Turn OFF Confirmation
    // -------------------------------------------------------------------------

    public static void showTurnOnDialog(final Activity activity, final Runnable onConfirmed) {
        if (activity == null || activity.isFinishing()) return;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.incognito_turn_on_title)
                .setMessage(R.string.incognito_turn_on_message)
                .setPositiveButton(R.string.incognito_turn_on_action, (dialog, which) -> {
                    setActive(activity, true);
                    if (onConfirmed != null) onConfirmed.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create().show();
    }

    public static void showTurnOffDialog(final Activity activity, final Runnable onConfirmed) {
        if (activity == null || activity.isFinishing()) return;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.incognito_turn_off_title)
                .setMessage(R.string.incognito_turn_off_message)
                .setPositiveButton(R.string.incognito_turn_off_action, (dialog, which) -> {
                    purgeEphemeralSession(activity);
                    setActive(activity, false);
                    if (onConfirmed != null) onConfirmed.run();
                })
                .setNegativeButton(R.string.incognito_stay_action, null)
                .create().show();
    }

    public static boolean canShowDialog(Context context) {
        return !PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(DONT_SHOW_PRIVATE_MODE_DIALOG, DONT_SHOW_PRIVATE_MODE_DIALOG_DEFAULT);
    }

    private static void dontShowDialog(Context context) {
        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
        editor.putBoolean(DONT_SHOW_PRIVATE_MODE_DIALOG, true);
        editor.apply();
    }

    public static void showDialog(final Activity activity) {
        View customView = activity.getLayoutInflater().inflate(R.layout.private_mode_dialog, null);
        final CheckBox dontShowAgain = (CheckBox) customView.findViewById(R.id.dont_show_again);
        new AlertDialog.Builder(activity)
                .setTitle(R.string.private_mode)
                .setView(customView)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (dontShowAgain.isChecked()) {
                            dontShowDialog(activity);
                        }
                    }
                })
                .create().show();
    }

    public static void resetDontShowDialog(Context context) {
        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
        editor.putBoolean(DONT_SHOW_PRIVATE_MODE_DIALOG, false);
        editor.apply();
    }

}
