package com.archos.mediacenter.video.sync;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/**
 * Receives silent FCM data pushes when new media is uploaded to a subscribed server
 * and triggers an immediate one-time background catalog sync + artwork prefetch.
 */
public class LucentFirebaseMessagingService extends FirebaseMessagingService {

    private static final String TAG = "LucentFcmService";

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        Map<String, String> data = remoteMessage.getData();
        if (data == null || data.isEmpty()) {
            return;
        }
        String type = data.get("type");
        if ("sync_catalog".equals(type) || data.containsKey("serverId")) {
            Log.i(TAG, "Received silent FCM sync push (type=" + type + ", serverId=" + data.get("serverId") + ")");
            LucentBackgroundSyncWorker.runOnce(getApplicationContext());
        }
    }

    @Override
    public void onNewToken(@NonNull String token) {
        Log.d(TAG, "FCM registration token refreshed");
    }
}
