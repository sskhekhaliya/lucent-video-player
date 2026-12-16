package com.archos.mediacenter.video.profile;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.archos.mediacenter.video.browser.LucentWidgetManager;
import com.archos.mediacenter.video.sync.FirebaseSyncManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages Lucent User Profiles (Netflix-style multi-profile system).
 * Handles profile caching, active profile selection, DiceBear Big Smile seeds,
 * and seamless cloud sync to /users/{uid}/profiles.
 */
public class LucentProfileManager {
    private static final String TAG = "LucentProfileManager";
    private static final String PREF_NAME = "lucent_profiles_prefs";
    private static final String KEY_ACTIVE_PROFILE_ID = "active_profile_id";
    private static final String KEY_PROFILES_JSON = "profiles_list_json";
    private static final String KEY_PROFILE_SELECTED_THIS_SESSION = "profile_selected_session";

    public static final List<String> CURATED_AVATAR_SEEDS = Collections.unmodifiableList(Arrays.asList(
            "Felix", "Luna", "Jack", "Aneka", "Buster", "Milo", "Oliver", "Leo", "Sasha", "Jasper",
            "Coco", "Sam", "Bella", "Daisy", "Max", "Zoe", "Ruby", "Shadow", "Rocky", "Oscar"
    ));

    private static volatile LucentProfileManager sInstance;
    private final Context mContext;
    private final SharedPreferences mPrefs;
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final List<OnProfileChangeListener> mListeners = new CopyOnWriteArrayList<>();

    private List<LucentProfile> mCachedProfiles = new ArrayList<>();
    private LucentProfile mActiveProfile;

    public interface OnProfileChangeListener {
        void onProfileChanged(@NonNull LucentProfile activeProfile);
        void onProfilesListUpdated(@NonNull List<LucentProfile> profiles);
    }

    public interface OnProfilesLoadedListener {
        void onLoaded(@NonNull List<LucentProfile> profiles);
    }

    public static LucentProfileManager getInstance(Context context) {
        if (sInstance == null) {
            synchronized (LucentProfileManager.class) {
                if (sInstance == null) {
                    sInstance = new LucentProfileManager(context.getApplicationContext());
                }
            }
        }
        return sInstance;
    }

    private LucentProfileManager(Context context) {
        mContext = context;
        mPrefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        loadProfilesFromDisk();
    }

    public void addListener(OnProfileChangeListener listener) {
        if (listener != null && !mListeners.contains(listener)) {
            mListeners.add(listener);
        }
    }

    public void removeListener(OnProfileChangeListener listener) {
        mListeners.remove(listener);
    }

    /**
     * Loads cached profiles from local disk. If none exist, initializes a default profile.
     */
    private synchronized void loadProfilesFromDisk() {
        mCachedProfiles.clear();
        String jsonStr = mPrefs.getString(KEY_PROFILES_JSON, null);
        if (jsonStr != null && !jsonStr.trim().isEmpty()) {
            try {
                JSONArray arr = new JSONArray(jsonStr);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    LucentProfile p = LucentProfile.fromJson(obj);
                    if (p != null) {
                        mCachedProfiles.add(p);
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed parsing profiles json from disk", e);
            }
        }

        // Default primary profile if empty
        if (mCachedProfiles.isEmpty()) {
            String defaultName = LucentWidgetManager.getActiveProfileName(mContext);
            if (defaultName == null || defaultName.trim().isEmpty()) {
                defaultName = LucentProfile.DEFAULT_PROFILE_NAME;
            }
            LucentProfile defaultProfile = new LucentProfile(LucentProfile.DEFAULT_PROFILE_ID, defaultName, LucentProfile.DEFAULT_AVATAR_SEED, false);
            mCachedProfiles.add(defaultProfile);
            saveProfilesToDisk();
        }

        String activeId = mPrefs.getString(KEY_ACTIVE_PROFILE_ID, LucentProfile.DEFAULT_PROFILE_ID);
        mActiveProfile = null;
        for (LucentProfile p : mCachedProfiles) {
            if (p.id.equals(activeId)) {
                mActiveProfile = p;
                break;
            }
        }
        if (mActiveProfile == null && !mCachedProfiles.isEmpty()) {
            mActiveProfile = mCachedProfiles.get(0);
        }
    }

    private synchronized void saveProfilesToDisk() {
        try {
            JSONArray arr = new JSONArray();
            for (LucentProfile p : mCachedProfiles) {
                arr.put(p.toJson());
            }
            mPrefs.edit().putString(KEY_PROFILES_JSON, arr.toString()).apply();
        } catch (Exception e) {
            Log.e(TAG, "Failed saving profiles to disk", e);
        }
    }

    public synchronized List<LucentProfile> getProfiles() {
        return new ArrayList<>(mCachedProfiles);
    }

    @NonNull
    public synchronized LucentProfile getActiveProfile() {
        if (mActiveProfile == null) {
            loadProfilesFromDisk();
        }
        if (mActiveProfile == null) {
            mActiveProfile = new LucentProfile();
        }
        return mActiveProfile;
    }

    public synchronized void setActiveProfile(@NonNull LucentProfile profile) {
        String oldProfileId = mActiveProfile != null ? mActiveProfile.id : null;
        mActiveProfile = profile;
        mPrefs.edit()
                .putString(KEY_ACTIVE_PROFILE_ID, profile.id)
                .putBoolean(KEY_PROFILE_SELECTED_THIS_SESSION, true)
                .apply();

        // Update legacy widget preference
        LucentWidgetManager.setActiveProfileName(mContext, profile.name);

        Log.i(TAG, "Active profile switched to: " + profile.name + " (" + profile.id + ")");

        // Notify FirebaseSyncManager of profile switch
        try {
            FirebaseSyncManager.getInstance(mContext).onProfileChanged(oldProfileId, profile.id);
        } catch (Throwable t) {
            Log.w(TAG, "Error notifying FirebaseSyncManager of profile change", t);
        }

        // Notify UI listeners on Main Thread
        mMainHandler.post(() -> {
            for (OnProfileChangeListener listener : mListeners) {
                listener.onProfileChanged(profile);
            }
        });
    }

    public boolean hasSelectedProfileThisSession() {
        return mPrefs.getBoolean(KEY_PROFILE_SELECTED_THIS_SESSION, false);
    }

    public void markProfilePickerShown() {
        mPrefs.edit().putBoolean(KEY_PROFILE_SELECTED_THIS_SESSION, true).apply();
    }

    /**
     * Adds a new profile locally and syncs to Cloud Firestore under /users/{uid}/profiles/{profileId}.
     */
    public synchronized LucentProfile createProfile(String name, String avatarSeed, boolean isKids) {
        String id = "prof_" + System.currentTimeMillis();
        LucentProfile newProfile = new LucentProfile(id, name, avatarSeed, isKids);
        mCachedProfiles.add(newProfile);
        saveProfilesToDisk();

        // Push to Cloud
        syncProfileToCloud(newProfile);

        // Notify
        mMainHandler.post(() -> {
            for (OnProfileChangeListener listener : mListeners) {
                listener.onProfilesListUpdated(getProfiles());
            }
        });

        return newProfile;
    }

    public synchronized void updateProfile(@NonNull LucentProfile profile) {
        for (int i = 0; i < mCachedProfiles.size(); i++) {
            if (mCachedProfiles.get(i).id.equals(profile.id)) {
                mCachedProfiles.set(i, profile);
                break;
            }
        }
        saveProfilesToDisk();
        syncProfileToCloud(profile);

        if (mActiveProfile != null && mActiveProfile.id.equals(profile.id)) {
            mActiveProfile = profile;
            LucentWidgetManager.setActiveProfileName(mContext, profile.name);
            mMainHandler.post(() -> {
                for (OnProfileChangeListener listener : mListeners) {
                    listener.onProfileChanged(profile);
                }
            });
        }

        mMainHandler.post(() -> {
            for (OnProfileChangeListener listener : mListeners) {
                listener.onProfilesListUpdated(getProfiles());
            }
        });
    }

    public synchronized void deleteProfile(@NonNull String profileId) {
        if (LucentProfile.DEFAULT_PROFILE_ID.equals(profileId)) {
            Log.w(TAG, "Cannot delete default profile");
            return;
        }

        LucentProfile toRemove = null;
        for (LucentProfile p : mCachedProfiles) {
            if (p.id.equals(profileId)) {
                toRemove = p;
                break;
            }
        }

        if (toRemove != null) {
            mCachedProfiles.remove(toRemove);
            saveProfilesToDisk();

            // Delete from Cloud
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user != null) {
                try {
                    FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(user.getUid())
                            .collection("profiles")
                            .document(profileId)
                            .delete();
                } catch (Throwable t) {
                    Log.w(TAG, "Failed deleting profile from cloud", t);
                }
            }

            // If active was deleted, switch to first available
            if (mActiveProfile != null && mActiveProfile.id.equals(profileId)) {
                if (!mCachedProfiles.isEmpty()) {
                    setActiveProfile(mCachedProfiles.get(0));
                }
            }

            mMainHandler.post(() -> {
                for (OnProfileChangeListener listener : mListeners) {
                    listener.onProfilesListUpdated(getProfiles());
                }
            });
        }
    }

    private void syncProfileToCloud(LucentProfile profile) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || profile == null) return;

        mExecutor.execute(() -> {
            try {
                FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(user.getUid())
                        .collection("profiles")
                        .document(profile.id)
                        .set(profile.toMap(), SetOptions.merge())
                        .addOnSuccessListener(v -> Log.i(TAG, "Profile " + profile.name + " synced to cloud"))
                        .addOnFailureListener(e -> Log.w(TAG, "Failed syncing profile to cloud: " + e.getMessage()));
            } catch (Throwable t) {
                Log.w(TAG, "Error pushing profile to Firestore", t);
            }
        });
    }

    /**
     * On first Google sign-in, if the default profile still has its generic default name,
     * rename it to the user's first name from Google displayName.
     */
    public synchronized void applyGoogleFirstNameIfDefault(@androidx.annotation.Nullable FirebaseUser user) {
        if (user == null) return;
        String displayName = user.getDisplayName();
        if (displayName == null || displayName.trim().isEmpty()) return;
        String firstName = displayName.trim().split("\\s+")[0];
        if (firstName.isEmpty()) return;

        for (LucentProfile p : mCachedProfiles) {
            if (LucentProfile.DEFAULT_PROFILE_ID.equals(p.id)
                    && (LucentProfile.DEFAULT_PROFILE_NAME.equalsIgnoreCase(p.name)
                    || "Main Profile".equalsIgnoreCase(p.name))) {
                p.name = firstName;
                saveProfilesToDisk();
                final LucentProfile updated = p;
                mMainHandler.post(() -> {
                    for (OnProfileChangeListener l : mListeners) {
                        l.onProfilesListUpdated(getProfiles());
                        if (mActiveProfile != null && mActiveProfile.id.equals(updated.id)) {
                            l.onProfileChanged(updated);
                        }
                    }
                });
                break;
            }
        }
    }

    /**
     * Fetches user profiles from Firestore (/users/{uid}/profiles).
     * If user has no profiles on cloud yet, registers the local active profile.
     */
    public void fetchProfilesFromCloud(OnProfilesLoadedListener listener) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            if (listener != null) listener.onLoaded(getProfiles());
            return;
        }

        try {
            FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(user.getUid())
                    .collection("profiles")
                    .get()
                    .addOnSuccessListener(queryDocumentSnapshots -> {
                        if (queryDocumentSnapshots != null && !queryDocumentSnapshots.isEmpty()) {
                            synchronized (LucentProfileManager.this) {
                                mCachedProfiles.clear();
                                for (DocumentSnapshot doc : queryDocumentSnapshots.getDocuments()) {
                                    LucentProfile p = LucentProfile.fromMap(doc.getId(), doc.getData());
                                    if (p != null) {
                                        mCachedProfiles.add(p);
                                    }
                                }
                                saveProfilesToDisk();
                                // Ensure active profile matches
                                String activeId = mPrefs.getString(KEY_ACTIVE_PROFILE_ID, LucentProfile.DEFAULT_PROFILE_ID);
                                boolean found = false;
                                for (LucentProfile p : mCachedProfiles) {
                                    if (p.id.equals(activeId)) {
                                        mActiveProfile = p;
                                        found = true;
                                        break;
                                    }
                                }
                                if (!found && !mCachedProfiles.isEmpty()) {
                                    mActiveProfile = mCachedProfiles.get(0);
                                }
                            }
                        } else {
                            // First time cloud setup: use Google first name for default profile if still default
                            applyGoogleFirstNameIfDefault(user);
                            for (LucentProfile p : getProfiles()) {
                                syncProfileToCloud(p);
                            }
                        }
                        if (listener != null) {
                            listener.onLoaded(getProfiles());
                        }
                        mMainHandler.post(() -> {
                            for (OnProfileChangeListener l : mListeners) {
                                l.onProfilesListUpdated(getProfiles());
                            }
                        });
                    })
                    .addOnFailureListener(e -> {
                        Log.w(TAG, "Failed fetching profiles from cloud: " + e.getMessage());
                        if (listener != null) listener.onLoaded(getProfiles());
                    });
        } catch (Throwable t) {
            Log.w(TAG, "Error fetching profiles", t);
            if (listener != null) listener.onLoaded(getProfiles());
        }
    }
}
