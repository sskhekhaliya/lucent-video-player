// Copyright 2026 Lucent
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.archos.mediacenter.video.browser;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.preference.PreferenceManager;

import com.archos.filecorelibrary.FileUtils;
import com.archos.filecorelibrary.MetaFile2Factory;
import com.archos.filecorelibrary.samba.NetworkCredentialsDatabase;
import com.archos.filecorelibrary.samba.NetworkCredentialsDatabase.Credential;
import com.archos.mediacenter.filecoreextension.UriUtils;
import com.archos.mediacenter.utils.ShortcutDbAdapter;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.player.PrivateMode;
import com.archos.mediacenter.video.browser.filebrowsing.network.SmbBrowser.SmbRootFragment;
import com.archos.mediacenter.video.browser.filebrowsing.network.UpnpBrowser.UpnpRootFragment;
import com.archos.mediacenter.video.utils.FolderPicker;
import com.archos.mediacenter.video.utils.MiscUtils;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediaprovider.NetworkScanner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

public class LucentAddSourceFragment extends Fragment {

    private static final Logger log = LoggerFactory.getLogger(LucentAddSourceFragment.class);

    // Views - Protocol List
    private FrameLayout mRootView;
    private View mLayoutProtocolList;
    private View mProtoTopBar;
    private ImageView mBtnBackProtocols;
    private TextView mTxtHeaderTitle;

    // Views - Server Details Form
    private View mLayoutServerDetails;
    private View mDetailsTopBar;
    private ImageView mBtnBackDetails;
    private TextView mTxtDetailsHeaderTitle;
    private TextView mBtnDetailsSaveTop;
    private EditText mFormEditAddress;
    private EditText mFormEditPort;
    private EditText mFormEditPath;
    private EditText mFormEditUser;
    private EditText mFormEditPass;
    private EditText mFormEditAlias;
    private ImageView mBtnFormToggleEye;
    private Button mBtnDetailsSubmit;

    // Incognito Storage Policy Views
    private View mCardIncognitoPolicy;
    private RadioButton mRadioPolicyEphemeral;
    private RadioButton mRadioPolicyVault;

    private int mCurrentProtocolType = 6; // 6 = WebDAV default
    private boolean mIsPasswordVisible = false;

    // Local folder picker launcher
    private final ActivityResultLauncher<Intent> mFolderPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    String selectedFolder = result.getData().getStringExtra(FolderPicker.EXTRA_SELECTED_FOLDER);
                    if (selectedFolder != null && !selectedFolder.isEmpty()) {
                        File f = new File(selectedFolder);
                        if (f.exists() && f.isDirectory()) {
                            String name = f.getName();
                            if (name == null || name.isEmpty()) name = f.getPath();
                            ShortcutDbAdapter.Shortcut shortcut = new ShortcutDbAdapter.Shortcut(name, f.getPath());
                            ShortcutDbAdapter.VIDEO.addShortcut(requireContext(), shortcut);
                            NetworkScanner.scanVideos(requireContext(), Uri.fromFile(f));
                            Toast.makeText(requireContext(), "Added: " + name, Toast.LENGTH_SHORT).show();
                            getParentFragmentManager().popBackStack();
                        }
                    }
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.lucent_add_source_fragment, container, false);
        bindViews(view);
        setupListeners();
        applyTheme(view);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).resetNavDockBackdrop();
        }
        setupInsets(view);
        view.post(() -> setupInsets(view));
    }

    private int getEffectiveStatusBarHeight() {
        int statusBarHeight = 0;
        if (getActivity() != null && getActivity().getWindow() != null) {
            View decorView = getActivity().getWindow().getDecorView();
            WindowInsetsCompat rootInsets = ViewCompat.getRootWindowInsets(decorView);
            if (rootInsets != null) {
                statusBarHeight = rootInsets.getInsets(
                        WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()).top;
            }
        }
        if (statusBarHeight <= 0 && getView() != null) {
            WindowInsetsCompat rootInsets = ViewCompat.getRootWindowInsets(getView());
            if (rootInsets != null) {
                statusBarHeight = rootInsets.getInsets(
                        WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()).top;
            }
        }
        if (statusBarHeight <= 0 && getContext() != null) {
            statusBarHeight = MiscUtils.getStatusBarHeight(getContext());
        }
        if (statusBarHeight <= 0 && getResources() != null) {
            int resourceId = getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resourceId > 0) {
                statusBarHeight = getResources().getDimensionPixelSize(resourceId);
            }
        }
        if (statusBarHeight <= 0 && getResources() != null) {
            statusBarHeight = (int) (48 * getResources().getDisplayMetrics().density);
        }
        return statusBarHeight;
    }

    private void setupInsets(View view) {
        if (view == null || getContext() == null) return;
        float density = getResources().getDisplayMetrics().density;
        int padStart = (int) (16 * density);
        int padEnd = (int) (16 * density);
        int padVertical = (int) (10 * density);

        if (mProtoTopBar != null) {
            mProtoTopBar.setPaddingRelative(padStart, padVertical, padEnd, padVertical);
        }
        if (mDetailsTopBar != null) {
            mDetailsTopBar.setPaddingRelative(padStart, padVertical, padEnd, padVertical);
        }

        View protoSpacer = view.findViewById(R.id.proto_status_bar_spacer);
        View detailsSpacer = view.findViewById(R.id.details_status_bar_spacer);

        int minSpacerHeight = (int) (52 * density);
        int statusBarHeight = Math.max(getEffectiveStatusBarHeight(), minSpacerHeight);

        applySpacerHeight(protoSpacer, statusBarHeight);
        applySpacerHeight(detailsSpacer, statusBarHeight);

        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            int top = windowInsets.getInsets(
                    WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()).top;
            int finalHeight = Math.max(top, minSpacerHeight);
            applySpacerHeight(protoSpacer, finalHeight);
            applySpacerHeight(detailsSpacer, finalHeight);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(view);
    }

    private void applySpacerHeight(View spacer, int height) {
        if (spacer != null) {
            ViewGroup.LayoutParams lp = spacer.getLayoutParams();
            if (lp != null && lp.height != height) {
                lp.height = height;
                spacer.setLayoutParams(lp);
            }
        }
    }

    private void applyTopMargin(View view, int top) {
        if (view == null) return;
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) params;
            if (lp.topMargin != top) {
                lp.topMargin = top;
                view.setLayoutParams(lp);
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getView() != null) {
            setupInsets(getView());
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).resetNavDockBackdrop();
        }
    }

    private void bindViews(View view) {
        mRootView = view.findViewById(R.id.add_source_root);
        mLayoutProtocolList = view.findViewById(R.id.layout_protocol_list);
        mProtoTopBar = view.findViewById(R.id.proto_top_bar);
        mBtnBackProtocols = view.findViewById(R.id.btn_back_protocols);
        mTxtHeaderTitle = view.findViewById(R.id.txt_header_title);

        mLayoutServerDetails = view.findViewById(R.id.layout_server_details);
        mDetailsTopBar = view.findViewById(R.id.details_top_bar);
        mBtnBackDetails = view.findViewById(R.id.btn_back_details);
        mTxtDetailsHeaderTitle = view.findViewById(R.id.txt_details_header_title);
        mBtnDetailsSaveTop = view.findViewById(R.id.btn_details_save_top);

        mFormEditAddress = view.findViewById(R.id.form_edit_address);
        mFormEditPort = view.findViewById(R.id.form_edit_port);
        mFormEditPath = view.findViewById(R.id.form_edit_path);
        mFormEditUser = view.findViewById(R.id.form_edit_user);
        mFormEditPass = view.findViewById(R.id.form_edit_pass);
        mFormEditAlias = view.findViewById(R.id.form_edit_alias);
        mBtnFormToggleEye = view.findViewById(R.id.btn_form_toggle_eye);
        mBtnDetailsSubmit = view.findViewById(R.id.btn_details_submit);

        mCardIncognitoPolicy = view.findViewById(R.id.card_incognito_policy);
        mRadioPolicyEphemeral = view.findViewById(R.id.radio_policy_ephemeral);
        mRadioPolicyVault = view.findViewById(R.id.radio_policy_vault);

        View rowEphemeral = view.findViewById(R.id.row_policy_ephemeral);
        View rowVault = view.findViewById(R.id.row_policy_vault);
        if (rowEphemeral != null && mRadioPolicyEphemeral != null && mRadioPolicyVault != null) {
            rowEphemeral.setOnClickListener(v -> {
                mRadioPolicyEphemeral.setChecked(true);
                mRadioPolicyVault.setChecked(false);
            });
        }
        if (rowVault != null && mRadioPolicyEphemeral != null && mRadioPolicyVault != null) {
            rowVault.setOnClickListener(v -> {
                mRadioPolicyEphemeral.setChecked(false);
                mRadioPolicyVault.setChecked(true);
            });
        }
    }

    private void setupListeners() {
        mBtnBackProtocols.setOnClickListener(v -> getParentFragmentManager().popBackStack());
        mBtnBackDetails.setOnClickListener(v -> showProtocolListView());

        // 1. Local Folder
        View rowLocal = mRootView.findViewById(R.id.row_local_folder);
        if (rowLocal != null) {
            rowLocal.setOnClickListener(v -> {
                Intent i = new Intent(requireContext(), FolderPicker.class);
                i.putExtra(FolderPicker.EXTRA_CURRENT_SELECTION, Environment.getExternalStorageDirectory().getPath());
                i.putExtra(FolderPicker.EXTRA_DIALOG_TITLE, "Select folder to add as source");
                mFolderPickerLauncher.launch(i);
            });
        }

        // 2. Network Protocols
        setupProtocolRow(R.id.row_proto_smb, 4, "Add SMB", 445, "/");
        setupProtocolRow(R.id.row_proto_smbj, 5, "Add SMBJ", 445, "/");
        setupProtocolRow(R.id.row_proto_webdav, 6, "Add WebDAV", 10000, "/webdav/family_ott");
        setupProtocolRow(R.id.row_proto_webdavs, 7, "Add WebDAVS", 443, "/");
        setupProtocolRow(R.id.row_proto_upnp, 8, "Add UPnP / DLNA", 80, "/");

        // 3. FTP & SSH Protocols
        setupProtocolRow(R.id.row_proto_sftp, 1, "Add SFTP", 22, "/");
        setupProtocolRow(R.id.row_proto_sshj, 3, "Add SSHJ", 22, "/");
        setupProtocolRow(R.id.row_proto_ftp, 0, "Add FTP", 21, "/");
        setupProtocolRow(R.id.row_proto_ftps, 2, "Add FTPS", 990, "/");

        // 4. Network Discovery Scans
        View rowScanSmb = mRootView.findViewById(R.id.row_scan_smb);
        if (rowScanSmb != null) {
            rowScanSmb.setOnClickListener(v -> {
                getParentFragmentManager().beginTransaction()
                        .setCustomAnimations(R.anim.browser_content_enter, R.anim.browser_content_exit, R.anim.browser_content_pop_enter, R.anim.browser_content_pop_exit)
                        .replace(R.id.content, new SmbRootFragment())
                        .addToBackStack(null)
                        .commit();
            });
        }

        View rowScanUpnp = mRootView.findViewById(R.id.row_scan_upnp);
        if (rowScanUpnp != null) {
            rowScanUpnp.setOnClickListener(v -> {
                getParentFragmentManager().beginTransaction()
                        .setCustomAnimations(R.anim.browser_content_enter, R.anim.browser_content_exit, R.anim.browser_content_pop_enter, R.anim.browser_content_pop_exit)
                        .replace(R.id.content, new UpnpRootFragment())
                        .addToBackStack(null)
                        .commit();
            });
        }

        // Password visibility toggle
        if (mBtnFormToggleEye != null) {
            mBtnFormToggleEye.setOnClickListener(v -> {
                mIsPasswordVisible = !mIsPasswordVisible;
                if (mIsPasswordVisible) {
                    mFormEditPass.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                } else {
                    mFormEditPass.setTransformationMethod(PasswordTransformationMethod.getInstance());
                }
                mFormEditPass.setSelection(mFormEditPass.getText().length());
            });
        }

        // Save actions
        mBtnDetailsSaveTop.setOnClickListener(v -> submitServerDetails());
        mBtnDetailsSubmit.setOnClickListener(v -> submitServerDetails());
    }

    private void setupProtocolRow(int rowId, int protoType, String title, int defaultPort, String defaultPath) {
        View row = mRootView.findViewById(rowId);
        if (row != null) {
            row.setOnClickListener(v -> openServerDetailsForm(protoType, title, defaultPort, defaultPath));
        }
    }

    private void openServerDetailsForm(int protoType, String title, int defaultPort, String defaultPath) {
        mCurrentProtocolType = protoType;
        mTxtDetailsHeaderTitle.setText(title);

        mLayoutProtocolList.setVisibility(View.GONE);
        mLayoutServerDetails.setVisibility(View.VISIBLE);

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        String savedHost = prefs.getString("NET_LATEST_ADDRESS", "130.210.49.153");
        int savedPort = prefs.getInt("NET_LATEST_PORT", 10000);
        String savedPath = prefs.getString("NET_LATEST_PATH", "/webdav/family_ott");
        String savedUser = prefs.getString("NET_LATEST_USERNAME", "ssk");

        if (protoType == 6) { // WebDAV
            mFormEditAddress.setText(savedHost);
            mFormEditPort.setText(String.valueOf(savedPort));
            mFormEditPath.setText(savedPath);
            mFormEditUser.setText(savedUser);
            mFormEditAlias.setText("Family OTT");

            // Look up password if available in credentials database
            String uriStr = "webdav://" + savedHost + ":" + savedPort + savedPath;
            Credential cred = NetworkCredentialsDatabase.getInstance().getCredential(uriStr);
            if (cred != null) {
                mFormEditPass.setText(cred.getPassword());
            } else {
                mFormEditPass.setText("");
            }
        } else {
            mFormEditAddress.setText("");
            mFormEditPort.setText(String.valueOf(defaultPort));
            mFormEditPath.setText(defaultPath);
            mFormEditUser.setText("");
            mFormEditPass.setText("");
            mFormEditAlias.setText("");
        }

        if (mCardIncognitoPolicy != null) {
            mCardIncognitoPolicy.setVisibility(PrivateMode.isActive() ? View.VISIBLE : View.GONE);
            if (mRadioPolicyEphemeral != null && mRadioPolicyVault != null) {
                mRadioPolicyEphemeral.setChecked(true);
                mRadioPolicyVault.setChecked(false);
            }
        }

        mFormEditAddress.requestFocus();
    }

    private void showProtocolListView() {
        mLayoutServerDetails.setVisibility(View.GONE);
        mLayoutProtocolList.setVisibility(View.VISIBLE);
    }

    private void submitServerDetails() {
        String host = mFormEditAddress.getText().toString().trim();
        if (host.isEmpty()) {
            Toast.makeText(requireContext(), "Please enter server address / IP", Toast.LENGTH_SHORT).show();
            mFormEditAddress.requestFocus();
            return;
        }

        int port = -1;
        String portStr = mFormEditPort.getText().toString().trim();
        if (!portStr.isEmpty()) {
            try { port = Integer.parseInt(portStr); } catch (Exception ignored) {}
        }

        String path = mFormEditPath.getText().toString().trim();
        if (path.isEmpty()) path = "/";
        if (!path.startsWith("/")) path = "/" + path;

        String username = mFormEditUser.getText().toString().trim();
        String password = mFormEditPass.getText().toString();
        String alias = mFormEditAlias.getText().toString().trim();

        String scheme = UriUtils.getTypeUri(mCurrentProtocolType);
        if (port == -1) {
            port = MetaFile2Factory.defaultPortForProtocol(scheme);
        }

        String uriToBuild = scheme + "://" + host + (port != -1 ? ":" + port : "") + path;
        Uri uri = Uri.parse(uriToBuild);

        // 1. Save credentials to NetworkCredentialsDatabase
        Credential cred = new Credential(username, password, uriToBuild, "", true);
        NetworkCredentialsDatabase.getInstance().saveCredential(cred);
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(requireContext()).recordUserAddedOnlineSource(uriToBuild);
        } catch (Throwable ignored) {}

        // 1b. Sync to User's Cloud Account if logged in
        try {
            com.archos.mediacenter.video.sync.FirebaseSyncManager fsm = com.archos.mediacenter.video.sync.FirebaseSyncManager.getInstance(requireContext());
            String srvId = fsm.getServerIdForShortcut(uriToBuild);
            fsm.saveServerToUserCloud(srvId, uriToBuild, username, password, !alias.isEmpty() ? alias : host);
        } catch (Throwable ignored) {}

        // 2. Save latest values in SharedPreferences
        SharedPreferences.Editor ed = PreferenceManager.getDefaultSharedPreferences(requireContext()).edit();
        ed.putInt("NET_LATEST_TYPE", mCurrentProtocolType);
        ed.putString("NET_LATEST_ADDRESS", host);
        ed.putInt("NET_LATEST_PORT", port);
        ed.putString("NET_LATEST_PATH", path);
        ed.putString("NET_LATEST_USERNAME", username);
        ed.apply();

        // 3. Save shortcut to ShortcutDbAdapter
        String name = !alias.isEmpty() ? alias : FileUtils.getName(uri);
        if (name == null || name.isEmpty() || name.equals("/")) name = host;

        ShortcutDbAdapter.Shortcut shortcut = new ShortcutDbAdapter.Shortcut(name, uriToBuild);
        ShortcutDbAdapter.VIDEO.addShortcut(requireContext(), shortcut);

        // 4. Trigger scanner
        NetworkScanner.scanVideos(requireContext(), uri);

        if (PrivateMode.isActive()) {
            if (mRadioPolicyVault != null && mRadioPolicyVault.isChecked()) {
                PrivateMode.addPrivateVaultSource(requireContext(), uriToBuild);
                Toast.makeText(requireContext(), "Saved to Private Vault (Visible in Incognito)", Toast.LENGTH_SHORT).show();
            } else {
                PrivateMode.addEphemeralSource(requireContext(), uriToBuild);
                Toast.makeText(requireContext(), "Added as Ephemeral (Burn on Exit)", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(requireContext(), "Source added: " + name, Toast.LENGTH_SHORT).show();
        }

        // 5. Return to LucentFilesFragment
        getParentFragmentManager().popBackStack();
    }

    public boolean onBackPressed() {
        if (mLayoutServerDetails != null && mLayoutServerDetails.getVisibility() == View.VISIBLE) {
            showProtocolListView();
            return true;
        }
        return false;
    }

    public void applyTheme(View root) {
        if (root == null || getContext() == null) return;
        boolean isDark = ThemeManager.getInstance(requireContext()).isBlackTheme();
        boolean isIncognito = PrivateMode.isActive();

        int bg = isIncognito ? Color.BLACK : (isDark ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9"));
        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070");
        int groupCardBg = isDark ? R.drawable.bg_grouped_card_dark : R.drawable.bg_grouped_card_light;
        int actionCircleBg = isDark ? R.drawable.search_back_btn_bg_dark : R.drawable.search_back_btn_bg_light;
        int pillBg = isDark ? R.drawable.search_chip_active_dark : R.drawable.search_chip_active_light;
        int dividerColor = isDark ? Color.parseColor("#1AFFFFFF") : Color.parseColor("#12000000");
        int chevronTint = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#5A6070");
        int editHintColor = isDark ? Color.parseColor("#60FFFFFF") : Color.parseColor("#70111318");
        int accentColor = isDark ? Color.parseColor("#FF7C5CFC") : Color.parseColor("#FF6366F1");

        root.setBackgroundColor(bg);

        // 1. Header titles
        if (mTxtHeaderTitle != null) mTxtHeaderTitle.setTextColor(textPrimary);
        if (mBtnBackProtocols != null) mBtnBackProtocols.setColorFilter(textPrimary);
        View btnBackProtocolsContainer = root.findViewById(R.id.btn_back_protocols_container);
        if (btnBackProtocolsContainer != null) btnBackProtocolsContainer.setBackgroundResource(actionCircleBg);

        if (mTxtDetailsHeaderTitle != null) mTxtDetailsHeaderTitle.setTextColor(textPrimary);
        if (mBtnBackDetails != null) mBtnBackDetails.setColorFilter(textPrimary);
        View btnBackDetailsContainer = root.findViewById(R.id.btn_back_details_container);
        if (btnBackDetailsContainer != null) btnBackDetailsContainer.setBackgroundResource(actionCircleBg);
        if (mBtnDetailsSaveTop != null) {
            mBtnDetailsSaveTop.setBackgroundResource(pillBg);
            mBtnDetailsSaveTop.setTextColor(textPrimary);
        }

        // 2. Section headers
        int[] secTitles = {R.id.sec_title_local, R.id.sec_title_network, R.id.sec_title_ftp, R.id.sec_title_discovery, R.id.sec_title_connection, R.id.sec_title_auth, R.id.sec_title_display};
        for (int id : secTitles) {
            TextView t = root.findViewById(id);
            if (t != null) t.setTextColor(textSecondary);
        }

        // 3. Grouped cards
        int[] cardGroups = {R.id.card_group_local, R.id.card_group_network, R.id.card_group_ftp, R.id.card_group_discovery, R.id.card_group_conn, R.id.card_group_auth, R.id.card_group_display, R.id.card_incognito_policy};
        for (int id : cardGroups) {
            View c = root.findViewById(id);
            if (c != null) c.setBackgroundResource(groupCardBg);
        }

        // 4. Dividers
        int[] dividers = {R.id.div_smb, R.id.div_smbj, R.id.div_webdav, R.id.div_webdavs, R.id.div_sftp, R.id.div_sshj, R.id.div_ftp, R.id.div_scan_smb, R.id.div_form_1, R.id.div_form_2, R.id.div_form_3};
        for (int id : dividers) {
            View d = root.findViewById(id);
            if (d != null) d.setBackgroundColor(dividerColor);
        }

        // 5. Row text labels
        int[] rowTexts = {R.id.txt_row_local, R.id.txt_row_smb, R.id.txt_row_smbj, R.id.txt_row_webdav, R.id.txt_row_webdavs, R.id.txt_row_upnp, R.id.txt_row_sftp, R.id.txt_row_sshj, R.id.txt_row_ftp, R.id.txt_row_ftps, R.id.txt_row_scan_smb, R.id.txt_row_scan_upnp, R.id.lbl_form_address, R.id.lbl_form_port, R.id.lbl_form_path, R.id.lbl_form_user, R.id.lbl_form_pass, R.id.lbl_form_title};
        for (int id : rowTexts) {
            TextView t = root.findViewById(id);
            if (t != null) t.setTextColor(textPrimary);
        }

        // 6. Chevrons
        int[] chevrons = {R.id.chev_local, R.id.chev_smb, R.id.chev_smbj, R.id.chev_webdav, R.id.chev_webdavs, R.id.chev_upnp, R.id.chev_sftp, R.id.chev_sshj, R.id.chev_ftp, R.id.chev_ftps, R.id.chev_scan_smb, R.id.chev_scan_upnp};
        for (int id : chevrons) {
            ImageView c = root.findViewById(id);
            if (c != null) c.setColorFilter(chevronTint);
        }

        // 7. Form inputs
        EditText[] edits = {mFormEditAddress, mFormEditPort, mFormEditPath, mFormEditUser, mFormEditPass, mFormEditAlias};
        for (EditText et : edits) {
            if (et != null) {
                et.setTextColor(textPrimary);
                et.setHintTextColor(editHintColor);
            }
        }

        if (mBtnFormToggleEye != null) mBtnFormToggleEye.setColorFilter(textSecondary);
        if (mBtnDetailsSubmit != null) {
            mBtnDetailsSubmit.setBackgroundResource(pillBg);
            mBtnDetailsSubmit.setTextColor(textPrimary);
        }

        if (getActivity() != null && getActivity().getWindow() != null) {
            WindowInsetsControllerCompat insetsController = new WindowInsetsControllerCompat(
                    getActivity().getWindow(), getActivity().getWindow().getDecorView());
            insetsController.setAppearanceLightStatusBars(!isDark);
        }
    }
}
