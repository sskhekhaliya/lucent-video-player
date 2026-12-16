package com.archos.mediacenter.video.sync;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.archos.environment.NetworkState;
import com.archos.mediacenter.video.R;
import com.google.android.gms.auth.api.identity.BeginSignInRequest;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.auth.api.identity.SignInClient;
import com.google.android.gms.auth.api.identity.SignInCredential;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.CommonStatusCodes;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

/**
 * Transparent in-app activity that orchestrates native Google Sign-In.
 * Uses Google One Tap identity services with fallback to GoogleSignInClient.
 * Stays completely within the app — no browser or external redirects.
 */
public class LucentGoogleAuthActivity extends Activity {
    private static final String TAG = "LucentGoogleAuth";
    private static final int RC_ONE_TAP = 9001;
    private static final int RC_GOOGLE_SIGN_IN = 9002;

    public interface GoogleAuthCallback {
        void onSuccess(@NonNull FirebaseUser user);
        void onFailure(@NonNull String errorMessage);
        void onCancelled();
    }

    private static GoogleAuthCallback sCallback;

    private SignInClient mOneTapClient;
    private boolean mFlowInitiated = false;

    public static void start(@NonNull Context context, @NonNull GoogleAuthCallback callback) {
        sCallback = callback;
        Intent intent = new Intent(context, LucentGoogleAuthActivity.class);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);

        if (!NetworkState.isNetworkConnected(this)) {
            notifyFailure("No internet connection. Please check your network and try again.");
            finish();
            return;
        }

        if (savedInstanceState != null) {
            mFlowInitiated = savedInstanceState.getBoolean("flow_initiated", false);
        }

        if (!mFlowInitiated) {
            mFlowInitiated = true;
            startOneTapSignIn();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("flow_initiated", mFlowInitiated);
    }

    private void startOneTapSignIn() {
        String webClientId;
        try {
            webClientId = getString(R.string.default_web_client_id);
        } catch (Exception e) {
            webClientId = "589049175585-eue70qp3miabm9eefqde4ptmkefc78vu.apps.googleusercontent.com";
        }

        mOneTapClient = Identity.getSignInClient(this);

        BeginSignInRequest signInRequest = BeginSignInRequest.builder()
                .setPasswordRequestOptions(BeginSignInRequest.PasswordRequestOptions.builder()
                        .setSupported(false)
                        .build())
                .setGoogleIdTokenRequestOptions(BeginSignInRequest.GoogleIdTokenRequestOptions.builder()
                        .setSupported(true)
                        .setServerClientId(webClientId)
                        .setFilterByAuthorizedAccounts(false)
                        .build())
                .setAutoSelectEnabled(false)
                .build();

        final String finalWebClientId = webClientId;
        mOneTapClient.beginSignIn(signInRequest)
                .addOnSuccessListener(this, result -> {
                    try {
                        startIntentSenderForResult(
                                result.getPendingIntent().getIntentSender(),
                                RC_ONE_TAP,
                                null, 0, 0, 0, null);
                    } catch (IntentSender.SendIntentException e) {
                        Log.e(TAG, "Failed to start One Tap IntentSender", e);
                        launchFallbackGoogleSignIn(finalWebClientId);
                    }
                })
                .addOnFailureListener(this, e -> {
                    Log.d(TAG, "One Tap beginSignIn failed, falling back to GoogleSignInClient: " + e.getMessage());
                    launchFallbackGoogleSignIn(finalWebClientId);
                });
    }

    private void launchFallbackGoogleSignIn(String webClientId) {
        try {
            GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                    .requestIdToken(webClientId)
                    .requestEmail()
                    .build();
            GoogleSignInClient client = GoogleSignIn.getClient(this, gso);
            // Sign out first to ensure account picker dialog always displays
            client.signOut().addOnCompleteListener(this, task -> {
                try {
                    startActivityForResult(client.getSignInIntent(), RC_GOOGLE_SIGN_IN);
                } catch (Exception ex) {
                    Log.e(TAG, "Failed to start GoogleSignInClient intent", ex);
                    notifyFailure("Google Sign-In unavailable: " + ex.getMessage());
                    finish();
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error initializing GoogleSignInClient", e);
            notifyFailure("Google Sign-In unavailable: " + e.getMessage());
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == RC_ONE_TAP) {
            if (resultCode == RESULT_CANCELED) {
                Log.d(TAG, "One Tap prompt was cancelled/dismissed by user.");
                notifyCancelled();
                finish();
                return;
            }

            try {
                if (mOneTapClient == null) {
                    mOneTapClient = Identity.getSignInClient(this);
                }
                SignInCredential credential = mOneTapClient.getSignInCredentialFromIntent(data);
                String idToken = credential.getGoogleIdToken();
                if (!TextUtils.isEmpty(idToken)) {
                    firebaseAuthWithGoogle(idToken);
                } else {
                    notifyFailure("No Google ID token received from One Tap.");
                    finish();
                }
            } catch (ApiException e) {
                Log.w(TAG, "One Tap credential extraction failed: statusCode=" + e.getStatusCode() + ", message=" + e.getMessage());
                if (e.getStatusCode() == CommonStatusCodes.CANCELED) {
                    notifyCancelled();
                    finish();
                } else {
                    // Try fallback
                    String webClientId;
                    try {
                        webClientId = getString(R.string.default_web_client_id);
                    } catch (Exception ex) {
                        webClientId = "589049175585-eue70qp3miabm9eefqde4ptmkefc78vu.apps.googleusercontent.com";
                    }
                    launchFallbackGoogleSignIn(webClientId);
                }
            }
        } else if (requestCode == RC_GOOGLE_SIGN_IN) {
            if (resultCode == RESULT_CANCELED) {
                Log.d(TAG, "Google Sign-In dialog was cancelled by user.");
                notifyCancelled();
                finish();
                return;
            }

            Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
            try {
                GoogleSignInAccount account = task.getResult(ApiException.class);
                String idToken = account != null ? account.getIdToken() : null;
                if (!TextUtils.isEmpty(idToken)) {
                    firebaseAuthWithGoogle(idToken);
                } else {
                    notifyFailure("No Google ID token received.");
                    finish();
                }
            } catch (ApiException e) {
                Log.w(TAG, "GoogleSignIn result failed: statusCode=" + e.getStatusCode() + ", message=" + e.getMessage());
                if (e.getStatusCode() == CommonStatusCodes.CANCELED) {
                    notifyCancelled();
                } else {
                    notifyFailure("Google Sign-In failed (" + e.getStatusCode() + "): " + e.getMessage());
                }
                finish();
            }
        }
    }

    private void firebaseAuthWithGoogle(String idToken) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        FirebaseAuth auth = FirebaseAuth.getInstance();
        auth.signInWithCredential(credential)
                .addOnSuccessListener(this, authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        com.archos.mediacenter.video.profile.LucentProfileManager.getInstance(this)
                                .applyGoogleFirstNameIfDefault(user);
                        FirebaseSyncManager.getInstance(this).saveUserProfile(user, "google");
                    }
                    FirebaseSyncManager.getInstance(this).syncAllConfiguredServers();
                    notifySuccess(user);
                    finish();
                })
                .addOnFailureListener(this, e -> {
                    Log.e(TAG, "Firebase signInWithCredential failed", e);
                    notifyFailure(LucentAuthDialog.getFriendlyErrorMessage(this, e));
                    finish();
                });
    }

    private void notifySuccess(@Nullable FirebaseUser user) {
        if (sCallback != null && user != null) {
            sCallback.onSuccess(user);
        }
    }

    private void notifyFailure(@NonNull String error) {
        if (sCallback != null) {
            sCallback.onFailure(error);
        }
    }

    private void notifyCancelled() {
        if (sCallback != null) {
            sCallback.onCancelled();
        }
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        sCallback = null;
    }
}
