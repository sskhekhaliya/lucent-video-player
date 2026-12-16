package com.archos.mediacenter.video.sync;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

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
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class LucentFamilyInviteDialog {

    public static void show(@NonNull Context context, @NonNull String serverId, @NonNull String baseUri) {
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
        int editBg = (isDark || isIncognito) ? R.drawable.glass_edittext_bg_dark : R.drawable.glass_edittext_bg_light;
        int editHint = (isDark || isIncognito) ? Color.parseColor("#60FFFFFF") : Color.parseColor("#70111318");
        int dividerColor = isIncognito ? Color.parseColor("#26A855F7") :
                (isDark ? Color.parseColor("#1AFFFFFF") : Color.parseColor("#14000000"));
        int secTitleColor = isIncognito ? Color.parseColor("#88A1A1AA") :
                (isDark ? Color.parseColor("#66FFFFFF") : Color.parseColor("#757B8A"));
        int btnSecondaryBg = (isDark || isIncognito) ? R.drawable.lucent_auth_btn_google : R.drawable.search_chip_active_light;

        LinearLayout rootContainer = (LinearLayout) root;
        rootContainer.removeAllViews();
        rootContainer.setPadding(48, 36, 48, 48);

        ScrollView scroll = new ScrollView(context);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        rootContainer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(context);
        title.setText("👥 Invite Member to Server");
        title.setTextColor(textPrimary);
        title.setTextSize(18f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, 0, 0, 4);
        content.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText("Enter user email to send an in-app invite. They can stream instantly upon accepting.");
        subtitle.setTextColor(textSecondary);
        subtitle.setTextSize(12.5f);
        subtitle.setPadding(0, 0, 0, 20);
        content.addView(subtitle);

        // Recipient Email Input
        EditText inputEmail = new EditText(context);
        inputEmail.setHint("User's Lucent Cloud Email");
        inputEmail.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        inputEmail.setHintTextColor(editHint);
        inputEmail.setTextColor(textPrimary);
        inputEmail.setBackgroundResource(editBg);
        inputEmail.setPadding(28, 24, 28, 24);
        inputEmail.setTextSize(13.5f);
        content.addView(inputEmail);

        // Look up local credentials automatically for invite metadata
        NetworkCredentialsDatabase.Credential preCredLocal = null;
        if (!TextUtils.isEmpty(baseUri)) {
            try {
                NetworkCredentialsDatabase.getInstance().loadCredentials(context);
                preCredLocal = NetworkCredentialsDatabase.getInstance().getCredential(baseUri);
            } catch (Throwable ignored) {}
        }
        final NetworkCredentialsDatabase.Credential preCred = preCredLocal;

        // Send Invite Button
        TextView btnSend = new TextView(context);
        btnSend.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
        btnSend.setTextColor(Color.parseColor("#111318"));
        btnSend.setText("🚀 Send Invitation");
        btnSend.setGravity(android.view.Gravity.CENTER);
        btnSend.setTypeface(null, android.graphics.Typeface.BOLD);
        btnSend.setPadding(0, 26, 0, 26);
        LinearLayout.LayoutParams lpSend = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpSend.setMargins(0, 16, 0, 24);
        content.addView(btnSend, lpSend);

        FirebaseUser currentUser = FirebaseSyncManager.getInstance(context).getRealCurrentUser();
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        btnSend.setOnClickListener(v -> {
            if (currentUser == null) {
                Toast.makeText(context, "Please sign in to Lucent Cloud first.", Toast.LENGTH_SHORT).show();
                return;
            }

            String targetEmail = inputEmail.getText() != null ? inputEmail.getText().toString().trim() : "";
            if (TextUtils.isEmpty(targetEmail) || !targetEmail.contains("@")) {
                Toast.makeText(context, "Please enter a valid recipient email address.", Toast.LENGTH_SHORT).show();
                return;
            }

            final String emailLower = targetEmail.toLowerCase().trim();
            if (currentUser.getEmail() != null && currentUser.getEmail().equalsIgnoreCase(emailLower)) {
                Toast.makeText(context, "You cannot invite your own email address.", Toast.LENGTH_SHORT).show();
                return;
            }

            btnSend.setEnabled(false);
            btnSend.setText("Sending Invitation...");

            // Check if user already has an account in Lucent Cloud
            db.collection("users")
                    .whereEqualTo("email", targetEmail)
                    .get()
                    .addOnCompleteListener(task -> {
                        String recipientUid = null;
                        if (task.isSuccessful() && task.getResult() != null && !task.getResult().isEmpty()) {
                            recipientUid = task.getResult().getDocuments().get(0).getId();
                        }

                        String streamUser = "";
                        String streamPass = "";
                        if (preCred != null && !"anonymous".equalsIgnoreCase(preCred.getUsername())) {
                            streamUser = preCred.getUsername();
                        }
                        if (preCred != null) {
                            streamPass = preCred.getPassword();
                        }
                        String encPass = !TextUtils.isEmpty(streamPass) ? CloudCredentialCipher.encrypt(streamPass) : "";

                        final String finalStreamUser = streamUser;
                        final String finalEncPass = encPass;

                        String inviteId = "inv_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);

                        String cleanInviteBase = (baseUri != null && baseUri.endsWith("/")) ? baseUri.substring(0, baseUri.length() - 1) : (baseUri != null ? baseUri : "");
                        Map<String, Object> invite = new HashMap<>();
                        invite.put("inviteId", inviteId);
                        invite.put("serverId", serverId);
                        invite.put("serverName", "Lucent Media Server");
                        invite.put("baseUri", cleanInviteBase);
                        invite.put("fromUid", currentUser.getUid());
                        invite.put("fromName", !TextUtils.isEmpty(currentUser.getDisplayName()) ? currentUser.getDisplayName() : "Admin");
                        invite.put("fromEmail", currentUser.getEmail() != null ? currentUser.getEmail().toLowerCase().trim() : "");
                        if (recipientUid != null) {
                            invite.put("toUid", recipientUid);
                        }
                        invite.put("toEmail", emailLower);
                        invite.put("streamerUsername", finalStreamUser);
                        invite.put("encryptedStreamerPassword", finalEncPass != null ? finalEncPass : "");
                        invite.put("status", "PENDING");
                        invite.put("createdAt", System.currentTimeMillis());

                        final String finalRecipientUid = recipientUid;

                        // Save to global invitations collection
                        db.collection("invitations").document(inviteId).set(invite)
                                .addOnSuccessListener(unused -> {
                                    // Also copy to recipient subcollection if recipientUid is already known
                                    if (finalRecipientUid != null) {
                                        try {
                                            db.collection("users").document(finalRecipientUid)
                                                    .collection("invitations").document(inviteId).set(invite);
                                        } catch (Throwable ignored) {}
                                    }

                                    // Ensure server record has baseUri and streaming credentials
                                    if (!TextUtils.isEmpty(serverId)) {
                                        try {
                                            Map<String, Object> srvUpdate = new HashMap<>();
                                            if (!TextUtils.isEmpty(cleanInviteBase)) {
                                                srvUpdate.put("baseUri", cleanInviteBase);
                                            }
                                            if (!TextUtils.isEmpty(finalStreamUser)) {
                                                srvUpdate.put("username", finalStreamUser);
                                            }
                                            if (!TextUtils.isEmpty(finalEncPass)) {
                                                srvUpdate.put("encryptedPassword", finalEncPass);
                                            }
                                            db.collection("servers").document(serverId).set(srvUpdate, SetOptions.merge());
                                        } catch (Throwable ignored) {}
                                    }

                                    Toast.makeText(context, "Invitation sent to " + targetEmail + "!", Toast.LENGTH_LONG).show();
                                    dialog.dismiss();
                                })
                                .addOnFailureListener(e -> {
                                    btnSend.setEnabled(true);
                                    btnSend.setText("🚀 Send Invitation");
                                    Toast.makeText(context, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                                });
                    });
        });

        // Divider
        View div = new View(context);
        div.setBackgroundColor(dividerColor);
        content.addView(div, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 2));

        // Server ID Box & Copy
        TextView srvHeader = new TextView(context);
        srvHeader.setText("OR SHARE SERVER CLOUD ID");
        srvHeader.setTextColor(secTitleColor);
        srvHeader.setTextSize(11f);
        srvHeader.setTypeface(null, android.graphics.Typeface.BOLD);
        srvHeader.setPadding(0, 24, 0, 10);
        content.addView(srvHeader);

        LinearLayout serverBox = new LinearLayout(context);
        serverBox.setOrientation(LinearLayout.VERTICAL);
        serverBox.setBackgroundResource(cardBg);
        serverBox.setPadding(28, 22, 28, 22);

        TextView srvIdView = new TextView(context);
        srvIdView.setText(serverId);
        srvIdView.setTextColor(textPrimary);
        srvIdView.setTextSize(14.5f);
        srvIdView.setTypeface(android.graphics.Typeface.MONOSPACE);
        serverBox.addView(srvIdView);
        content.addView(serverBox);

        TextView btnCopy = new TextView(context);
        btnCopy.setBackgroundResource(btnSecondaryBg);
        btnCopy.setTextColor(textPrimary);
        btnCopy.setText("📋 Copy Server ID");
        btnCopy.setGravity(android.view.Gravity.CENTER);
        btnCopy.setTypeface(null, android.graphics.Typeface.BOLD);
        btnCopy.setPadding(0, 22, 0, 22);
        LinearLayout.LayoutParams lpCopy = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpCopy.setMargins(0, 10, 0, 20);
        content.addView(btnCopy, lpCopy);

        btnCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Lucent Server ID", serverId));
                Toast.makeText(context, "Server ID copied to clipboard!", Toast.LENGTH_SHORT).show();
            }
        });

        // Join Section
        TextView joinLabel = new TextView(context);
        joinLabel.setText("JOIN ANOTHER SERVER");
        joinLabel.setTextColor(secTitleColor);
        joinLabel.setTextSize(11f);
        joinLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        joinLabel.setPadding(0, 10, 0, 10);
        content.addView(joinLabel);

        EditText inputJoin = new EditText(context);
        inputJoin.setHint("Paste Server ID (e.g. srv_3a8f...)");
        inputJoin.setHintTextColor(editHint);
        inputJoin.setTextColor(textPrimary);
        inputJoin.setBackgroundResource(editBg);
        inputJoin.setPadding(28, 24, 28, 24);
        inputJoin.setTextSize(13.5f);
        content.addView(inputJoin);

        TextView btnJoin = new TextView(context);
        btnJoin.setBackgroundResource(btnSecondaryBg);
        btnJoin.setTextColor(textPrimary);
        btnJoin.setText("Join & Sync Library");
        btnJoin.setGravity(android.view.Gravity.CENTER);
        btnJoin.setTypeface(null, android.graphics.Typeface.BOLD);
        btnJoin.setPadding(0, 24, 0, 24);
        LinearLayout.LayoutParams lpJoin = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpJoin.setMargins(0, 12, 0, 0);
        content.addView(btnJoin, lpJoin);

        btnJoin.setOnClickListener(v -> {
            String enteredId = inputJoin.getText() != null ? inputJoin.getText().toString().trim() : "";
            if (TextUtils.isEmpty(enteredId) || !enteredId.startsWith("srv_")) {
                Toast.makeText(context, "Please enter a valid Server ID starting with 'srv_'", Toast.LENGTH_SHORT).show();
                return;
            }

            btnJoin.setEnabled(false);
            btnJoin.setText("Joining server...");

            db.collection("servers").document(enteredId).get().addOnSuccessListener(srvDoc -> {
                if (srvDoc != null && srvDoc.exists()) {
                    String targetBaseUri = srvDoc.getString("baseUri");
                    if (TextUtils.isEmpty(targetBaseUri)) {
                        targetBaseUri = baseUri;
                    }
                    String srvUser = srvDoc.getString("streamerUsername");
                    if (TextUtils.isEmpty(srvUser)) srvUser = srvDoc.getString("username");
                    String srvEncPass = srvDoc.getString("encryptedStreamerPassword");
                    if (TextUtils.isEmpty(srvEncPass)) srvEncPass = srvDoc.getString("encryptedPassword");

                    if (!TextUtils.isEmpty(targetBaseUri)) {
                        if (!TextUtils.isEmpty(srvUser) && !TextUtils.isEmpty(srvEncPass)) {
                            String srvPlainPass = CloudCredentialCipher.decrypt(srvEncPass);
                            FirebaseSyncManager.saveStreamingCredentials(context, targetBaseUri, srvUser, srvPlainPass);
                        }
                        ShortcutDb sDb = ShortcutDb.STATIC;
                        try {
                            Uri parsed = Uri.parse(targetBaseUri);
                            if (sDb.isShortcut(context, targetBaseUri) < 0) {
                                sDb.insertShortcut(context, parsed, "Lucent Media Server", targetBaseUri);
                            }
                        } catch (Throwable ignored) {}
                        FirebaseSyncManager.getInstance(context).recordServerJoinedViaInvitation(enteredId, targetBaseUri);
                        FirebaseSyncManager.getInstance(context).setServerIdForShortcut(targetBaseUri, enteredId);
                        FirebaseSyncManager.getInstance(context).startServerSync(enteredId, targetBaseUri);
                    }

                    if (currentUser != null) {
                        try {
                            db.collection("servers").document(enteredId)
                                    .update("memberUids", FieldValue.arrayUnion(currentUser.getUid()));
                        } catch (Throwable ignored) {}
                    }

                    Toast.makeText(context, "Connected to server " + enteredId + "! Library is syncing...", Toast.LENGTH_LONG).show();
                    dialog.dismiss();
                } else {
                    btnJoin.setEnabled(true);
                    btnJoin.setText("Join & Sync Library");
                    Toast.makeText(context, "Server not found. Please verify Server ID.", Toast.LENGTH_SHORT).show();
                }
            }).addOnFailureListener(e -> {
                btnJoin.setEnabled(true);
                btnJoin.setText("Join & Sync Library");
                Toast.makeText(context, "Failed to connect: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
        });

        dialog.show();
    }
}
