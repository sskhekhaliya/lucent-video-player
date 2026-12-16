package com.archos.mediacenter.video.browser;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.List;

public class LucentWidgetManagerDialog {

    public interface OnWidgetsChangedListener {
        void onWidgetsChanged();
    }

    public static void show(Context context, OnWidgetsChangedListener listener) {
        if (context == null) return;

        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_lucent_widget_manager, null);
        dialog.setContentView(view);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        boolean isDark = ThemeManager.getInstance(context).isBlackTheme();
        int bgRes = isDark ? R.drawable.lucent_sidebar_glass_bg_dark : R.drawable.lucent_sidebar_glass_bg_light;
        int cardBgRes = isDark ? R.drawable.lucent_sidebar_profile_card_dark : R.drawable.lucent_sidebar_profile_card_light;
        int textPrimary = isDark ? Color.WHITE : Color.parseColor("#111318");
        int textSecondary = isDark ? Color.parseColor("#8E929B") : Color.parseColor("#666666");

        view.setBackgroundResource(bgRes);

        TextView title = view.findViewById(R.id.dialog_widget_title);
        TextView subtitle = view.findViewById(R.id.dialog_widget_subtitle);
        TextView btnDone = view.findViewById(R.id.dialog_btn_done);
        LinearLayout btnAddCustom = view.findViewById(R.id.btn_add_custom_widget);
        TextView textAddCustom = view.findViewById(R.id.text_add_custom_widget);

        if (title != null) title.setTextColor(textPrimary);
        if (subtitle != null) subtitle.setTextColor(textSecondary);
        if (btnDone != null) {
            btnDone.setTextColor(textPrimary);
            btnDone.setBackgroundResource(cardBgRes);
            btnDone.setOnClickListener(v -> {
                dialog.dismiss();
                if (listener != null) listener.onWidgetsChanged();
            });
        }
        if (btnAddCustom != null) {
            btnAddCustom.setBackgroundResource(cardBgRes);
        }
        if (textAddCustom != null) {
            textAddCustom.setTextColor(textPrimary);
        }

        RecyclerView recyclerView = view.findViewById(R.id.widgets_recycler_view);
        recyclerView.setLayoutManager(new LinearLayoutManager(context));

        List<LucentWidgetManager.WidgetItem> widgets = LucentWidgetManager.getAllWidgets(context);
        WidgetAdapter adapter = new WidgetAdapter(context, widgets, isDark, () -> {
            if (listener != null) listener.onWidgetsChanged();
        });
        recyclerView.setAdapter(adapter);

        // Add Custom Widget Click
        if (btnAddCustom != null) {
            btnAddCustom.setOnClickListener(v -> {
                showAddCustomWidgetDialog(context, () -> {
                    widgets.clear();
                    widgets.addAll(LucentWidgetManager.getAllWidgets(context));
                    adapter.notifyDataSetChanged();
                    if (listener != null) listener.onWidgetsChanged();
                });
            });
        }

        dialog.setOnDismissListener(d -> {
            if (listener != null) listener.onWidgetsChanged();
        });

        dialog.show();
    }

    private static void showAddCustomWidgetDialog(Context context, Runnable onAdded) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(context);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(48, 24, 48, 16);
        scroll.addView(container);

        EditText nameInput = new EditText(context);
        nameInput.setHint("Widget Name (e.g. Indian Movies, Anime)");
        container.addView(nameInput);

        // 1. Media Type
        TextView lblMedia = new TextView(context);
        lblMedia.setText("Media Type");
        lblMedia.setPadding(0, 24, 0, 8);
        container.addView(lblMedia);

        String[] mediaLabels = {"All", "Movies", "TV Shows"};
        String[] mediaValues = {LucentWidgetManager.MEDIA_ALL, LucentWidgetManager.MEDIA_MOVIE, LucentWidgetManager.MEDIA_TV};
        android.widget.Spinner spinnerMedia = new android.widget.Spinner(context);
        spinnerMedia.setAdapter(new android.widget.ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, mediaLabels));
        container.addView(spinnerMedia);

        // 2. Countries (Multi-select button + custom ISO codes)
        TextView lblCountry = new TextView(context);
        lblCountry.setText("Origin Countries (optional)");
        lblCountry.setPadding(0, 24, 0, 8);
        container.addView(lblCountry);

        String[] countryLabels = {"India (IN)", "Japan (JP)", "USA (US)", "UK (GB)", "South Korea (KR)", "France (FR)", "Germany (DE)", "Spain (ES)"};
        String[] countryCodes = {"IN", "JP", "US", "GB", "KR", "FR", "DE", "ES"};
        boolean[] selectedCountries = new boolean[countryCodes.length];

        android.graphics.drawable.GradientDrawable selectorBg = new android.graphics.drawable.GradientDrawable();
        selectorBg.setColor(0x1F888888);
        selectorBg.setCornerRadius(16f);
        selectorBg.setStroke(2, 0x44888888);

        TextView btnCountries = new TextView(context);
        btnCountries.setText("Any Country (Tap to select)");
        btnCountries.setPadding(28, 22, 28, 22);
        btnCountries.setBackground(selectorBg);
        btnCountries.setOnClickListener(v -> {
            new AlertDialog.Builder(context)
                    .setTitle("Select Countries")
                    .setMultiChoiceItems(countryLabels, selectedCountries, (d, which, isChecked) -> selectedCountries[which] = isChecked)
                    .setPositiveButton("Done", (d, w) -> {
                        java.util.List<String> chosen = new java.util.ArrayList<>();
                        for (int i = 0; i < countryCodes.length; i++) {
                            if (selectedCountries[i]) chosen.add(countryCodes[i]);
                        }
                        btnCountries.setText(chosen.isEmpty() ? "Any Country (Tap to select)" : String.join(", ", chosen));
                    })
                    .show();
        });
        container.addView(btnCountries);

        EditText customCountryInput = new EditText(context);
        customCountryInput.setHint("Extra ISO codes (e.g. CA, AU)");
        container.addView(customCountryInput);

        // 3. Genres (Multi-select button)
        TextView lblGenres = new TextView(context);
        lblGenres.setText("Genres (optional)");
        lblGenres.setPadding(0, 20, 0, 8);
        container.addView(lblGenres);

        String[] genreOptions = {"Action", "Adventure", "Animation", "Comedy", "Crime", "Documentary", "Drama", "Family", "Fantasy", "Horror", "Mystery", "Romance", "Sci-Fi", "Thriller"};
        boolean[] selectedGenres = new boolean[genreOptions.length];

        android.graphics.drawable.GradientDrawable genreBg = new android.graphics.drawable.GradientDrawable();
        genreBg.setColor(0x1F888888);
        genreBg.setCornerRadius(16f);
        genreBg.setStroke(2, 0x44888888);

        TextView btnGenres = new TextView(context);
        btnGenres.setText("Any Genre (Tap to select)");
        btnGenres.setPadding(28, 22, 28, 22);
        btnGenres.setBackground(genreBg);
        btnGenres.setOnClickListener(v -> {
            new AlertDialog.Builder(context)
                    .setTitle("Select Genres")
                    .setMultiChoiceItems(genreOptions, selectedGenres, (d, which, isChecked) -> selectedGenres[which] = isChecked)
                    .setPositiveButton("Done", (d, w) -> {
                        java.util.List<String> chosen = new java.util.ArrayList<>();
                        for (int i = 0; i < genreOptions.length; i++) {
                            if (selectedGenres[i]) chosen.add(genreOptions[i]);
                        }
                        btnGenres.setText(chosen.isEmpty() ? "Any Genre (Tap to select)" : String.join(", ", chosen));
                    })
                    .show();
        });
        container.addView(btnGenres);

        android.widget.CheckBox chkMatchAllGenres = new android.widget.CheckBox(context);
        chkMatchAllGenres.setText("Require ALL selected genres (AND)");
        container.addView(chkMatchAllGenres);

        // 4. Min Rating
        TextView lblRating = new TextView(context);
        lblRating.setText("Minimum Rating");
        lblRating.setPadding(0, 20, 0, 8);
        container.addView(lblRating);

        String[] ratingLabels = {"Any Rating", "★ 6.0+", "★ 7.0+", "★ 7.5+", "★ 8.0+"};
        float[] ratingValues = {0f, 6.0f, 7.0f, 7.5f, 8.0f};
        android.widget.Spinner spinnerRating = new android.widget.Spinner(context);
        spinnerRating.setAdapter(new android.widget.ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, ratingLabels));
        container.addView(spinnerRating);

        // 5. Unwatched Only & Sort
        android.widget.CheckBox chkUnwatched = new android.widget.CheckBox(context);
        chkUnwatched.setText("Unwatched only");
        container.addView(chkUnwatched);

        TextView lblSort = new TextView(context);
        lblSort.setText("Sort Order");
        lblSort.setPadding(0, 16, 0, 8);
        container.addView(lblSort);

        String[] sortLabels = {"Default", "Highest Rated", "Newest Year", "Title (A-Z)"};
        String[] sortValues = {LucentWidgetManager.SORT_DEFAULT, LucentWidgetManager.SORT_RATING_DESC, LucentWidgetManager.SORT_YEAR_DESC, LucentWidgetManager.SORT_TITLE_ASC};
        android.widget.Spinner spinnerSort = new android.widget.Spinner(context);
        spinnerSort.setAdapter(new android.widget.ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, sortLabels));
        container.addView(spinnerSort);

        new AlertDialog.Builder(context)
                .setTitle("Create Custom Widget")
                .setView(scroll)
                .setPositiveButton("Create", (dialog, which) -> {
                    LucentWidgetManager.WidgetFilterSpec spec = new LucentWidgetManager.WidgetFilterSpec();
                    spec.mediaType = mediaValues[spinnerMedia.getSelectedItemPosition()];
                    for (int i = 0; i < countryCodes.length; i++) {
                        if (selectedCountries[i]) spec.countries.add(countryCodes[i]);
                    }
                    String extraC = customCountryInput.getText().toString().trim();
                    if (!extraC.isEmpty()) {
                        for (String part : extraC.split(",")) {
                            String code = part.trim().toUpperCase(java.util.Locale.ROOT);
                            if (!code.isEmpty() && !spec.countries.contains(code)) {
                                spec.countries.add(code);
                            }
                        }
                    }
                    for (int i = 0; i < genreOptions.length; i++) {
                        if (selectedGenres[i]) spec.genres.add(genreOptions[i]);
                    }
                    spec.matchAllGenres = chkMatchAllGenres.isChecked();
                    spec.minRating = ratingValues[spinnerRating.getSelectedItemPosition()];
                    spec.unwatchedOnly = chkUnwatched.isChecked();
                    spec.sortOrder = sortValues[spinnerSort.getSelectedItemPosition()];

                    String name = nameInput.getText().toString().trim();
                    if (name.isEmpty()) {
                        name = spec.describe();
                    }
                    LucentWidgetManager.addCustomWidget(context, name, spec);
                    Toast.makeText(context, "Added widget: " + name, Toast.LENGTH_SHORT).show();
                    if (onAdded != null) onAdded.run();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static class WidgetAdapter extends RecyclerView.Adapter<WidgetAdapter.Holder> {
        private final Context mContext;
        private final List<LucentWidgetManager.WidgetItem> mItems;
        private final boolean mIsDark;
        private final Runnable mOnChange;

        WidgetAdapter(Context context, List<LucentWidgetManager.WidgetItem> items, boolean isDark, Runnable onChange) {
            mContext = context;
            mItems = items;
            mIsDark = isDark;
            mOnChange = onChange;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(mContext).inflate(R.layout.item_lucent_widget_row, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            LucentWidgetManager.WidgetItem item = mItems.get(position);

            int textPrimary = mIsDark ? Color.WHITE : Color.parseColor("#111318");
            int textSecondary = mIsDark ? Color.parseColor("#8E929B") : Color.parseColor("#666666");
            int cardBg = mIsDark ? R.drawable.lucent_sidebar_profile_card_dark : R.drawable.lucent_sidebar_profile_card_light;
            int tileBg = mIsDark ? R.drawable.lucent_sidebar_icon_tile_dark : R.drawable.lucent_sidebar_icon_tile_light;

            h.root.setBackgroundResource(cardBg);
            h.iconBadge.setBackgroundResource(tileBg);
            h.icon.setImageResource(item.iconRes);
            h.icon.setColorFilter(textPrimary);

            h.title.setText(item.getDisplayName());
            h.title.setTextColor(textPrimary);

            String status = item.isVisible ? "Visible on Home" : "Hidden from Home";
            if (item.filterSpec != null) {
                status = item.filterSpec.describe() + " • " + status;
            }
            h.subtext.setText(status);
            h.subtext.setTextColor(textSecondary);

            h.switchVisibility.setOnCheckedChangeListener(null);
            h.switchVisibility.setChecked(item.isVisible);
            h.switchVisibility.setOnCheckedChangeListener((btn, isChecked) -> {
                item.isVisible = isChecked;
                LucentWidgetManager.setWidgetVisible(mContext, item.id, isChecked);
                if (item.isCustom) {
                    LucentWidgetManager.saveCustomWidgets(mContext, mItems);
                }
                String s2 = isChecked ? "Visible on Home" : "Hidden from Home";
                if (item.filterSpec != null) {
                    s2 = item.filterSpec.describe() + " • " + s2;
                }
                h.subtext.setText(s2);
                if (mOnChange != null) mOnChange.run();
            });

            // Rename button
            h.btnRename.setOnClickListener(v -> {
                showRenameDialog(item, () -> {
                    h.title.setText(item.getDisplayName());
                    if (mOnChange != null) mOnChange.run();
                });
            });

            // Delete button (only for custom widgets)
            if (item.isCustom) {
                h.btnDelete.setVisibility(View.VISIBLE);
                h.btnDelete.setOnClickListener(v -> {
                    LucentWidgetManager.removeCustomWidget(mContext, item.id);
                    mItems.remove(position);
                    notifyItemRemoved(position);
                    notifyItemRangeChanged(position, mItems.size());
                    if (mOnChange != null) mOnChange.run();
                });
            } else {
                h.btnDelete.setVisibility(View.GONE);
            }
        }

        private void showRenameDialog(LucentWidgetManager.WidgetItem item, Runnable onRenamed) {
            LinearLayout container = new LinearLayout(mContext);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(48, 24, 48, 12);

            EditText input = new EditText(mContext);
            input.setText(item.getDisplayName());
            input.setSelection(input.getText().length());
            container.addView(input);

            new AlertDialog.Builder(mContext)
                    .setTitle("Rename Widget")
                    .setView(container)
                    .setPositiveButton("Save", (dialog, which) -> {
                        String newTitle = input.getText().toString().trim();
                        if (!newTitle.isEmpty()) {
                            item.customTitle = newTitle;
                            LucentWidgetManager.setWidgetTitle(mContext, item.id, newTitle);
                            if (item.isCustom) {
                                LucentWidgetManager.saveCustomWidgets(mContext, mItems);
                            }
                            if (onRenamed != null) onRenamed.run();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }

        @Override
        public int getItemCount() {
            return mItems.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            View root;
            FrameLayout iconBadge;
            ImageView icon;
            TextView title;
            TextView subtext;
            ImageView btnRename;
            ImageView btnDelete;
            SwitchCompat switchVisibility;

            Holder(@NonNull View itemView) {
                super(itemView);
                root = itemView.findViewById(R.id.widget_row_root);
                iconBadge = itemView.findViewById(R.id.widget_icon_badge);
                icon = itemView.findViewById(R.id.widget_icon);
                title = itemView.findViewById(R.id.widget_title);
                subtext = itemView.findViewById(R.id.widget_subtext);
                btnRename = itemView.findViewById(R.id.widget_btn_rename);
                btnDelete = itemView.findViewById(R.id.widget_btn_delete);
                switchVisibility = itemView.findViewById(R.id.widget_switch_visibility);
            }
        }
    }
}
