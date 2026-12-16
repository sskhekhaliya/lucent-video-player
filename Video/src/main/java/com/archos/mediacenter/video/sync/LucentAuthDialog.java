package com.archos.mediacenter.video.sync;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.environment.NetworkState;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.OAuthProvider;
import com.google.firebase.FirebaseNetworkException;

public class LucentAuthDialog {

    public interface OnAuthChangedListener {
        void onAuthChanged(@Nullable FirebaseUser user);
    }

    private static boolean sIsSignUpMode = false;
    private static boolean sPasswordVisible = false;

    public static void show(@NonNull Context context, @Nullable OnAuthChangedListener listener) {
        if (!(context instanceof Activity) && context.getApplicationContext() == null) {
            return;
        }

        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.LucentBottomSheetDialogTheme);
        View root = LayoutInflater.from(context).inflate(R.layout.dialog_lucent_auth, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.setOnShowListener(d -> {
            FrameLayout bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
            }
        });

        FirebaseAuth auth = FirebaseAuth.getInstance();
        FirebaseUser currentUser = FirebaseSyncManager.getInstance(context).getRealCurrentUser();

        // Containers
        LinearLayout loggedInContainer = root.findViewById(R.id.auth_logged_in_container);
        LinearLayout loggedOutContainer = root.findViewById(R.id.auth_logged_out_container);

        // Logged In Views
        TextView userAvatar = root.findViewById(R.id.auth_user_avatar);
        TextView userName = root.findViewById(R.id.auth_user_name);
        TextView userUid = root.findViewById(R.id.auth_user_uid);
        FrameLayout btnSyncNow = root.findViewById(R.id.auth_btn_sync_now);
        FrameLayout btnSignOut = root.findViewById(R.id.auth_btn_sign_out);

        // Logged Out Views
        TextView tabSignIn = root.findViewById(R.id.auth_tab_sign_in);
        TextView tabSignUp = root.findViewById(R.id.auth_tab_sign_up);
        LinearLayout btnGoogle = root.findViewById(R.id.auth_btn_google);
        EditText inputEmail = root.findViewById(R.id.auth_input_email);
        EditText inputPassword = root.findViewById(R.id.auth_input_password);
        EditText inputConfirmPassword = root.findViewById(R.id.auth_input_confirm_password);
        ImageView togglePassword = root.findViewById(R.id.auth_toggle_password);
        TextView btnForgotPassword = root.findViewById(R.id.auth_btn_forgot_password);
        TextView errorText = root.findViewById(R.id.auth_error_text);
        FrameLayout btnSubmit = root.findViewById(R.id.auth_btn_submit);
        TextView btnSubmitText = root.findViewById(R.id.auth_btn_submit_text);
        ProgressBar btnSubmitProgress = root.findViewById(R.id.auth_btn_submit_progress);

        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int dialogBg = isIncognito ? R.drawable.glass_bottom_sheet_bg_incognito :
                (isDark ? R.drawable.glass_bottom_sheet_bg : R.drawable.glass_bottom_sheet_bg_light);
        root.setBackgroundResource(dialogBg);

        int textPrimary = (isDark || isIncognito) ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isIncognito ? Color.parseColor("#A1A1AA") :
                (isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070"));
        int editBg = (isDark || isIncognito) ? R.drawable.glass_edittext_bg_dark : R.drawable.glass_edittext_bg_light;
        int editHintColor = (isDark || isIncognito) ? Color.parseColor("#60FFFFFF") : Color.parseColor("#70111318");

        TextView authTitle = root.findViewById(R.id.auth_title);
        TextView authSubtitle = root.findViewById(R.id.auth_subtitle);
        if (authTitle != null) authTitle.setTextColor(textPrimary);
        if (authSubtitle != null) authSubtitle.setTextColor(textSecondary);

        // Inputs
        inputEmail.setBackgroundResource(editBg);
        inputEmail.setTextColor(textPrimary);
        inputEmail.setHintTextColor(editHintColor);

        inputPassword.setBackgroundResource(editBg);
        inputPassword.setTextColor(textPrimary);
        inputPassword.setHintTextColor(editHintColor);

        inputConfirmPassword.setBackgroundResource(editBg);
        inputConfirmPassword.setTextColor(textPrimary);
        inputConfirmPassword.setHintTextColor(editHintColor);

        if (togglePassword != null) togglePassword.setColorFilter(textSecondary);

        if (!isDark && !isIncognito) {
            btnGoogle.setBackgroundResource(R.drawable.search_chip_active_light);
            TextView googleText = root.findViewById(R.id.auth_btn_google_text);
            if (googleText != null) googleText.setTextColor(textPrimary);
        }

        userName.setTextColor(textPrimary);
        userUid.setTextColor(textSecondary);

        Runnable refreshUI = () -> {
            FirebaseUser user = FirebaseSyncManager.getInstance(context).getRealCurrentUser();
            if (user != null) {
                loggedOutContainer.setVisibility(View.GONE);
                loggedInContainer.setVisibility(View.VISIBLE);

                String displayName = user.getDisplayName();
                String email = user.getEmail();
                String nameToShow = !TextUtils.isEmpty(displayName) ? displayName : (email != null ? email : "User");
                userName.setText(nameToShow);

                String initial = nameToShow.substring(0, 1).toUpperCase();
                userAvatar.setText(initial);
                userUid.setText("UID: " + user.getUid());

            } else {
                loggedInContainer.setVisibility(View.GONE);
                loggedOutContainer.setVisibility(View.VISIBLE);

                if (sIsSignUpMode) {
                    tabSignUp.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
                    tabSignUp.setTextColor(Color.parseColor("#111318"));
                    tabSignIn.setBackground(null);
                    tabSignIn.setTextColor(textSecondary);

                    inputConfirmPassword.setVisibility(View.VISIBLE);
                    btnForgotPassword.setVisibility(View.GONE);
                    btnSubmitText.setText("Create Account");
                } else {
                    tabSignIn.setBackgroundResource(R.drawable.lucent_auth_btn_primary);
                    tabSignIn.setTextColor(Color.parseColor("#111318"));
                    tabSignUp.setBackground(null);
                    tabSignUp.setTextColor(textSecondary);

                    inputConfirmPassword.setVisibility(View.GONE);
                    btnForgotPassword.setVisibility(View.VISIBLE);
                    btnSubmitText.setText("Sign In");
                }
            }
        };

        refreshUI.run();

        // Tab Switching
        tabSignIn.setOnClickListener(v -> {
            sIsSignUpMode = false;
            errorText.setVisibility(View.GONE);
            refreshUI.run();
        });

        tabSignUp.setOnClickListener(v -> {
            sIsSignUpMode = true;
            errorText.setVisibility(View.GONE);
            refreshUI.run();
        });

        // Password Show/Hide Toggle
        togglePassword.setOnClickListener(v -> {
            sPasswordVisible = !sPasswordVisible;
            if (sPasswordVisible) {
                inputPassword.setInputType(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            } else {
                inputPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
            inputPassword.setSelection(inputPassword.getText().length());
        });

        // Google Sign-In (Native In-App One Tap & GoogleSignInClient)
        btnGoogle.setOnClickListener(v -> {
            if (!NetworkState.isNetworkConnected(context)) {
                errorText.setText("No internet connection. Please check your network and try again.");
                errorText.setVisibility(View.VISIBLE);
                return;
            }
            errorText.setVisibility(View.GONE);
            btnSubmitProgress.setVisibility(View.VISIBLE);

            LucentGoogleAuthActivity.start(context, new LucentGoogleAuthActivity.GoogleAuthCallback() {
                @Override
                public void onSuccess(@NonNull FirebaseUser user) {
                    btnSubmitProgress.setVisibility(View.GONE);
                    Toast.makeText(context, "Signed in with Google successfully!", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    if (listener != null) listener.onAuthChanged(user);

                    try {
                        com.archos.mediacenter.video.profile.LucentProfilePickerActivity.start(context, false);
                    } catch (Exception ignored) {}
                }

                @Override
                public void onFailure(@NonNull String errorMessage) {
                    btnSubmitProgress.setVisibility(View.GONE);
                    errorText.setText(errorMessage);
                    errorText.setVisibility(View.VISIBLE);
                }

                @Override
                public void onCancelled() {
                    btnSubmitProgress.setVisibility(View.GONE);
                }
            });
        });

        // Email / Password Submit
        btnSubmit.setOnClickListener(v -> {
            String email = inputEmail.getText() != null ? inputEmail.getText().toString().trim() : "";
            String pass = inputPassword.getText() != null ? inputPassword.getText().toString().trim() : "";
            String confirmPass = inputConfirmPassword.getText() != null ? inputConfirmPassword.getText().toString().trim() : "";

            if (!NetworkState.isNetworkConnected(context)) {
                errorText.setText("No internet connection. Please check your network and try again.");
                errorText.setVisibility(View.VISIBLE);
                return;
            }

            if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                errorText.setText("Please enter a valid email address");
                errorText.setVisibility(View.VISIBLE);
                return;
            }

            if (TextUtils.isEmpty(pass) || pass.length() < 6) {
                errorText.setText("Password must be at least 6 characters");
                errorText.setVisibility(View.VISIBLE);
                return;
            }

            if (sIsSignUpMode && !pass.equals(confirmPass)) {
                errorText.setText("Passwords do not match");
                errorText.setVisibility(View.VISIBLE);
                return;
            }

            errorText.setVisibility(View.GONE);
            btnSubmitText.setVisibility(View.INVISIBLE);
            btnSubmitProgress.setVisibility(View.VISIBLE);
            btnSubmit.setEnabled(false);

            if (sIsSignUpMode) {
                // Sign Up
                auth.createUserWithEmailAndPassword(email, pass)
                        .addOnSuccessListener(authResult -> {
                            btnSubmitProgress.setVisibility(View.GONE);
                            btnSubmitText.setVisibility(View.VISIBLE);
                            btnSubmit.setEnabled(true);
                            FirebaseUser user = auth.getCurrentUser();
                            if (user != null) {
                                FirebaseSyncManager.getInstance(context).saveUserProfile(user, "password");
                            }
                            Toast.makeText(context, "Account created successfully!", Toast.LENGTH_SHORT).show();
                            FirebaseSyncManager.getInstance(context).syncAllConfiguredServers();
                            dialog.dismiss();
                            if (listener != null) listener.onAuthChanged(auth.getCurrentUser());
                            try {
                                com.archos.mediacenter.video.profile.LucentProfilePickerActivity.start(context, false);
                            } catch (Exception ignored) {}
                        })
                        .addOnFailureListener(e -> {
                            btnSubmitProgress.setVisibility(View.GONE);
                            btnSubmitText.setVisibility(View.VISIBLE);
                            btnSubmit.setEnabled(true);
                            errorText.setText(getFriendlyErrorMessage(context, e));
                            errorText.setVisibility(View.VISIBLE);
                        });
            } else {
                // Sign In
                auth.signInWithEmailAndPassword(email, pass)
                        .addOnSuccessListener(authResult -> {
                            btnSubmitProgress.setVisibility(View.GONE);
                            btnSubmitText.setVisibility(View.VISIBLE);
                            btnSubmit.setEnabled(true);
                            FirebaseUser user = auth.getCurrentUser();
                            if (user != null) {
                                FirebaseSyncManager.getInstance(context).saveUserProfile(user, "password");
                            }
                            Toast.makeText(context, "Signed in successfully!", Toast.LENGTH_SHORT).show();
                            FirebaseSyncManager.getInstance(context).syncAllConfiguredServers();
                            dialog.dismiss();
                            if (listener != null) listener.onAuthChanged(auth.getCurrentUser());
                            try {
                                com.archos.mediacenter.video.profile.LucentProfilePickerActivity.start(context, false);
                            } catch (Exception ignored) {}
                        })
                        .addOnFailureListener(e -> {
                            btnSubmitProgress.setVisibility(View.GONE);
                            btnSubmitText.setVisibility(View.VISIBLE);
                            btnSubmit.setEnabled(true);
                            errorText.setText(getFriendlyErrorMessage(context, e));
                            errorText.setVisibility(View.VISIBLE);
                        });
            }
        });

        // Forgot Password
        btnForgotPassword.setOnClickListener(v -> {
            String email = inputEmail.getText() != null ? inputEmail.getText().toString().trim() : "";
            if (!NetworkState.isNetworkConnected(context)) {
                errorText.setText("No internet connection. Please check your network and try again.");
                errorText.setVisibility(View.VISIBLE);
                return;
            }
            if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                errorText.setText("Enter your email above and tap 'Forgot password?'");
                errorText.setVisibility(View.VISIBLE);
                return;
            }
            auth.sendPasswordResetEmail(email)
                    .addOnSuccessListener(aVoid -> Toast.makeText(context, "Password reset email sent to " + email, Toast.LENGTH_LONG).show())
                    .addOnFailureListener(e -> {
                        errorText.setText(getFriendlyErrorMessage(context, e));
                        errorText.setVisibility(View.VISIBLE);
                    });
        });

        // Sync Now
        btnSyncNow.setOnClickListener(v -> {
            Toast.makeText(context, "Syncing servers & libraries...", Toast.LENGTH_SHORT).show();
            FirebaseSyncManager.getInstance(context).syncAllConfiguredServers();
        });

        // Sign Out
        btnSignOut.setOnClickListener(v -> {
            FirebaseSyncManager.getInstance(context).wipeInvitedMemberServersOnSignOut();
            auth.signOut();
            FirebaseSyncManager.getInstance(context).ensureAuthForCatalogAsync();
            Toast.makeText(context, "Signed out of Lucent Cloud", Toast.LENGTH_SHORT).show();
            refreshUI.run();
            if (listener != null) listener.onAuthChanged(null);
        });

        dialog.show();
    }

    @NonNull
    static String getFriendlyErrorMessage(@NonNull Context context, @Nullable Exception e) {
        if (e == null) {
            return "An unknown error occurred. Please try again.";
        }
        android.util.Log.e("LucentAuth", "Authentication error: ", e);

        if (!NetworkState.isNetworkConnected(context) || e instanceof FirebaseNetworkException) {
            return "No internet connection. Please check your network and try again.";
        }

        String message = e.getMessage() != null ? e.getMessage() : "";
        String lower = message.toLowerCase();

        if (lower.contains("unable to resolve host") || lower.contains("no address associated with hostname")
                || lower.contains("network error") || lower.contains("timeout") || lower.contains("connection abort")) {
            return "Unable to connect to authentication server. Please check your internet connection.";
        }

        if (e instanceof com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
                || lower.contains("invalid_login_credentials")
                || lower.contains("the password is invalid")
                || lower.contains("wrong_password")) {
            return "Invalid email or password. Please check your credentials.";
        }

        if (e instanceof com.google.firebase.auth.FirebaseAuthUserCollisionException
                || lower.contains("email_already_in_use")
                || lower.contains("the email address is already in use")) {
            return "An account with this email address already exists.";
        }

        if (e instanceof com.google.firebase.auth.FirebaseAuthInvalidUserException
                || lower.contains("user_not_found")
                || lower.contains("user_disabled")
                || lower.contains("there is no user record")) {
            return "Account not found or has been disabled.";
        }

        if (e instanceof com.google.firebase.auth.FirebaseAuthWeakPasswordException
                || lower.contains("weak_password")) {
            return "Password is too weak. Please choose a stronger password (at least 6 characters).";
        }

        if (lower.contains("internal error")) {
            return "Unable to connect to authentication server. Please verify your internet connection or try email sign-in.";
        }

        if (lower.contains("blocked all requests") || lower.contains("too_many_requests")) {
            return "Too many attempts. Please try again later.";
        }

        return message.isEmpty() ? "Authentication failed. Please try again." : message;
    }
}
