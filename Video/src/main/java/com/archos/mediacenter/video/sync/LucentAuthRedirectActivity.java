package com.archos.mediacenter.video.sync;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.Nullable;

import com.google.firebase.auth.internal.GenericIdpActivity;

/**
 * Trampoline activity that catches the OAuth browser redirect from handler.js
 * (custom schemes like com.googleusercontent.apps... or com.lucent.player)
 * and extracts the callback parameters (link, eventId, firebaseError)
 * before forwarding them directly to Firebase Auth's GenericIdpActivity as Intent extras.
 */
public class LucentAuthRedirectActivity extends Activity {
    private static final String TAG = "LucentAuthRedirect";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null || intent.getData() == null) {
            finish();
            return;
        }

        Uri uri = intent.getData();
        Log.d(TAG, "Received auth redirect URI: " + uri);

        String link = null;
        String eventId = null;
        String firebaseError = null;

        String deepLinkId = uri.getQueryParameter("deep_link_id");
        if (!TextUtils.isEmpty(deepLinkId)) {
            try {
                Uri innerUri = Uri.parse(deepLinkId);
                link = innerUri.getQueryParameter("link");
                eventId = innerUri.getQueryParameter("eventId");
                firebaseError = innerUri.getQueryParameter("firebaseError");
            } catch (Exception e) {
                Log.w(TAG, "Error parsing deep_link_id: " + deepLinkId, e);
            }
        }

        if (TextUtils.isEmpty(link)) {
            link = uri.getQueryParameter("link");
        }
        if (TextUtils.isEmpty(eventId)) {
            eventId = uri.getQueryParameter("eventId");
        }
        if (TextUtils.isEmpty(firebaseError)) {
            firebaseError = uri.getQueryParameter("firebaseError");
        }

        Intent forwardIntent = new Intent(this, GenericIdpActivity.class);
        forwardIntent.setAction(Intent.ACTION_VIEW);
        forwardIntent.setData(Uri.parse("genericidp://firebase.auth/"));

        if (!TextUtils.isEmpty(firebaseError)) {
            forwardIntent.putExtra("firebaseError", firebaseError);
        } else {
            if (!TextUtils.isEmpty(link)) {
                forwardIntent.putExtra("link", link);
            } else if (!TextUtils.isEmpty(deepLinkId)) {
                forwardIntent.putExtra("link", deepLinkId);
            }
            if (!TextUtils.isEmpty(eventId)) {
                forwardIntent.putExtra("eventId", eventId);
            }
        }

        forwardIntent.putExtra("encryptionEnabled", false);
        forwardIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            startActivity(forwardIntent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to forward intent to GenericIdpActivity", e);
        }

        try {
            Intent bringToFront = new Intent(this, com.archos.mediacenter.video.browser.MainActivity.class);
            bringToFront.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(bringToFront);
        } catch (Exception ignored) {}

        finish();
    }
}
