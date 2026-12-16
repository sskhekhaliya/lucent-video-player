package com.archos.mediacenter.video.sync;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class LucentAdminClaimDialog {

    public interface OnAdminStatusChangedListener {
        void onAdminStatusChanged(boolean isAdmin);
    }

    public static void showConnectNewServer(@NonNull Context context, @Nullable OnAdminStatusChangedListener listener) {
        android.content.SharedPreferences prefs = context.getSharedPreferences("lucent_server_ids", Context.MODE_PRIVATE);
        String pendingServerId = prefs.getString("pending_claim_server_id", null);
        if (TextUtils.isEmpty(pendingServerId)) {
            pendingServerId = "srv_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            prefs.edit().putString("pending_claim_server_id", pendingServerId).apply();
        }
        show(context, pendingServerId, null, listener);
    }

    public static void createAndShowNewServer(@NonNull Context context, @Nullable OnAdminStatusChangedListener listener) {
        String newServerId = "srv_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        android.content.SharedPreferences prefs = context.getSharedPreferences("lucent_server_ids", Context.MODE_PRIVATE);
        prefs.edit().putString("pending_claim_server_id", newServerId).apply();
        show(context, newServerId, null, listener);
    }

    public static void show(@NonNull Context context, @NonNull String serverId, @Nullable OnAdminStatusChangedListener listener) {
        show(context, serverId, null, listener);
    }

    public static void show(@NonNull Context context, @NonNull String serverId, @Nullable String serverBaseUri, @Nullable OnAdminStatusChangedListener listener) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View root = LayoutInflater.from(context).inflate(R.layout.dialog_lucent_auth, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int dialogBg = isIncognito ? R.drawable.glass_bottom_sheet_bg_incognito :
                (isDark ? R.drawable.glass_bottom_sheet_bg : R.drawable.glass_bottom_sheet_bg_light);
        root.setBackgroundResource(dialogBg);

        int textPrimary = (isDark || isIncognito) ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isIncognito ? Color.parseColor("#A1A1AA") :
                (isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
        int cardBg = isIncognito ? R.drawable.bg_grouped_card_incognito :
                (isDark ? R.drawable.bg_grouped_card_dark : R.drawable.bg_grouped_card_light);
        int urlBoxBg = (isDark || isIncognito) ? R.drawable.glass_edittext_bg_dark : R.drawable.glass_edittext_bg_light;

        LinearLayout rootContainer = (LinearLayout) root;
        rootContainer.removeAllViews();
        rootContainer.setPadding(48, 36, 48, 64);

        TextView title = new TextView(context);
        title.setText("⚡ Connect & Claim Server");
        title.setTextColor(textPrimary);
        title.setTextSize(18.5f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, 0, 0, 4);
        rootContainer.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText("Server ID: " + serverId);
        subtitle.setTextColor(textSecondary);
        subtitle.setTextSize(13f);
        subtitle.setPadding(0, 0, 0, 24);
        rootContainer.addView(subtitle);

        FirebaseUser user = FirebaseSyncManager.getInstance(context).getRealCurrentUser();
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        if (user == null) {
            TextView errorText = new TextView(context);
            errorText.setText("You must sign in with a Lucent Cloud account first to claim or connect a server.");
            errorText.setTextColor(Color.parseColor("#EF4444"));
            errorText.setTextSize(14f);
            rootContainer.addView(errorText);

            TextView btnSignIn = new TextView(context);
            btnSignIn.setText("Sign In to Lucent Cloud");
            btnSignIn.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
            btnSignIn.setTextColor(Color.parseColor("#111318"));
            btnSignIn.setGravity(android.view.Gravity.CENTER);
            btnSignIn.setTypeface(null, android.graphics.Typeface.BOLD);
            btnSignIn.setPadding(0, 26, 0, 26);
            LinearLayout.LayoutParams lpBtn = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lpBtn.setMargins(0, 24, 0, 0);
            rootContainer.addView(btnSignIn, lpBtn);
            btnSignIn.setOnClickListener(v -> {
                dialog.dismiss();
                LucentAuthDialog.show(context, u -> {
                    show(context, serverId, serverBaseUri, listener);
                });
            });
            dialog.show();
            return;
        }

        // Real-time Status Card
        TextView statusCard = new TextView(context);
        statusCard.setBackgroundResource(cardBg);
        statusCard.setTextColor(Color.parseColor("#F59E0B"));
        statusCard.setPadding(36, 32, 36, 32);
        statusCard.setText("⏳ Waiting for server agent...\nRun the 1-line command below on your server to claim ownership and start auto-sync.");
        statusCard.setTextSize(13.5f);
        statusCard.setLineSpacing(6f, 1f);
        rootContainer.addView(statusCard);

        // Command mode tabs (Linux, Docker, WebDAV)
        LinearLayout tabsRow = new LinearLayout(context);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setPadding(0, 28, 0, 16);
        rootContainer.addView(tabsRow);

        TextView tabLinux = new TextView(context);
        TextView tabDocker = new TextView(context);
        TextView tabWebdav = new TextView(context);

        int tabActiveBg = (isDark || isIncognito) ? R.drawable.search_chip_active_dark : R.drawable.search_chip_active_light;
        int tabInactiveBg = (isDark || isIncognito) ? R.drawable.search_chip_inactive_dark : R.drawable.search_chip_inactive_light;

        setupTab(tabLinux, "🐧 Linux / VPS", true, tabActiveBg, textPrimary);
        setupTab(tabDocker, "🐳 Docker", false, tabInactiveBg, textSecondary);
        setupTab(tabWebdav, "🌐 WebDAV", false, tabInactiveBg, textSecondary);

        tabsRow.addView(tabLinux, new LinearLayout.LayoutParams(0, (int) (36 * context.getResources().getDisplayMetrics().density), 1f));
        tabsRow.addView(tabDocker, new LinearLayout.LayoutParams(0, (int) (36 * context.getResources().getDisplayMetrics().density), 1f));
        tabsRow.addView(tabWebdav, new LinearLayout.LayoutParams(0, (int) (36 * context.getResources().getDisplayMetrics().density), 1f));

        // Code snippet box
        TextView codeBox = new TextView(context);
        codeBox.setBackgroundResource(urlBoxBg);
        codeBox.setTextColor(Color.parseColor("#60A5FA"));
        codeBox.setTextSize(12.5f);
        codeBox.setTypeface(android.graphics.Typeface.MONOSPACE);
        codeBox.setPadding(32, 28, 32, 28);
        codeBox.setTextIsSelectable(true);
        codeBox.setLineSpacing(4f, 1f);
        LinearLayout.LayoutParams lpCode = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpCode.setMargins(0, 0, 0, 18);
        rootContainer.addView(codeBox, lpCode);

        // Copy button
        TextView btnCopy = new TextView(context);
        btnCopy.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
        btnCopy.setTextColor(Color.parseColor("#111318"));
        btnCopy.setText("📋 Copy Setup Command");
        btnCopy.setGravity(android.view.Gravity.CENTER);
        btnCopy.setTypeface(null, android.graphics.Typeface.BOLD);
        btnCopy.setPadding(0, 26, 0, 26);
        rootContainer.addView(btnCopy);

        // Option to setup a different/new server
        TextView btnConnectAnother = new TextView(context);
        btnConnectAnother.setText("➕ Setup a New / Different Server");
        btnConnectAnother.setTextColor(textSecondary);
        btnConnectAnother.setTextSize(12.5f);
        btnConnectAnother.setGravity(android.view.Gravity.CENTER);
        btnConnectAnother.setPadding(0, 20, 0, 8);
        btnConnectAnother.setClickable(true);
        btnConnectAnother.setFocusable(true);
        btnConnectAnother.setOnClickListener(v -> {
            dialog.dismiss();
            createAndShowNewServer(context, listener);
        });
        rootContainer.addView(btnConnectAnother);

        // Actions Container (Force Sync, Assign Admin, Delete Server)
        LinearLayout adminActions = new LinearLayout(context);
        adminActions.setOrientation(LinearLayout.VERTICAL);
        adminActions.setPadding(0, 24, 0, 0);
        adminActions.setVisibility(View.GONE);
        rootContainer.addView(adminActions);

        // Force Sync Now Button
        TextView btnForceSync = new TextView(context);
        btnForceSync.setBackgroundResource((isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light);
        btnForceSync.setTextColor(Color.parseColor("#34D399"));
        btnForceSync.setText("⚡ Force Sync Now (Ping Server Agent)");
        btnForceSync.setGravity(android.view.Gravity.CENTER);
        btnForceSync.setTypeface(null, android.graphics.Typeface.BOLD);
        btnForceSync.setPadding(0, 24, 0, 24);
        adminActions.addView(btnForceSync);

        btnForceSync.setOnClickListener(v -> {
            db.collection("servers").document(serverId).update("forceSyncRequestedAt", System.currentTimeMillis());
            FirebaseSyncManager.getInstance(context).syncAllConfiguredServers();
            Toast.makeText(context, "Force sync signal sent to server agent!", Toast.LENGTH_SHORT).show();
        });

        // Current selected mode tracker
        final int[] selectedMode = new int[]{0}; // 0 = Linux, 1 = Docker, 2 = WebDAV
        final String[] currentToken = new String[]{""};

        Runnable updateCommandText = () -> {
            String tok = currentToken[0];
            String webdavBase = (serverBaseUri != null && !serverBaseUri.isEmpty())
                    ? serverBaseUri : "http://ip:port/webdav";

            if (selectedMode[0] == 0) {
                // Linux / VPS 1-liner
                codeBox.setText("curl -fsSL https://get.lucent.tv | bash -s -- --token \"" + tok + "\" --server-id \"" + serverId + "\" --path \"/path/to/media\"");
            } else if (selectedMode[0] == 1) {
                // Docker run
                codeBox.setText("docker run -d --name lucent-agent --restart unless-stopped \\\n" +
                        "  -e TOKEN=\"" + tok + "\" \\\n" +
                        "  -e SERVER_ID=\"" + serverId + "\" \\\n" +
                        "  -e STORAGE_PATH=\"/media\" \\\n" +
                        "  -v /path/to/media:/media ghcr.io/lucent/agent:latest");
            } else {
                // WebDAV mode
                codeBox.setText("docker run -d --name lucent-agent --restart unless-stopped \\\n" +
                        "  -e TOKEN=\"" + tok + "\" \\\n" +
                        "  -e SERVER_ID=\"" + serverId + "\" \\\n" +
                        "  -e STORAGE_TYPE=\"webdav\" \\\n" +
                        "  -e WEBDAV_URL=\"" + webdavBase + "\" \\\n" +
                        "  -e WEBDAV_USER=\"admin\" -e WEBDAV_PASS=\"secret\" \\\n" +
                        "  ghcr.io/lucent/agent:latest");
            }
        };

        tabLinux.setOnClickListener(v -> {
            selectedMode[0] = 0;
            updateTabStyles(tabLinux, tabDocker, tabWebdav, 0, tabActiveBg, tabInactiveBg, textPrimary, textSecondary);
            updateCommandText.run();
        });

        tabDocker.setOnClickListener(v -> {
            selectedMode[0] = 1;
            updateTabStyles(tabLinux, tabDocker, tabWebdav, 1, tabActiveBg, tabInactiveBg, textPrimary, textSecondary);
            updateCommandText.run();
        });

        tabWebdav.setOnClickListener(v -> {
            selectedMode[0] = 2;
            updateTabStyles(tabLinux, tabDocker, tabWebdav, 2, tabActiveBg, tabInactiveBg, textPrimary, textSecondary);
            updateCommandText.run();
        });

        btnCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Lucent Agent Command", codeBox.getText().toString()));
                Toast.makeText(context, "Command copied to clipboard!", Toast.LENGTH_SHORT).show();
            }
        });

        // Initialize or resolve server token in Firestore
        db.collection("servers").document(serverId).get().addOnSuccessListener(snap -> {
            if (snap != null && snap.exists()) {
                String existingAdmin = snap.getString("adminUid");
                if (TextUtils.isEmpty(existingAdmin)) existingAdmin = snap.getString("ownerUid");
                List<String> existingAdminUids = (List<String>) snap.get("adminUids");
                List<String> existingAdminEmails = (List<String>) snap.get("adminEmails");
                String curEmail = (user.getEmail() != null) ? user.getEmail().toLowerCase().trim() : null;

                boolean userIsAdmin = (!TextUtils.isEmpty(existingAdmin) && user.getUid().equals(existingAdmin))
                        || (existingAdminUids != null && existingAdminUids.contains(user.getUid()))
                        || (existingAdminEmails != null && curEmail != null && existingAdminEmails.contains(curEmail));

                boolean hasAdmin = !TextUtils.isEmpty(existingAdmin) || (existingAdminUids != null && !existingAdminUids.isEmpty());

                if (!userIsAdmin && hasAdmin) {
                    Toast.makeText(context, "You are connected as a member. Admin settings are managed by the server owner.", Toast.LENGTH_LONG).show();
                    dialog.dismiss();
                    return;
                }
            }

            String token = null;
            if (snap != null && snap.exists()) {
                token = snap.getString("serverToken");
                if (TextUtils.isEmpty(token)) token = snap.getString("server_token");
                if (TextUtils.isEmpty(token)) token = snap.getString("webhookSecret");
            }

            Map<String, Object> baseData = new HashMap<>();
            if (serverBaseUri != null && !serverBaseUri.isEmpty()) {
                baseData.put("baseUri", serverBaseUri);
                try {
                    android.net.Uri u = android.net.Uri.parse(serverBaseUri);
                    baseData.put("scheme", u.getScheme() != null ? u.getScheme() : "webdav");
                    baseData.put("host", u.getHost() != null ? u.getHost() : "");
                    baseData.put("port", u.getPort());
                    baseData.put("path", u.getPath() != null ? u.getPath() : "");
                } catch (Throwable ignored) {}
            }

            if (TextUtils.isEmpty(token)) {
                token = "luc_tok_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                baseData.put("serverId", serverId);
                baseData.put("serverToken", token);
                baseData.put("webhookSecret", token);
                baseData.put("ownerUid", user.getUid());
                baseData.put("adminUids", Collections.singletonList(user.getUid()));
                if (user.getEmail() != null) {
                    baseData.put("adminEmails", Collections.singletonList(user.getEmail()));
                }
                baseData.put("online", false);
                baseData.put("lastSeenAt", 0L);
                baseData.put("createdAt", System.currentTimeMillis());
                db.collection("servers").document(serverId).set(baseData, SetOptions.merge());
            } else if (!baseData.isEmpty()) {
                db.collection("servers").document(serverId).set(baseData, SetOptions.merge());
            }

            currentToken[0] = token;
            updateCommandText.run();
        });

        // Real-time Firestore snapshot listener for instant claim & heartbeat connection
        ListenerRegistration listenerReg = db.collection("servers").document(serverId).addSnapshotListener((snap, e) -> {
            if (e != null || snap == null || !snap.exists()) return;

            Boolean isOnline = snap.getBoolean("online");
            Long lastSeen = snap.getLong("lastSeenAt");
            long now = System.currentTimeMillis();
            // A server is only actively syncing if it sent a heartbeat within the last 2 minutes (120s)
            boolean active = (lastSeen != null && lastSeen > 0 && (now - lastSeen < 120000));

            if (active) {
                android.content.SharedPreferences prefs = context.getSharedPreferences("lucent_server_ids", Context.MODE_PRIVATE);
                if (serverId.equals(prefs.getString("pending_claim_server_id", null))) {
                    prefs.edit().remove("pending_claim_server_id").apply();
                }
                statusCard.setText("✅ Server Successfully Claimed & Connected!\n🟢 Auto-Sync Active (Every 30s)\nLast seen: Just now");
                statusCard.setTextColor(Color.parseColor("#34D399"));
                statusCard.setBackgroundResource((isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light);
                adminActions.setVisibility(View.VISIBLE);
                FirebaseSyncManager.getInstance(context).markServerClaimed(serverId, true);
                if (listener != null) listener.onAdminStatusChanged(true);
            } else {
                if (lastSeen != null && lastSeen > 0) {
                    int min = (int) Math.max(1, (now - lastSeen) / 60000);
                    statusCard.setText("⚪ Server Offline (Last seen " + min + " min ago)\nRun the command below on your server to resume auto-sync.");
                } else {
                    statusCard.setText("⏳ Waiting for server connection...\nRun the command below on your server to claim ownership and start auto-sync.");
                }
                statusCard.setTextColor(Color.parseColor("#F59E0B"));
                statusCard.setBackgroundResource(cardBg);
            }

            // Populate Admin Actions if verified admin
            List<String> adminUids = (List<String>) snap.get("adminUids");
            List<String> adminEmails = (List<String>) snap.get("adminEmails");
            String adminUid = snap.getString("adminUid");
            boolean isAdmin = (!TextUtils.isEmpty(adminUid) && user.getUid().equals(adminUid))
                    || (adminUids != null && adminUids.contains(user.getUid()))
                    || (adminEmails != null && user.getEmail() != null && adminEmails.contains(user.getEmail()));

            if (isAdmin && adminActions.getChildCount() <= 1) {
                // Button: Change Vault / Streaming Credentials
                TextView btnCreds = new TextView(context);
                btnCreds.setBackgroundResource((isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light);
                btnCreds.setTextColor(textPrimary);
                btnCreds.setText("🔐 Change Streaming Credentials (User/Pass)");
                btnCreds.setGravity(android.view.Gravity.CENTER);
                btnCreds.setTypeface(null, android.graphics.Typeface.BOLD);
                btnCreds.setPadding(0, 24, 0, 24);
                LinearLayout.LayoutParams lpCreds = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lpCreds.setMargins(0, 16, 0, 0);
                adminActions.addView(btnCreds, lpCreds);

                btnCreds.setOnClickListener(v -> {
                    showEditStreamingCredentialsDialog(context, serverId, serverBaseUri, snap, () -> {
                        dialog.dismiss();
                        show(context, serverId, serverBaseUri, listener);
                    });
                });

                // Button: Assign Another Administrator
                TextView btnAssign = new TextView(context);
                btnAssign.setBackgroundResource((isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light);
                btnAssign.setTextColor(textPrimary);
                btnAssign.setText("👥 Assign Another Administrator");
                btnAssign.setGravity(android.view.Gravity.CENTER);
                btnAssign.setTypeface(null, android.graphics.Typeface.BOLD);
                btnAssign.setPadding(0, 24, 0, 24);
                LinearLayout.LayoutParams lpAssign = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lpAssign.setMargins(0, 16, 0, 0);
                adminActions.addView(btnAssign, lpAssign);

                final List<String> fAdminUids = adminUids != null ? new ArrayList<>(adminUids) : new ArrayList<>();
                final List<String> fAdminEmails = adminEmails != null ? new ArrayList<>(adminEmails) : new ArrayList<>();

                btnAssign.setOnClickListener(v -> {
                    showAssignAdminDialog(context, serverId, fAdminUids, fAdminEmails, user, () -> {
                        dialog.dismiss();
                        show(context, serverId, serverBaseUri, listener);
                    });
                });

                // Button: Delete Server from Cloud
                TextView btnDelete = new TextView(context);
                btnDelete.setBackgroundResource((isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light);
                btnDelete.setTextColor(Color.parseColor("#EF4444"));
                btnDelete.setText("🗑️ Delete Server from Cloud");
                btnDelete.setGravity(android.view.Gravity.CENTER);
                btnDelete.setTypeface(null, android.graphics.Typeface.BOLD);
                btnDelete.setPadding(0, 24, 0, 24);
                LinearLayout.LayoutParams lpDel = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lpDel.setMargins(0, 16, 0, 0);
                adminActions.addView(btnDelete, lpDel);

                btnDelete.setOnClickListener(v -> {
                    showDeleteServerConfirmDialog(context, serverId, () -> {
                        dialog.dismiss();
                    });
                });
            }
        });

        dialog.setOnDismissListener(d -> listenerReg.remove());
        dialog.show();
    }

    private static void setupTab(TextView tab, String label, boolean active, int bgRes, int textColor) {
        tab.setText(label);
        tab.setGravity(android.view.Gravity.CENTER);
        tab.setTextSize(12f);
        tab.setTypeface(null, active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        tab.setBackgroundResource(bgRes);
        tab.setTextColor(textColor);
        tab.setPadding(8, 0, 8, 0);
    }

    private static void updateTabStyles(TextView t1, TextView t2, TextView t3, int activeIdx, int activeBg, int inactiveBg, int textPrimary, int textSecondary) {
        t1.setBackgroundResource(activeIdx == 0 ? activeBg : inactiveBg);
        t1.setTextColor(activeIdx == 0 ? textPrimary : textSecondary);
        t1.setTypeface(null, activeIdx == 0 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);

        t2.setBackgroundResource(activeIdx == 1 ? activeBg : inactiveBg);
        t2.setTextColor(activeIdx == 1 ? textPrimary : textSecondary);
        t2.setTypeface(null, activeIdx == 1 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);

        t3.setBackgroundResource(activeIdx == 2 ? activeBg : inactiveBg);
        t3.setTextColor(activeIdx == 2 ? textPrimary : textSecondary);
        t3.setTypeface(null, activeIdx == 2 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    private static void showEditStreamingCredentialsDialog(@NonNull Context context,
                                                           @NonNull String serverId,
                                                           @Nullable String serverBaseUri,
                                                           @NonNull DocumentSnapshot snap,
                                                           @NonNull Runnable onComplete) {
        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int textPrimary = (isDark || isIncognito) ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isIncognito ? Color.parseColor("#A1A1AA") :
                (isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
        int urlBoxBg = (isDark || isIncognito) ? R.drawable.glass_edittext_bg_dark : R.drawable.glass_edittext_bg_light;

        BottomSheetDialog credsDialog = new BottomSheetDialog(context, R.style.LucentBottomSheetDialogTheme);
        View root = LayoutInflater.from(context).inflate(R.layout.dialog_lucent_auth, null);
        credsDialog.setContentView(root);

        if (credsDialog.getWindow() != null) {
            credsDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            credsDialog.getWindow().setNavigationBarColor(
                    isIncognito ? Color.parseColor("#181224")
                            : (isDark ? Color.parseColor("#16181E") : Color.WHITE));
        }
        credsDialog.setOnShowListener(d -> {
            android.widget.FrameLayout bottomSheet = credsDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
            }
        });

        int dialogBg = isIncognito ? R.drawable.glass_bottom_sheet_bg_incognito :
                (isDark ? R.drawable.glass_bottom_sheet_bg : R.drawable.glass_bottom_sheet_bg_light);
        root.setBackgroundResource(dialogBg);

        LinearLayout container = (LinearLayout) root;
        container.removeAllViews();
        container.setPadding(48, 36, 48, 64);

        TextView title = new TextView(context);
        title.setText("🔐 Streaming Vault Credentials");
        title.setTextColor(textPrimary);
        title.setTextSize(18f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, 0, 0, 6);
        container.addView(title);

        TextView desc = new TextView(context);
        desc.setText("Set the storage credentials (WebDAV) used by you and your invited members to stream from this server:");
        desc.setTextColor(textSecondary);
        desc.setTextSize(13f);
        desc.setPadding(0, 0, 0, 20);
        container.addView(desc);

        // Pre-fill existing credentials
        String curUser = snap.getString("username");
        if (TextUtils.isEmpty(curUser)) curUser = snap.getString("streamerUsername");
        String curEnc = snap.getString("encryptedPassword");
        if (TextUtils.isEmpty(curEnc)) curEnc = snap.getString("encryptedStreamerPassword");
        String curPlainPass = !TextUtils.isEmpty(curEnc) ? CloudCredentialCipher.decrypt(curEnc) : "";

        TextView labelUser = new TextView(context);
        labelUser.setText("Streaming Username");
        labelUser.setTextColor(textSecondary);
        labelUser.setTextSize(12f);
        labelUser.setPadding(0, 0, 0, 6);
        container.addView(labelUser);

        EditText inputUser = new EditText(context);
        inputUser.setHint("e.g. streaming or admin");
        inputUser.setTextColor(textPrimary);
        inputUser.setBackgroundResource(urlBoxBg);
        inputUser.setPadding(28, 22, 28, 22);
        inputUser.setTextSize(14f);
        if (!TextUtils.isEmpty(curUser)) inputUser.setText(curUser);
        container.addView(inputUser);

        TextView labelPass = new TextView(context);
        labelPass.setText("Streaming Password");
        labelPass.setTextColor(textSecondary);
        labelPass.setTextSize(12f);
        labelPass.setPadding(0, 16, 0, 6);
        container.addView(labelPass);

        EditText inputPass = new EditText(context);
        inputPass.setHint("Password");
        inputPass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        inputPass.setTextColor(textPrimary);
        inputPass.setBackgroundResource(urlBoxBg);
        inputPass.setPadding(28, 22, 28, 22);
        inputPass.setTextSize(14f);
        if (!TextUtils.isEmpty(curPlainPass)) inputPass.setText(curPlainPass);
        container.addView(inputPass);

        TextView btnSave = new TextView(context);
        btnSave.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
        btnSave.setTextColor(Color.parseColor("#111318"));
        btnSave.setText("💾 Save & Sync to All Members");
        btnSave.setGravity(android.view.Gravity.CENTER);
        btnSave.setTypeface(null, android.graphics.Typeface.BOLD);
        btnSave.setPadding(0, 26, 0, 26);
        LinearLayout.LayoutParams lpBtn = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpBtn.setMargins(0, 28, 0, 0);
        container.addView(btnSave, lpBtn);

        btnSave.setOnClickListener(v -> {
            String newUser = inputUser.getText().toString().trim();
            String newPass = inputPass.getText().toString().trim();
            if (TextUtils.isEmpty(newUser)) {
                Toast.makeText(context, "Username cannot be empty.", Toast.LENGTH_SHORT).show();
                return;
            }

            String encPass = !TextUtils.isEmpty(newPass) ? CloudCredentialCipher.encrypt(newPass) : "";
            Map<String, Object> updates = new HashMap<>();
            updates.put("username", newUser);
            updates.put("encryptedPassword", encPass);
            updates.put("updatedAt", System.currentTimeMillis());

            FirebaseFirestore.getInstance().collection("servers").document(serverId).update(updates)
                    .addOnSuccessListener(aVoid -> {
                        String effectiveBase = serverBaseUri;
                        if (TextUtils.isEmpty(effectiveBase)) {
                            effectiveBase = snap.getString("baseUri");
                        }
                        if (!TextUtils.isEmpty(effectiveBase)) {
                            FirebaseSyncManager.saveStreamingCredentials(context, effectiveBase, newUser, newPass);
                        }
                        Toast.makeText(context, "Credentials updated & pushed to all members!", Toast.LENGTH_SHORT).show();
                        credsDialog.dismiss();
                        onComplete.run();
                    })
                    .addOnFailureListener(e -> Toast.makeText(context, "Update failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });

        credsDialog.show();
    }

    private static void showAssignAdminDialog(@NonNull Context context,
                                              @NonNull String serverId,
                                              @NonNull List<String> currentAdminUids,
                                              @NonNull List<String> currentAdminEmails,
                                              @NonNull FirebaseUser currentUser,
                                              @NonNull Runnable onComplete) {
        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int textPrimary = (isDark || isIncognito) ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isIncognito ? Color.parseColor("#A1A1AA") :
                (isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
        int urlBoxBg = (isDark || isIncognito) ? R.drawable.glass_edittext_bg_dark : R.drawable.glass_edittext_bg_light;

        BottomSheetDialog assignDialog = new BottomSheetDialog(context);
        View root = LayoutInflater.from(context).inflate(R.layout.dialog_lucent_auth, null);
        assignDialog.setContentView(root);

        if (assignDialog.getWindow() != null) {
            assignDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        int dialogBg = isIncognito ? R.drawable.glass_bottom_sheet_bg_incognito :
                (isDark ? R.drawable.glass_bottom_sheet_bg : R.drawable.glass_bottom_sheet_bg_light);
        root.setBackgroundResource(dialogBg);

        LinearLayout container = (LinearLayout) root;
        container.removeAllViews();
        container.setPadding(48, 36, 48, 64);

        TextView title = new TextView(context);
        title.setText("👥 Assign Administrator");
        title.setTextColor(textPrimary);
        title.setTextSize(18f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, 0, 0, 6);
        container.addView(title);

        TextView desc = new TextView(context);
        desc.setText("Enter the Lucent Cloud email or User ID of the person you want to make an administrator:");
        desc.setTextColor(textSecondary);
        desc.setTextSize(13f);
        desc.setPadding(0, 0, 0, 24);
        container.addView(desc);

        EditText input = new EditText(context);
        input.setHint("user@example.com or User UID");
        input.setHintTextColor(textSecondary);
        input.setTextColor(textPrimary);
        input.setBackgroundResource(urlBoxBg);
        input.setPadding(32, 28, 32, 28);
        input.setTextSize(14f);
        input.setSingleLine(true);
        container.addView(input);

        TextView btnSubmit = new TextView(context);
        btnSubmit.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
        btnSubmit.setTextColor(Color.parseColor("#111318"));
        btnSubmit.setText("Assign Administrator");
        btnSubmit.setGravity(android.view.Gravity.CENTER);
        btnSubmit.setTypeface(null, android.graphics.Typeface.BOLD);
        btnSubmit.setPadding(0, 28, 0, 28);
        LinearLayout.LayoutParams lpBtn = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpBtn.setMargins(0, 24, 0, 0);
        container.addView(btnSubmit, lpBtn);

        btnSubmit.setOnClickListener(v -> {
            String val = input.getText().toString().trim();
            if (TextUtils.isEmpty(val)) {
                Toast.makeText(context, "Please enter an email or User ID.", Toast.LENGTH_SHORT).show();
                return;
            }

            if (val.contains("@")) {
                if (!currentAdminEmails.contains(val)) currentAdminEmails.add(val);
            } else {
                if (!currentAdminUids.contains(val)) currentAdminUids.add(val);
            }

            Map<String, Object> updateMap = new HashMap<>();
            updateMap.put("adminUids", currentAdminUids);
            updateMap.put("adminEmails", currentAdminEmails);

            FirebaseFirestore.getInstance().collection("servers").document(serverId).update(updateMap)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(context, "Administrator added successfully!", Toast.LENGTH_SHORT).show();
                        assignDialog.dismiss();
                        onComplete.run();
                    })
                    .addOnFailureListener(e -> Toast.makeText(context, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });

        assignDialog.show();
    }

    private static void showDeleteServerConfirmDialog(@NonNull Context context,
                                                     @NonNull String serverId,
                                                     @NonNull Runnable onComplete) {
        new AlertDialog.Builder(context)
                .setTitle("Delete Server from Cloud?")
                .setMessage("This will completely remove this server configuration and its synced library from Lucent Cloud.\n\nAre you sure you want to proceed?")
                .setPositiveButton("Delete Server", (dialog, which) -> {
                    FirebaseFirestore.getInstance().collection("servers").document(serverId).delete()
                            .addOnSuccessListener(aVoid -> {
                                FirebaseSyncManager.getInstance(context).markServerClaimed(serverId, false);
                                Toast.makeText(context, "Server deleted from cloud.", Toast.LENGTH_SHORT).show();
                                onComplete.run();
                            })
                            .addOnFailureListener(e -> Toast.makeText(context, "Failed to delete: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
