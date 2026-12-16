package com.archos.mediacenter.video.sync;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.archos.filecorelibrary.samba.NetworkCredentialsDatabase;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.ShortcutDb;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LucentNotificationDialog {

    public interface OnNotificationActionCallback {
        void onActionCompleted();
    }

    public static void show(@NonNull Context context, @Nullable OnNotificationActionCallback callback) {
        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.LucentBottomSheetDialogTheme);
        View root = LayoutInflater.from(context).inflate(R.layout.dialog_lucent_auth, null);
        dialog.setContentView(root);

        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setNavigationBarColor(
                    isIncognito ? Color.parseColor("#181224")
                            : (isDark ? Color.parseColor("#16181E") : Color.WHITE));
        }
        dialog.setOnShowListener(d -> {
            android.widget.FrameLayout bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
            }
        });

        int dialogBg = isIncognito ? R.drawable.glass_bottom_sheet_bg_incognito :
                (isDark ? R.drawable.glass_bottom_sheet_bg : R.drawable.glass_bottom_sheet_bg_light);
        root.setBackgroundResource(dialogBg);

        int textPrimary = (isDark || isIncognito) ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isIncognito ? Color.parseColor("#A1A1AA") :
                (isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
        int cardBg = isIncognito ? R.drawable.bg_grouped_card_incognito :
                (isDark ? R.drawable.bg_grouped_card_dark : R.drawable.bg_grouped_card_light);

        LinearLayout rootContainer = (LinearLayout) root;
        rootContainer.removeAllViews();
        rootContainer.setPadding(48, 36, 48, 64);

        TextView title = new TextView(context);
        title.setText("🔔 Notifications");
        title.setTextColor(textPrimary);
        title.setTextSize(18.5f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, 0, 0, 4);
        rootContainer.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText("Pending server invitations and alerts");
        subtitle.setTextColor(textSecondary);
        subtitle.setTextSize(13f);
        subtitle.setPadding(0, 0, 0, 24);
        rootContainer.addView(subtitle);

        FirebaseUser user = FirebaseSyncManager.getInstance(context).getRealCurrentUser();
        if (user == null) {
            TextView emptyText = new TextView(context);
            emptyText.setText("Sign in to your Lucent Cloud account to view server invitations.");
            emptyText.setTextColor(textSecondary);
            emptyText.setTextSize(14f);
            emptyText.setPadding(0, 20, 0, 20);
            rootContainer.addView(emptyText);
            dialog.show();
            return;
        }

        ScrollView scroll = new ScrollView(context);
        LinearLayout itemsContainer = new LinearLayout(context);
        itemsContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(itemsContainer);
        rootContainer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (320 * context.getResources().getDisplayMetrics().density)));

        TextView loadingText = new TextView(context);
        loadingText.setText("Checking for invitations...");
        loadingText.setTextColor(textSecondary);
        loadingText.setTextSize(13.5f);
        loadingText.setPadding(0, 24, 0, 24);
        itemsContainer.addView(loadingText);

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        final String userEmail = user.getEmail() != null ? user.getEmail().toLowerCase().trim() : "";
        final Map<String, DocumentSnapshot> inviteMap = new java.util.LinkedHashMap<>();

        java.lang.Runnable renderCards = () -> {
            itemsContainer.removeAllViews();
            if (inviteMap.isEmpty()) {
                TextView emptyTv = new TextView(context);
                emptyTv.setText("No new notifications.\nYou're all caught up! ✨");
                emptyTv.setTextColor(textSecondary);
                emptyTv.setTextSize(14f);
                emptyTv.setGravity(Gravity.CENTER);
                emptyTv.setPadding(0, 40, 0, 40);
                itemsContainer.addView(emptyTv);
                return;
            }

            for (DocumentSnapshot doc : inviteMap.values()) {
                String inviteId = doc.getString("inviteId");
                String serverId = doc.getString("serverId");
                String serverName = doc.getString("serverName");
                String baseUri = doc.getString("baseUri");
                String fromName = doc.getString("fromName");
                String fromEmail = doc.getString("fromEmail");
                String streamerUser = doc.getString("streamerUsername");
                String encPass = doc.getString("encryptedStreamerPassword");

                LinearLayout card = new LinearLayout(context);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundResource(cardBg);
                card.setPadding(32, 28, 32, 28);
                LinearLayout.LayoutParams lpCard = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lpCard.setMargins(0, 0, 0, 18);
                card.setLayoutParams(lpCard);

                TextView srvTitle = new TextView(context);
                srvTitle.setText("🎬 Join " + (!TextUtils.isEmpty(serverName) ? serverName : "Media Server"));
                srvTitle.setTextColor(textPrimary);
                srvTitle.setTextSize(15.5f);
                srvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
                card.addView(srvTitle);

                TextView fromTv = new TextView(context);
                fromTv.setText("Invited by " + (!TextUtils.isEmpty(fromName) ? fromName : fromEmail));
                fromTv.setTextColor(textSecondary);
                fromTv.setTextSize(12.5f);
                fromTv.setPadding(0, 4, 0, 16);
                card.addView(fromTv);

                // Buttons row
                LinearLayout btnRow = new LinearLayout(context);
                btnRow.setOrientation(LinearLayout.HORIZONTAL);

                TextView btnAccept = new TextView(context);
                btnAccept.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
                btnAccept.setTextColor(Color.parseColor("#111318"));
                btnAccept.setText("✓ Accept");
                btnAccept.setGravity(Gravity.CENTER);
                btnAccept.setTypeface(null, android.graphics.Typeface.BOLD);
                btnAccept.setPadding(0, 20, 0, 20);

                TextView btnDecline = new TextView(context);
                btnDecline.setBackgroundResource((isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light);
                btnDecline.setTextColor(Color.parseColor("#EF4444"));
                btnDecline.setText("✕ Decline");
                btnDecline.setGravity(Gravity.CENTER);
                btnDecline.setTypeface(null, android.graphics.Typeface.BOLD);
                btnDecline.setPadding(0, 20, 0, 20);

                LinearLayout.LayoutParams lpAcc = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
                lpAcc.setMarginEnd(12);
                LinearLayout.LayoutParams lpDec = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);

                btnRow.addView(btnAccept, lpAcc);
                btnRow.addView(btnDecline, lpDec);
                card.addView(btnRow);

                btnAccept.setOnClickListener(v -> {
                    btnAccept.setEnabled(false);
                    btnAccept.setText("Connecting...");

                    String rawBase = baseUri;
                    String finalStreamUser = streamerUser;
                    String finalEncPass = encPass;

                    java.lang.Runnable[] runner = new java.lang.Runnable[1];
                    runner[0] = () -> {
                        String effectiveBase = rawBase != null && rawBase.endsWith("/") ? rawBase.substring(0, rawBase.length() - 1) : rawBase;
                        // 1. Save to local credentials_db
                        if (!TextUtils.isEmpty(effectiveBase) && !TextUtils.isEmpty(finalStreamUser)) {
                            String plainPass = !TextUtils.isEmpty(finalEncPass) ? CloudCredentialCipher.decrypt(finalEncPass) : "";
                            FirebaseSyncManager.saveStreamingCredentials(context, effectiveBase, finalStreamUser, plainPass);
                        }

                        // 2. Save shortcut and server mapping
                        if (!TextUtils.isEmpty(effectiveBase) && !TextUtils.isEmpty(serverId)) {
                            ShortcutDb sDb = ShortcutDb.STATIC;
                            try {
                                Uri parsed = Uri.parse(effectiveBase);
                                if (sDb.isShortcut(context, effectiveBase) < 0) {
                                    sDb.insertShortcut(context, parsed,
                                            !TextUtils.isEmpty(serverName) ? serverName : effectiveBase, effectiveBase);
                                }
                            } catch (Throwable ignored) {}
                            FirebaseSyncManager.getInstance(context).recordServerJoinedViaInvitation(serverId, effectiveBase);
                            FirebaseSyncManager.getInstance(context).setServerIdForShortcut(effectiveBase, serverId);
                            FirebaseSyncManager.getInstance(context).startServerSync(serverId, effectiveBase);
                        }

                        // 3. Mark invite accepted in Firestore
                        Map<String, Object> update = new HashMap<>();
                        update.put("status", "ACCEPTED");
                        update.put("acceptedAt", System.currentTimeMillis());

                        String targetInviteId = !TextUtils.isEmpty(inviteId) ? inviteId : doc.getId();
                        try {
                            db.collection("users").document(user.getUid())
                                    .collection("invitations").document(targetInviteId).update(update);
                        } catch (Throwable ignored) {}
                        try {
                            db.collection("invitations").document(targetInviteId).set(update, SetOptions.merge());
                        } catch (Throwable ignored) {}

                        if (!TextUtils.isEmpty(serverId)) {
                            try {
                                Map<String, Object> memUpdate = new HashMap<>();
                                memUpdate.put("memberUids", FieldValue.arrayUnion(user.getUid()));
                                if (user.getEmail() != null) {
                                    memUpdate.put("memberEmails", FieldValue.arrayUnion(user.getEmail().toLowerCase().trim()));
                                }
                                db.collection("servers").document(serverId).update(memUpdate);
                            } catch (Throwable ignored) {}

                            try {
                                Map<String, Object> uSrv = new HashMap<>();
                                uSrv.put("serverId", serverId);
                                uSrv.put("baseUri", effectiveBase);
                                uSrv.put("name", !TextUtils.isEmpty(serverName) ? serverName : effectiveBase);
                                uSrv.put("username", finalStreamUser != null ? finalStreamUser : "");
                                uSrv.put("encryptedPassword", finalEncPass != null ? finalEncPass : "");
                                uSrv.put("isMember", true);
                                uSrv.put("joinedAt", System.currentTimeMillis());
                                db.collection("users").document(user.getUid())
                                        .collection("servers").document(serverId).set(uSrv, SetOptions.merge());
                            } catch (Throwable ignored) {}
                        }

                        Toast.makeText(context, "Joined server successfully! Auto-sync started.", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        if (callback != null) callback.onActionCompleted();
                    };

                    if (!TextUtils.isEmpty(serverId)) {
                        db.collection("servers").document(serverId).get().addOnSuccessListener(srvDoc -> {
                            if (srvDoc != null && srvDoc.exists()) {
                                String cloudBase = srvDoc.getString("baseUri");
                                if (!TextUtils.isEmpty(cloudBase) && cloudBase.contains("/")) {
                                    // Adopt true canonical base URI from server
                                    runner[0] = () -> {
                                        String effectiveBase = cloudBase.endsWith("/") ? cloudBase.substring(0, cloudBase.length() - 1) : cloudBase;
                                        String u = srvDoc.getString("streamerUsername");
                                        if (TextUtils.isEmpty(u)) u = srvDoc.getString("username");
                                        String p = srvDoc.getString("encryptedStreamerPassword");
                                        if (TextUtils.isEmpty(p)) p = srvDoc.getString("encryptedPassword");
                                        if (TextUtils.isEmpty(u)) u = finalStreamUser;
                                        if (TextUtils.isEmpty(p)) p = finalEncPass;

                                        if (!TextUtils.isEmpty(effectiveBase) && !TextUtils.isEmpty(u)) {
                                            String plainPass = !TextUtils.isEmpty(p) ? CloudCredentialCipher.decrypt(p) : "";
                                            FirebaseSyncManager.saveStreamingCredentials(context, effectiveBase, u, plainPass);
                                        }

                                        if (!TextUtils.isEmpty(effectiveBase)) {
                                            ShortcutDb sDb = ShortcutDb.STATIC;
                                            try {
                                                Uri parsed = Uri.parse(effectiveBase);
                                                if (sDb.isShortcut(context, effectiveBase) < 0) {
                                                    sDb.insertShortcut(context, parsed,
                                                            !TextUtils.isEmpty(serverName) ? serverName : effectiveBase, effectiveBase);
                                                }
                                            } catch (Throwable ignored) {}
                                            FirebaseSyncManager.getInstance(context).recordServerJoinedViaInvitation(serverId, effectiveBase);
                                            FirebaseSyncManager.getInstance(context).setServerIdForShortcut(effectiveBase, serverId);
                                            FirebaseSyncManager.getInstance(context).startServerSync(serverId, effectiveBase);
                                        }

                                        Map<String, Object> update = new HashMap<>();
                                        update.put("status", "ACCEPTED");
                                        update.put("acceptedAt", System.currentTimeMillis());

                                        String targetInviteId = !TextUtils.isEmpty(inviteId) ? inviteId : doc.getId();
                                        try {
                                            db.collection("users").document(user.getUid())
                                                    .collection("invitations").document(targetInviteId).update(update);
                                        } catch (Throwable ignored) {}
                                        try {
                                            db.collection("invitations").document(targetInviteId).set(update, SetOptions.merge());
                                        } catch (Throwable ignored) {}

                                        try {
                                            Map<String, Object> memUpdate = new HashMap<>();
                                            memUpdate.put("memberUids", FieldValue.arrayUnion(user.getUid()));
                                            if (user.getEmail() != null) {
                                                memUpdate.put("memberEmails", FieldValue.arrayUnion(user.getEmail().toLowerCase().trim()));
                                            }
                                            db.collection("servers").document(serverId).update(memUpdate);
                                        } catch (Throwable ignored) {}

                                        try {
                                            Map<String, Object> uSrv = new HashMap<>();
                                            uSrv.put("serverId", serverId);
                                            uSrv.put("baseUri", effectiveBase);
                                            uSrv.put("name", !TextUtils.isEmpty(serverName) ? serverName : effectiveBase);
                                            uSrv.put("username", u != null ? u : "");
                                            uSrv.put("encryptedPassword", p != null ? p : "");
                                            uSrv.put("isMember", true);
                                            uSrv.put("joinedAt", System.currentTimeMillis());
                                            db.collection("users").document(user.getUid())
                                                    .collection("servers").document(serverId).set(uSrv, SetOptions.merge());
                                        } catch (Throwable ignored) {}

                                        Toast.makeText(context, "Joined server successfully! Auto-sync started.", Toast.LENGTH_SHORT).show();
                                        dialog.dismiss();
                                        if (callback != null) callback.onActionCompleted();
                                    };
                                }
                            }
                            runner[0].run();
                        }).addOnFailureListener(e -> runner[0].run());
                    } else {
                        runner[0].run();
                    }
                });

                btnDecline.setOnClickListener(v -> {
                    String targetInviteId = !TextUtils.isEmpty(inviteId) ? inviteId : doc.getId();
                    Map<String, Object> update = new HashMap<>();
                    update.put("status", "DECLINED");
                    try {
                        db.collection("users").document(user.getUid())
                                .collection("invitations").document(targetInviteId).update(update);
                    } catch (Throwable ignored) {}
                    try {
                        db.collection("invitations").document(targetInviteId).set(update, SetOptions.merge());
                    } catch (Throwable ignored) {}
                    Toast.makeText(context, "Invitation declined.", Toast.LENGTH_SHORT).show();
                    if (callback != null) callback.onActionCompleted();
                });

                itemsContainer.addView(card);
            }
        };

        ListenerRegistration reg1 = db.collection("invitations")
                .whereEqualTo("toEmail", userEmail)
                .whereEqualTo("status", "PENDING")
                .addSnapshotListener((snap, e) -> {
                    if (snap != null) {
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            inviteMap.put(d.getId(), d);
                        }
                    }
                    renderCards.run();
                });

        ListenerRegistration reg2 = db.collection("users")
                .document(user.getUid())
                .collection("invitations")
                .whereEqualTo("status", "PENDING")
                .addSnapshotListener((snap, e) -> {
                    if (snap != null) {
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            inviteMap.put(d.getId(), d);
                        }
                    }
                    renderCards.run();
                });

        dialog.setOnDismissListener(d -> {
            reg1.remove();
            reg2.remove();
        });
        dialog.show();
    }
}
