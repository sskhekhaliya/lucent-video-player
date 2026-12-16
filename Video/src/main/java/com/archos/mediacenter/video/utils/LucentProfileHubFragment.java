package com.archos.mediacenter.video.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.archos.mediacenter.utils.ShortcutDbAdapter;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.ShortcutDb;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.sync.FirebaseSyncManager;
import com.archos.mediacenter.video.sync.LucentAdminClaimDialog;
import com.archos.mediacenter.video.sync.LucentAuthDialog;
import com.archos.mediacenter.video.sync.LucentFamilyInviteDialog;
import com.archos.mediacenter.video.sync.LucentServerMembersDialog;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Collections;
import java.util.Set;

public class LucentProfileHubFragment extends Fragment {

    private TextView mUserAvatar;
    private ImageView mUserAvatarImg;
    private TextView mUserName;
    private TextView mUserEmail;
    private TextView mBtnAuthAction;

    private TextView mServerIdView;
    private TextView mServerUriView;
    private ImageView mBtnCopyServerId;
    private TextView mServerSyncBadge;
    private View mBtnForceSync;
    private TextView mBtnConnectServer;

    private LinearLayout mAdminBadgeContainer;
    private TextView mAdminTitle;
    private TextView mAdminDesc;
    private TextView mBtnAdminAction;
    private TextView mBtnManageMembers;

    private TextView mBtnInviteFamily;
    private TextView mBtnJoinServer;

    private TextView mSecTitleMediaServer;
    private View mServerCard;

    private String mActiveServerId = null;
    private String mActiveBaseUri = null;
    private boolean mIsAdmin = false;
    private com.google.firebase.firestore.ListenerRegistration mServerLiveReg = null;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_lucent_profile_hub, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Bind Views
        mUserAvatar = view.findViewById(R.id.hub_user_avatar);
        mUserAvatarImg = view.findViewById(R.id.hub_user_avatar_img);
        if (mUserAvatarImg != null) {
            mUserAvatarImg.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View v, android.graphics.Outline outline) {
                    outline.setOval(0, 0, v.getWidth(), v.getHeight());
                }
            });
            mUserAvatarImg.setClipToOutline(true);
        }
        mUserName = view.findViewById(R.id.hub_user_name);
        mUserEmail = view.findViewById(R.id.hub_user_email);
        mBtnAuthAction = view.findViewById(R.id.hub_btn_auth_action);

        mServerIdView = view.findViewById(R.id.hub_server_id);
        mServerUriView = view.findViewById(R.id.hub_server_uri);
        mBtnCopyServerId = view.findViewById(R.id.hub_btn_copy_server_id);
        mServerSyncBadge = view.findViewById(R.id.hub_server_sync_badge);
        mBtnForceSync = view.findViewById(R.id.hub_btn_force_sync);

        mAdminBadgeContainer = view.findViewById(R.id.hub_admin_badge_container);
        mAdminTitle = view.findViewById(R.id.hub_admin_title);
        mAdminDesc = view.findViewById(R.id.hub_admin_desc);
        mBtnAdminAction = view.findViewById(R.id.hub_btn_admin_action);
        mBtnManageMembers = view.findViewById(R.id.hub_btn_manage_members);
        if (mBtnManageMembers != null) {
            mBtnManageMembers.setOnClickListener(v -> {
                if (getContext() != null && !TextUtils.isEmpty(mActiveServerId)) {
                    LucentServerMembersDialog.show(getContext(), mActiveServerId);
                }
            });
        }

        mBtnConnectServer = view.findViewById(R.id.hub_btn_connect_server);
        mBtnInviteFamily = view.findViewById(R.id.hub_btn_invite_family);
        mBtnJoinServer = view.findViewById(R.id.hub_btn_join_server);

        mSecTitleMediaServer = view.findViewById(R.id.hub_sec_title_media_server);
        mServerCard = view.findViewById(R.id.hub_server_card);

        resolveActiveServer();
        refreshUserCard();
        refreshAdminStatus();
        setupNavigationRows(view);
        applyTheme(view);

        // Auth Card Click
        View userCard = view.findViewById(R.id.hub_user_card);
        View.OnClickListener authClick = v -> {
            if (getContext() != null) {
                LucentAuthDialog.show(getContext(), user -> {
                    resolveActiveServer();
                    refreshUserCard();
                    refreshAdminStatus();
                });
            }
        };
        if (userCard != null) userCard.setOnClickListener(authClick);
        if (mBtnAuthAction != null) mBtnAuthAction.setOnClickListener(authClick);

        // Copy Server ID Click
        if (mBtnCopyServerId != null) {
            mBtnCopyServerId.setOnClickListener(v -> {
                if (getContext() != null && !TextUtils.isEmpty(mActiveServerId)) {
                    ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("Lucent Server ID", mActiveServerId));
                    Toast.makeText(getContext(), "Server ID copied to clipboard!", Toast.LENGTH_SHORT).show();
                }
            });
        }

        // Admin Action Click
        if (mBtnAdminAction != null) {
            mBtnAdminAction.setOnClickListener(v -> {
                if (getContext() != null) {
                    if (TextUtils.isEmpty(mActiveServerId)) {
                        Toast.makeText(getContext(), "Please add a storage server first in Files tab", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    FirebaseUser user = FirebaseSyncManager.getInstance(getContext()).getRealCurrentUser();
                    if (user == null) {
                        LucentAuthDialog.show(getContext(), u -> {
                            refreshUserCard();
                            refreshAdminStatus();
                        });
                        return;
                    }
                    LucentAdminClaimDialog.show(getContext(), mActiveServerId, mActiveBaseUri, isAdmin -> {
                        mIsAdmin = isAdmin;
                        refreshAdminStatus();
                    });
                }
            });
        }

        // Connect Server / Agent Setup Click
        if (mBtnConnectServer != null) {
            mBtnConnectServer.setOnClickListener(v -> {
                if (getContext() != null) {
                    if (!TextUtils.isEmpty(mActiveServerId)) {
                        LucentAdminClaimDialog.show(getContext(), mActiveServerId, mActiveBaseUri, isAdmin -> {
                            mIsAdmin = isAdmin;
                            refreshAdminStatus();
                        });
                    } else {
                        LucentAdminClaimDialog.showConnectNewServer(getContext(), isAdmin -> {
                            mIsAdmin = isAdmin;
                            resolveActiveServer();
                            refreshAdminStatus();
                        });
                    }
                }
            });
        }

        // Force Sync Now Click
        if (mBtnForceSync != null) {
            mBtnForceSync.setOnClickListener(v -> {
                if (getContext() != null) {
                    if (TextUtils.isEmpty(mActiveServerId)) {
                        Toast.makeText(getContext(), "Please connect a server first", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    FirebaseFirestore.getInstance().collection("servers").document(mActiveServerId)
                            .update("forceSyncRequestedAt", System.currentTimeMillis());
                    FirebaseSyncManager.getInstance(getContext()).syncAllConfiguredServers();
                    Toast.makeText(getContext(), "Force sync signal sent to server agent!", Toast.LENGTH_SHORT).show();
                }
            });
        }

        // Family Invite Click
        if (mBtnInviteFamily != null) {
            mBtnInviteFamily.setOnClickListener(v -> {
                if (getContext() != null) {
                    if (TextUtils.isEmpty(mActiveServerId)) {
                        Toast.makeText(getContext(), "Please add a storage server first in Files tab", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    LucentFamilyInviteDialog.show(getContext(), mActiveServerId, mActiveBaseUri);
                }
            });
        }

        // Join Server Click
        if (mBtnJoinServer != null) {
            mBtnJoinServer.setOnClickListener(v -> {
                if (getContext() != null) {
                    LucentFamilyInviteDialog.show(getContext(), mActiveServerId, mActiveBaseUri);
                }
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        resolveActiveServer();
        refreshUserCard();
        refreshAdminStatus();
        applyTheme(getView());
    }

    private void applyTheme(@Nullable View view) {
        if (view == null || getContext() == null) return;
        boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int groupCardBg = isIncognito ? R.drawable.bg_grouped_card_incognito :
                (isDark ? R.drawable.bg_grouped_card_dark : R.drawable.bg_grouped_card_light);
        int textPrimary = (isDark || isIncognito) ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isIncognito ? Color.parseColor("#A1A1AA") :
                (isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
        int secTitleColor = isIncognito ? Color.parseColor("#88A1A1AA") :
                (isDark ? Color.parseColor("#66FFFFFF") : Color.parseColor("#757B8A"));
        int chevronTint = (isDark || isIncognito) ? Color.parseColor("#44FFFFFF") : Color.parseColor("#40000000");
        int dividerColor = isIncognito ? Color.parseColor("#26A855F7") :
                (isDark ? Color.parseColor("#1AFFFFFF") : Color.parseColor("#14000000"));
        int pillBg = (isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light;

        // Apply Cards Background
        View userCard = view.findViewById(R.id.hub_user_card);
        View serverCard = view.findViewById(R.id.hub_server_card);
        View settingsCard = view.findViewById(R.id.hub_settings_card);
        if (userCard != null) userCard.setBackgroundResource(groupCardBg);
        if (serverCard != null) serverCard.setBackgroundResource(groupCardBg);
        if (settingsCard != null) settingsCard.setBackgroundResource(groupCardBg);

        // Section Titles
        TextView secMediaServer = view.findViewById(R.id.hub_sec_title_media_server);
        TextView secPreferences = view.findViewById(R.id.hub_sec_title_preferences);
        if (secMediaServer != null) secMediaServer.setTextColor(secTitleColor);
        if (secPreferences != null) secPreferences.setTextColor(secTitleColor);

        // User Card text
        if (mUserName != null) mUserName.setTextColor(textPrimary);
        if (mUserEmail != null) mUserEmail.setTextColor(textSecondary);

        // Server Card views
        TextView serverIdLabel = view.findViewById(R.id.hub_server_id_label);
        if (serverIdLabel != null) serverIdLabel.setTextColor(textSecondary);
        if (mServerIdView != null) mServerIdView.setTextColor(textPrimary);
        if (mBtnCopyServerId != null) {
            mBtnCopyServerId.setBackgroundResource(pillBg);
            mBtnCopyServerId.setColorFilter(textPrimary);
        }
        View serverDivider = view.findViewById(R.id.hub_server_divider);
        if (serverDivider != null) serverDivider.setBackgroundColor(dividerColor);

        // Admin badge container
        if (mAdminBadgeContainer != null) {
            mAdminBadgeContainer.setBackgroundResource(isIncognito ? R.drawable.bg_grouped_card_incognito : pillBg);
        }
        if (mAdminDesc != null) mAdminDesc.setTextColor(textSecondary);
        if (mBtnManageMembers != null) {
            mBtnManageMembers.setBackgroundResource(pillBg);
            mBtnManageMembers.setTextColor(textPrimary);
        }

        // Family sharing buttons
        if (mBtnInviteFamily != null) {
            mBtnInviteFamily.setBackgroundResource(pillBg);
            mBtnInviteFamily.setTextColor(textPrimary);
        }
        if (mBtnJoinServer != null) {
            mBtnJoinServer.setBackgroundResource(pillBg);
            mBtnJoinServer.setTextColor(textSecondary);
        }

        // Settings Rows Titles & Subtitles
        int[] rowTitles = {R.id.hub_title_playback, R.id.hub_title_subtitles, R.id.hub_title_trakt, R.id.hub_title_about};
        for (int id : rowTitles) {
            TextView tv = view.findViewById(id);
            if (tv != null) tv.setTextColor(textPrimary);
        }

        int[] rowSubtitles = {R.id.hub_subtitle_playback, R.id.hub_subtitle_subtitles, R.id.hub_subtitle_trakt, R.id.hub_subtitle_about};
        for (int id : rowSubtitles) {
            TextView tv = view.findViewById(id);
            if (tv != null) tv.setTextColor(textSecondary);
        }

        int[] chevrons = {R.id.chevron_playback, R.id.chevron_subtitles, R.id.chevron_trakt, R.id.chevron_about};
        for (int id : chevrons) {
            ImageView iv = view.findViewById(id);
            if (iv != null) iv.setColorFilter(chevronTint);
        }
    }

    public void updateMediaServerSectionVisibility(boolean visible) {
        FirebaseUser user = (getContext() != null)
                ? FirebaseSyncManager.getInstance(getContext()).getRealCurrentUser() : null;
        if (user == null) {
            visible = false;
        }

        int visibility = visible ? View.VISIBLE : View.GONE;
        if (mSecTitleMediaServer != null) {
            mSecTitleMediaServer.setVisibility(visibility);
        }
        if (mServerCard != null) {
            mServerCard.setVisibility(visibility);
        }
    }

    private void resolveActiveServer() {
        Context context = getContext();
        if (context == null) return;

        mActiveBaseUri = null;
        mActiveServerId = null;

        FirebaseUser user = FirebaseSyncManager.getInstance(context).getRealCurrentUser();
        if (user == null) {
            updateMediaServerSectionVisibility(false);
            return;
        }

        try {
            Set<String> invitedUris = context.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE)
                    .getStringSet("invited_source_uris", Collections.emptySet());
            Set<String> invitedServers = context.getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE)
                    .getStringSet("invited_server_ids", Collections.emptySet());
            boolean hasInvited = (invitedServers != null && !invitedServers.isEmpty())
                    || (invitedUris != null && !invitedUris.isEmpty());
            boolean hasUserAdded = FirebaseSyncManager.getInstance(context).hasUserAddedOnlineSource();

            if (!hasUserAdded && !hasInvited) {
                updateMediaServerSectionVisibility(false);
                return;
            }

            // 1. Check indexed shortcuts from ShortcutDbAdapter.VIDEO (prefer self-owned)
            Cursor cursor = ShortcutDbAdapter.VIDEO.queryAllShortcuts(context);
            if (cursor != null) {
                try {
                    int pathIdx = cursor.getColumnIndex(ShortcutDbAdapter.KEY_PATH);
                    while (cursor.moveToNext() && pathIdx != -1) {
                        String path = cursor.getString(pathIdx);
                        if (!TextUtils.isEmpty(path) && FirebaseSyncManager.isOnlineSourceUri(path)) {
                            String sId = FirebaseSyncManager.getInstance(context).getServerIdForShortcut(path);
                            boolean isInvited = (invitedUris != null && invitedUris.contains(path))
                                    || (sId != null && invitedServers != null && invitedServers.contains(sId));
                            if (!isInvited) {
                                mActiveBaseUri = path;
                                mActiveServerId = sId;
                                break;
                            }
                        }
                    }
                } finally {
                    cursor.close();
                }
            }

            // 2. Check NetworkCredentialsDatabase (e.g. newly added WebDAV / SMB server credentials)
            if (TextUtils.isEmpty(mActiveBaseUri)) {
                java.util.List<com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential> creds =
                        com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.getInstance().getAllPersistentCredentials();
                if (creds != null && !creds.isEmpty()) {
                    for (com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential c : creds) {
                        String uriStr = c.getUriString();
                        if (uriStr != null && !uriStr.isEmpty() && FirebaseSyncManager.isOnlineSourceUri(uriStr)) {
                            String sId = FirebaseSyncManager.getInstance(context).getServerIdForShortcut(uriStr);
                            boolean isInvited = (invitedUris != null && invitedUris.contains(uriStr))
                                    || (sId != null && invitedServers != null && invitedServers.contains(sId));
                            if (!isInvited) {
                                mActiveBaseUri = uriStr;
                                mActiveServerId = sId;
                                break;
                            }
                        }
                    }
                }
            }

            // 3. Fallback to ShortcutDb.STATIC
            if (TextUtils.isEmpty(mActiveBaseUri)) {
                ShortcutDb sDb = ShortcutDb.STATIC;
                java.util.List<ShortcutDb.Shortcut> shortcuts = sDb.getAllShortcuts(context);
                if (shortcuts != null && !shortcuts.isEmpty()) {
                    for (ShortcutDb.Shortcut sc : shortcuts) {
                        if (sc.uri != null && !sc.uri.isEmpty() && FirebaseSyncManager.isOnlineSourceUri(sc.uri)) {
                            String sId = FirebaseSyncManager.getInstance(context).getServerIdForShortcut(sc.uri);
                            boolean isInvited = (invitedUris != null && invitedUris.contains(sc.uri))
                                    || (sId != null && invitedServers != null && invitedServers.contains(sId));
                            if (!isInvited) {
                                mActiveBaseUri = sc.uri;
                                mActiveServerId = sId;
                                break;
                            }
                        }
                    }
                }
            }

            // 4. Fallback to Invited Server (for invited family members)
            if (TextUtils.isEmpty(mActiveServerId) && hasInvited) {
                if (invitedServers != null && !invitedServers.isEmpty()) {
                    mActiveServerId = invitedServers.iterator().next();
                }
                if (invitedUris != null && !invitedUris.isEmpty()) {
                    mActiveBaseUri = invitedUris.iterator().next();
                } else if (!TextUtils.isEmpty(mActiveServerId)) {
                    ShortcutDb sDb = ShortcutDb.STATIC;
                    java.util.List<ShortcutDb.Shortcut> shortcuts = sDb.getAllShortcuts(context);
                    if (shortcuts != null) {
                        for (ShortcutDb.Shortcut sc : shortcuts) {
                            if (sc.uri != null && FirebaseSyncManager.getInstance(context).getServerIdForShortcut(sc.uri).equals(mActiveServerId)) {
                                mActiveBaseUri = sc.uri;
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            android.util.Log.e("LucentProfileHub", "Error resolving active server", t);
        }

        boolean hasServer = !TextUtils.isEmpty(mActiveServerId);
        updateMediaServerSectionVisibility(hasServer);

        if (hasServer) {
            if (mServerIdView != null) mServerIdView.setText(mActiveServerId);
            if (mServerUriView != null) mServerUriView.setText(mActiveBaseUri != null ? mActiveBaseUri : "");
            if (mBtnCopyServerId != null) mBtnCopyServerId.setVisibility(View.VISIBLE);
        } else {
            if (mBtnCopyServerId != null) mBtnCopyServerId.setVisibility(View.GONE);
        }
    }

    private void refreshUserCard() {
        FirebaseUser user = getContext() != null ? FirebaseSyncManager.getInstance(getContext()).getRealCurrentUser() : null;
        boolean isDark = getContext() != null && ThemeManager.getInstance(getContext()).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        if (user != null) {
            if (getContext() != null) {
                FirebaseSyncManager.getInstance(getContext()).saveUserProfile(user, null);
            }
            String name = user.getDisplayName();
            String email = user.getEmail();
            String label = !TextUtils.isEmpty(name) ? name : (!TextUtils.isEmpty(email) ? email : "User");

            if (mUserName != null) mUserName.setText(label);
            if (mUserEmail != null) mUserEmail.setText("● Connected to Lucent Cloud");
            if (mUserAvatar != null) {
                mUserAvatar.setText(label.substring(0, 1).toUpperCase());
                mUserAvatar.setVisibility(View.VISIBLE);
            }
            String photoUrl = user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : null;
            if (TextUtils.isEmpty(photoUrl) && getContext() != null) {
                photoUrl = getContext().getSharedPreferences("lucent_auth_prefs", Context.MODE_PRIVATE)
                        .getString("google_photo_url_" + user.getUid(), null);
            }
            if (mUserAvatarImg != null && !TextUtils.isEmpty(photoUrl)) {
                mUserAvatarImg.setVisibility(View.VISIBLE);
                if (mUserAvatar != null) mUserAvatar.setVisibility(View.GONE);
                com.squareup.picasso.Picasso.get()
                        .load(photoUrl)
                        .into(mUserAvatarImg, new com.squareup.picasso.Callback() {
                            @Override
                            public void onSuccess() {}
                            @Override
                            public void onError(Exception e) {
                                if (mUserAvatarImg != null) mUserAvatarImg.setVisibility(View.GONE);
                                if (mUserAvatar != null) mUserAvatar.setVisibility(View.VISIBLE);
                            }
                        });
            } else if (mUserAvatarImg != null) {
                mUserAvatarImg.setVisibility(View.GONE);
            }
            if (mBtnAuthAction != null) {
                mBtnAuthAction.setText("Manage");
                mBtnAuthAction.setBackgroundResource((isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light);
                mBtnAuthAction.setTextColor((isDark || isIncognito) ? Color.WHITE : Color.parseColor("#111318"));
            }
        } else {
            if (mUserName != null) mUserName.setText("Guest Viewer");
            if (mUserEmail != null) mUserEmail.setText("Sign in to sync libraries & watch history");
            if (mUserAvatarImg != null) mUserAvatarImg.setVisibility(View.GONE);
            if (mUserAvatar != null) {
                mUserAvatar.setText("G");
                mUserAvatar.setVisibility(View.VISIBLE);
            }
            if (mBtnAuthAction != null) {
                mBtnAuthAction.setText("Sign In");
                mBtnAuthAction.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
                mBtnAuthAction.setTextColor(Color.parseColor("#111318"));
            }
        }
    }

    private void refreshAdminStatus() {
        FirebaseUser user = getContext() != null
                ? FirebaseSyncManager.getInstance(getContext()).getRealCurrentUser() : null;
        boolean isDark = getContext() != null && ThemeManager.getInstance(getContext()).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        if (user == null) {
            mIsAdmin = false;
            if (mServerLiveReg != null) {
                mServerLiveReg.remove();
                mServerLiveReg = null;
            }
            updateMediaServerSectionVisibility(false);
            return;
        }

        if (getContext() != null && !FirebaseSyncManager.getInstance(getContext()).hasUserAddedOnlineSource()) {
            updateMediaServerSectionVisibility(false);
            return;
        }

        if (TextUtils.isEmpty(mActiveServerId)) {
            updateMediaServerSectionVisibility(false);
            return;
        }

        if (mBtnInviteFamily != null) mBtnInviteFamily.setEnabled(true);

        if (mBtnAdminAction != null) mBtnAdminAction.setEnabled(true);

        if (mServerLiveReg != null) {
            mServerLiveReg.remove();
            mServerLiveReg = null;
        }

        if (!TextUtils.isEmpty(mActiveServerId)) {
            mServerLiveReg = FirebaseFirestore.getInstance().collection("servers")
                    .document(mActiveServerId)
                    .addSnapshotListener((snap, e) -> {
                        if (e != null || snap == null || !snap.exists() || getContext() == null) return;

                        Boolean isOnline = snap.getBoolean("online");
                        Long lastSeen = snap.getLong("lastSeenAt");
                        long now = System.currentTimeMillis();
                        // A server is only actively syncing if it sent a heartbeat within the last 2 minutes (120s)
                        boolean active = (lastSeen != null && lastSeen > 0 && (now - lastSeen < 120000));

                        if (mServerSyncBadge != null) {
                            if (active) {
                                mServerSyncBadge.setText("🟢 Auto-Sync Active (Every 30s)");
                                mServerSyncBadge.setTextColor(Color.parseColor("#34D399"));
                            } else if (lastSeen != null && lastSeen > 0) {
                                int min = (int) Math.max(1, (now - lastSeen) / 60000);
                                mServerSyncBadge.setText("⚪ Offline (Last seen " + min + " min ago)");
                                mServerSyncBadge.setTextColor(Color.parseColor("#8E929B"));
                            } else {
                                mServerSyncBadge.setText("⚪ Offline (Not connected yet)");
                                mServerSyncBadge.setTextColor(Color.parseColor("#8E929B"));
                            }
                        }
                    });
        }

        FirebaseFirestore.getInstance().collection("servers")
                .document(mActiveServerId)
                .get()
                .addOnSuccessListener(snap -> {
                    String adminUid = snap.getString("adminUid");
                    if (TextUtils.isEmpty(adminUid)) adminUid = snap.getString("ownerUid");
                    java.util.List<String> adminUids = (java.util.List<String>) snap.get("adminUids");
                    java.util.List<String> adminEmails = (java.util.List<String>) snap.get("adminEmails");
                    java.util.List<String> memberUids = (java.util.List<String>) snap.get("memberUids");
                    java.util.List<String> memberEmails = (java.util.List<String>) snap.get("memberEmails");

                    String curUid = user.getUid();
                    String curEmail = user.getEmail() != null ? user.getEmail().toLowerCase().trim() : null;

                    mIsAdmin = (!TextUtils.isEmpty(adminUid) && curUid.equals(adminUid))
                            || (adminUids != null && adminUids.contains(curUid))
                            || (adminEmails != null && curEmail != null && adminEmails.contains(curEmail));

                    Set<String> invitedServers = (getContext() != null) ? getContext().getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE)
                            .getStringSet("invited_server_ids", Collections.emptySet()) : null;

                    boolean isMember = (memberUids != null && memberUids.contains(curUid))
                            || (memberEmails != null && curEmail != null && memberEmails.contains(curEmail))
                            || (invitedServers != null && invitedServers.contains(mActiveServerId));

                    boolean isUnclaimed = !mIsAdmin && !isMember && TextUtils.isEmpty(adminUid)
                            && (adminUids == null || adminUids.isEmpty())
                            && (adminEmails == null || adminEmails.isEmpty());

                    if (mIsAdmin) {
                        updateMediaServerSectionVisibility(true);
                        if (mAdminTitle != null) {
                            mAdminTitle.setText("👑 Server Administrator (Verified)");
                            mAdminTitle.setTextColor(Color.parseColor("#34D399"));
                        }
                        if (mAdminDesc != null) {
                            mAdminDesc.setText("Full access to library automation, webhooks & family streaming.");
                        }
                        if (mBtnAdminAction != null) {
                            mBtnAdminAction.setVisibility(View.VISIBLE);
                            mBtnAdminAction.setText("⚡ Webhooks & Automation Settings");
                        }
                        if (mBtnManageMembers != null) {
                            mBtnManageMembers.setVisibility(View.VISIBLE);
                        }
                    } else if (isMember) {
                        updateMediaServerSectionVisibility(true);
                        if (mAdminTitle != null) {
                            mAdminTitle.setText("👥 Member Access");
                            mAdminTitle.setTextColor(Color.parseColor("#60A5FA"));
                        }
                        if (mAdminDesc != null) {
                            String ownerMail = (adminEmails != null && !adminEmails.isEmpty()) ? adminEmails.get(0) : "Server Owner";
                            mAdminDesc.setText("Connected to shared library (Admin: " + ownerMail + "). Streaming enabled.");
                        }
                        if (mBtnAdminAction != null) {
                            mBtnAdminAction.setVisibility(View.GONE);
                        }
                        if (mBtnManageMembers != null) {
                            mBtnManageMembers.setVisibility(View.GONE);
                        }
                    } else if (isUnclaimed) {
                        if (getContext() != null && FirebaseSyncManager.getInstance(getContext()).hasUserAddedOnlineSource()) {
                            updateMediaServerSectionVisibility(true);
                            if (mAdminTitle != null) {
                                mAdminTitle.setText("Server Ownership: Unclaimed");
                                mAdminTitle.setTextColor(Color.parseColor("#F59E0B"));
                            }
                            if (mAdminDesc != null) {
                                mAdminDesc.setText("Claim ownership to enable webhooks & family streaming.");
                            }
                            if (mBtnAdminAction != null) {
                                mBtnAdminAction.setVisibility(View.VISIBLE);
                                mBtnAdminAction.setText("👑 Claim Server Ownership");
                            }
                            if (mBtnManageMembers != null) {
                                mBtnManageMembers.setVisibility(View.GONE);
                            }
                        } else {
                            updateMediaServerSectionVisibility(false);
                        }
                    } else {
                        updateMediaServerSectionVisibility(true);
                        if (mAdminTitle != null) {
                            mAdminTitle.setText("👥 Member Access");
                            mAdminTitle.setTextColor(Color.parseColor("#60A5FA"));
                        }
                        if (mAdminDesc != null) {
                            mAdminDesc.setText("Connected to family shared server. Streaming enabled.");
                        }
                        if (mBtnAdminAction != null) {
                            mBtnAdminAction.setVisibility(View.GONE);
                        }
                        if (mBtnManageMembers != null) {
                            mBtnManageMembers.setVisibility(View.GONE);
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    Set<String> invitedServers = (getContext() != null) ? getContext().getSharedPreferences("lucent_sources_meta", Context.MODE_PRIVATE)
                            .getStringSet("invited_server_ids", Collections.emptySet()) : null;
                    if (invitedServers != null && invitedServers.contains(mActiveServerId)) {
                        updateMediaServerSectionVisibility(true);
                        if (mAdminTitle != null) {
                            mAdminTitle.setText("👥 Member Access");
                            mAdminTitle.setTextColor(Color.parseColor("#60A5FA"));
                        }
                        if (mAdminDesc != null) {
                            mAdminDesc.setText("Connected to family shared server. Streaming enabled.");
                        }
                        if (mBtnAdminAction != null) mBtnAdminAction.setVisibility(View.GONE);
                        if (mBtnManageMembers != null) mBtnManageMembers.setVisibility(View.GONE);
                        return;
                    }
                    updateMediaServerSectionVisibility(false);
                });
    }

    private void setupNavigationRows(View view) {
        // Row 1: Playback & Appearance
        View navPlayback = view.findViewById(R.id.hub_nav_playback);
        if (navPlayback != null) {
            navPlayback.setOnClickListener(v -> openDetailedPreferences());
        }

        // Row 2: Subtitles & Scraping
        View navSubtitles = view.findViewById(R.id.hub_nav_subtitles);
        if (navSubtitles != null) {
            navSubtitles.setOnClickListener(v -> openDetailedPreferences());
        }

        // Row 3: Trakt.tv
        View navTrakt = view.findViewById(R.id.hub_nav_trakt);
        if (navTrakt != null) {
            navTrakt.setOnClickListener(v -> openDetailedPreferences());
        }

        // Row 4: About & Licenses
        View navAbout = view.findViewById(R.id.hub_nav_about);
        if (navAbout != null) {
            navAbout.setOnClickListener(v -> {
                if (getActivity() != null) {
                    startActivity(new Intent(getActivity(), VideoPreferencesLicencesActivity.class));
                }
            });
        }
    }

    private void openDetailedPreferences() {
        if (getActivity() == null) return;
        getActivity().getSupportFragmentManager().beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out,
                        android.R.anim.fade_in, android.R.anim.fade_out)
                .replace(R.id.settings_fragment_container, new VideoPreferencesFragment())
                .addToBackStack("detailed_settings")
                .commit();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (mServerLiveReg != null) {
            mServerLiveReg.remove();
            mServerLiveReg = null;
        }
    }
}
