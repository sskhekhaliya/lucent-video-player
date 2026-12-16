package com.archos.mediacenter.video.sync;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.archos.mediacenter.video.R;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * LucentServerMembersDialog provides the Server Administrator with real-time
 * management of connected server members and pending invitations.
 *
 * Capabilities:
 * - View all active members streaming from this server
 * - Revoke member access instantly (removes streaming credentials & disconnects member)
 * - View pending invitations and cancel them
 */
public final class LucentServerMembersDialog {

    private LucentServerMembersDialog() {}

    public static void show(@NonNull Context context, @NonNull String serverId) {
        if (TextUtils.isEmpty(serverId)) {
            Toast.makeText(context, "No active server selected.", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(context, "Please sign in to Lucent Cloud first.", Toast.LENGTH_SHORT).show();
            return;
        }

        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.LucentBottomSheetDialogTheme);
        View root = android.view.LayoutInflater.from(context).inflate(R.layout.dialog_lucent_auth, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setNavigationBarColor(Color.parseColor("#16181E"));
        }
        dialog.setOnShowListener(d -> {
            android.widget.FrameLayout bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
            }
        });
        root.setBackgroundResource(R.drawable.glass_bottom_sheet_bg);

        LinearLayout rootContainer = (LinearLayout) root;
        rootContainer.removeAllViews();
        rootContainer.setPadding(40, 36, 40, 48);

        ScrollView scroll = new ScrollView(context);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(container);
        rootContainer.addView(scroll);

        // Header
        TextView title = new TextView(context);
        title.setText("👥 Server Members & Access");
        title.setTextColor(Color.parseColor("#F3F4F6"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        container.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText("Manage family & friends connected to this server. You can revoke access at any time.");
        subtitle.setTextColor(Color.parseColor("#9CA3AF"));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        subtitle.setPadding(0, 4, 0, 24);
        container.addView(subtitle);

        // Loading spinner
        ProgressBar progressBar = new ProgressBar(context);
        LinearLayout.LayoutParams lpProgress = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpProgress.gravity = Gravity.CENTER_HORIZONTAL;
        lpProgress.setMargins(0, 32, 0, 32);
        container.addView(progressBar, lpProgress);

        // Content Layouts
        LinearLayout membersContainer = new LinearLayout(context);
        membersContainer.setOrientation(LinearLayout.VERTICAL);
        container.addView(membersContainer);

        LinearLayout invitesContainer = new LinearLayout(context);
        invitesContainer.setOrientation(LinearLayout.VERTICAL);
        container.addView(invitesContainer);

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        // Fetch server details
        db.collection("servers").document(serverId).get().addOnSuccessListener(srvSnap -> {
            progressBar.setVisibility(View.GONE);
            if (srvSnap == null || !srvSnap.exists()) {
                TextView errTv = new TextView(context);
                errTv.setText("Server document not found.");
                errTv.setTextColor(Color.parseColor("#EF4444"));
                membersContainer.addView(errTv);
                return;
            }

            String adminUid = srvSnap.getString("adminUid");
            if (TextUtils.isEmpty(adminUid)) adminUid = srvSnap.getString("ownerUid");
            List<String> adminEmails = (List<String>) srvSnap.get("adminEmails");
            String ownerEmail = (adminEmails != null && !adminEmails.isEmpty()) ? adminEmails.get(0) : "Server Owner";

            List<String> memberUids = (List<String>) srvSnap.get("memberUids");
            List<String> memberEmails = (List<String>) srvSnap.get("memberEmails");

            // Section: Active Members
            TextView secActive = new TextView(context);
            secActive.setText("ACTIVE MEMBERS");
            secActive.setTextColor(Color.parseColor("#60A5FA"));
            secActive.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            secActive.setTypeface(null, android.graphics.Typeface.BOLD);
            secActive.setPadding(0, 8, 0, 12);
            membersContainer.addView(secActive);

            // Owner Card
            View ownerCard = createMemberRow(context, ownerEmail, "👑 Owner / Admin", false, null);
            membersContainer.addView(ownerCard);

            // Active Member Cards
            if (memberEmails != null && !memberEmails.isEmpty()) {
                for (int i = 0; i < memberEmails.size(); i++) {
                    final String mEmail = memberEmails.get(i);
                    final String mUid = (memberUids != null && i < memberUids.size()) ? memberUids.get(i) : null;
                    if (TextUtils.isEmpty(mEmail) || mEmail.equalsIgnoreCase(ownerEmail)) continue;

                    View memberCard = createMemberRow(context, mEmail, "👥 Member", true, () -> {
                        new AlertDialog.Builder(context)
                                .setTitle("Revoke Member Access?")
                                .setMessage("Are you sure you want to revoke access for " + mEmail + "? They will immediately be disconnected and unable to stream.")
                                .setPositiveButton("Revoke Access", (d, which) -> {
                                    revokeMemberFromServer(db, serverId, mEmail, mUid);
                                    Toast.makeText(context, "Access revoked for " + mEmail, Toast.LENGTH_SHORT).show();
                                    dialog.dismiss();
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    });
                    membersContainer.addView(memberCard);
                }
            } else if (memberUids != null && !memberUids.isEmpty()) {
                for (String mUid : memberUids) {
                    if (mUid.equals(adminUid)) continue;
                    View memberCard = createMemberRow(context, "UID: " + mUid.substring(0, Math.min(10, mUid.length())) + "...", "👥 Member", true, () -> {
                        revokeMemberFromServer(db, serverId, null, mUid);
                        Toast.makeText(context, "Access revoked for member.", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    });
                    membersContainer.addView(memberCard);
                }
            } else {
                TextView emptyMembers = new TextView(context);
                emptyMembers.setText("No family members connected yet. Tap 'Invite' to share this server.");
                emptyMembers.setTextColor(Color.parseColor("#6B7280"));
                emptyMembers.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                emptyMembers.setPadding(0, 8, 0, 16);
                membersContainer.addView(emptyMembers);
            }

            // Section: Pending Invitations
            db.collection("invitations")
                    .whereEqualTo("serverId", serverId)
                    .whereEqualTo("status", "PENDING")
                    .get()
                    .addOnSuccessListener(pendingSnaps -> {
                        if (pendingSnaps != null && !pendingSnaps.isEmpty()) {
                            TextView secPending = new TextView(context);
                            secPending.setText("PENDING INVITATIONS");
                            secPending.setTextColor(Color.parseColor("#F59E0B"));
                            secPending.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                            secPending.setTypeface(null, android.graphics.Typeface.BOLD);
                            secPending.setPadding(0, 24, 0, 12);
                            invitesContainer.addView(secPending);

                            for (DocumentSnapshot inv : pendingSnaps.getDocuments()) {
                                String toEmail = inv.getString("toEmail");
                                View invRow = createMemberRow(context, toEmail != null ? toEmail : "Pending invite", "⏳ Awaiting Acceptance", true, () -> {
                                    inv.getReference().update("status", "CANCELLED")
                                            .addOnSuccessListener(v -> {
                                                Toast.makeText(context, "Invitation cancelled.", Toast.LENGTH_SHORT).show();
                                                dialog.dismiss();
                                            });
                                });
                                invitesContainer.addView(invRow);
                            }
                        }
                    });

        }).addOnFailureListener(e -> {
            progressBar.setVisibility(View.GONE);
            Toast.makeText(context, "Error loading members: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });

        dialog.show();
    }

    private static void revokeMemberFromServer(@NonNull FirebaseFirestore db, @NonNull String serverId,
                                               @androidx.annotation.Nullable String rawEmail,
                                               @androidx.annotation.Nullable String hintedUid) {
        final String normEmail = rawEmail != null ? rawEmail.toLowerCase().trim() : null;
        final java.util.Set<String> uidsToRemove = new java.util.HashSet<>();
        if (!TextUtils.isEmpty(hintedUid)) {
            uidsToRemove.add(hintedUid);
        }

        // 1. Remove email/uid immediately from /servers/{serverId}
        Map<String, Object> updates = new HashMap<>();
        if (!TextUtils.isEmpty(rawEmail)) {
            updates.put("memberEmails", FieldValue.arrayRemove(rawEmail, normEmail));
        }
        if (!TextUtils.isEmpty(hintedUid)) {
            updates.put("memberUids", FieldValue.arrayRemove(hintedUid));
        }
        if (!updates.isEmpty()) {
            db.collection("servers").document(serverId).update(updates);
        }

        // 2. Delete direct UID docs if hinted
        if (!TextUtils.isEmpty(hintedUid)) {
            db.collection("servers").document(serverId).collection("members").document(hintedUid).delete();
            db.collection("users").document(hintedUid).collection("servers").document(serverId).delete();
        }

        // 3. Find & delete all /servers/{serverId}/members docs by email (and collect true UIDs)
        if (!TextUtils.isEmpty(normEmail)) {
            db.collection("servers").document(serverId)
                    .collection("members")
                    .whereEqualTo("email", normEmail)
                    .get()
                    .addOnSuccessListener(memSnaps -> {
                        if (memSnaps != null) {
                            for (DocumentSnapshot mDoc : memSnaps.getDocuments()) {
                                String docId = mDoc.getId();
                                String fieldUid = mDoc.getString("uid");
                                if (!TextUtils.isEmpty(docId)) uidsToRemove.add(docId);
                                if (!TextUtils.isEmpty(fieldUid)) uidsToRemove.add(fieldUid);
                                mDoc.getReference().delete();
                            }
                            for (String u : uidsToRemove) {
                                db.collection("servers").document(serverId).update("memberUids", FieldValue.arrayRemove(u));
                                db.collection("users").document(u).collection("servers").document(serverId).delete();
                            }
                        }
                    });

            // 4. Delete all invitations for this server + email (and any UIDs referenced on them)
            db.collection("invitations")
                    .whereEqualTo("serverId", serverId)
                    .whereEqualTo("toEmail", normEmail)
                    .get()
                    .addOnSuccessListener(invSnaps -> {
                        if (invSnaps != null) {
                            for (DocumentSnapshot invDoc : invSnaps.getDocuments()) {
                                String accUid = invDoc.getString("acceptedByUid");
                                String toUid = invDoc.getString("toUid");
                                if (!TextUtils.isEmpty(accUid)) {
                                    db.collection("servers").document(serverId).update("memberUids", FieldValue.arrayRemove(accUid));
                                    db.collection("servers").document(serverId).collection("members").document(accUid).delete();
                                    db.collection("users").document(accUid).collection("servers").document(serverId).delete();
                                }
                                if (!TextUtils.isEmpty(toUid)) {
                                    db.collection("servers").document(serverId).update("memberUids", FieldValue.arrayRemove(toUid));
                                    db.collection("servers").document(serverId).collection("members").document(toUid).delete();
                                    db.collection("users").document(toUid).collection("servers").document(serverId).delete();
                                }
                                invDoc.getReference().delete();
                            }
                        }
                    });
        }
    }

    private static View createMemberRow(@NonNull Context context, @NonNull String email,
                                         @NonNull String role, boolean canRevoke,
                                         @androidx.annotation.Nullable Runnable onRevoke) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(28, 20, 28, 20);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1B1F2A"));
        bg.setCornerRadius(14f);
        row.setBackground(bg);

        LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpRow.setMargins(0, 0, 0, 12);
        row.setLayoutParams(lpRow);

        // Avatar icon
        TextView avatar = new TextView(context);
        String letter = !TextUtils.isEmpty(email) ? email.substring(0, 1).toUpperCase() : "?";
        avatar.setText(letter);
        avatar.setTextColor(Color.parseColor("#F3F4F6"));
        avatar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        avatar.setTypeface(null, android.graphics.Typeface.BOLD);
        avatar.setGravity(Gravity.CENTER);

        GradientDrawable avatarBg = new GradientDrawable();
        avatarBg.setShape(GradientDrawable.OVAL);
        avatarBg.setColor(canRevoke ? Color.parseColor("#2563EB") : Color.parseColor("#10B981"));
        avatar.setBackground(avatarBg);

        int avatarSize = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 36f, context.getResources().getDisplayMetrics());
        row.addView(avatar, new LinearLayout.LayoutParams(avatarSize, avatarSize));

        // Details
        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(24, 0, 16, 0);

        TextView emailTv = new TextView(context);
        emailTv.setText(email);
        emailTv.setTextColor(Color.parseColor("#F3F4F6"));
        emailTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        emailTv.setTypeface(null, android.graphics.Typeface.BOLD);
        emailTv.setSingleLine(true);
        emailTv.setEllipsize(TextUtils.TruncateAt.END);
        details.addView(emailTv);

        TextView roleTv = new TextView(context);
        roleTv.setText(role);
        roleTv.setTextColor(canRevoke ? Color.parseColor("#9CA3AF") : Color.parseColor("#34D399"));
        roleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        roleTv.setPadding(0, 2, 0, 0);
        details.addView(roleTv);

        LinearLayout.LayoutParams lpDetails = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        row.addView(details, lpDetails);

        // Action button
        if (canRevoke && onRevoke != null) {
            TextView btnRevoke = new TextView(context);
            btnRevoke.setText("✕ Revoke");
            btnRevoke.setTextColor(Color.parseColor("#EF4444"));
            btnRevoke.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            btnRevoke.setTypeface(null, android.graphics.Typeface.BOLD);
            btnRevoke.setPadding(20, 12, 20, 12);

            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setColor(Color.parseColor("#2C1D24"));
            btnBg.setCornerRadius(10f);
            btnBg.setStroke(2, Color.parseColor("#7F1D1D"));
            btnRevoke.setBackground(btnBg);

            btnRevoke.setOnClickListener(v -> onRevoke.run());
            row.addView(btnRevoke);
        }

        return row;
    }
}
