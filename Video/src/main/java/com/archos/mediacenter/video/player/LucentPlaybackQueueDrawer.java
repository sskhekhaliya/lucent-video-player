package com.archos.mediacenter.video.player;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RoundRectShape;
import android.net.Uri;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.ui.LiquidGlassFrameLayout;
import com.archos.mediacenter.video.utils.ThemeManager;
import com.archos.mediacenter.video.browser.loader.WatchingUpNextLoader;
import com.squareup.picasso.Picasso;

import java.util.List;

public class LucentPlaybackQueueDrawer {
    private static PlaybackQueue.QueueListener sQueueListener;

    public static boolean isOpen(View rootView) {
        if (rootView == null) return false;
        View drawerRoot = rootView.findViewById(R.id.lucent_queue_drawer_root);
        return drawerRoot != null && drawerRoot.getVisibility() == View.VISIBLE;
    }

    public static void show(View rootView, PlayerActivity activity) {
        android.util.Log.i("LucentQueue", "LucentPlaybackQueueDrawer.show() called with rootView=" + rootView);
        if (rootView == null || activity == null || activity.isFinishing()) {
            android.util.Log.w("LucentQueue", "show() aborted: invalid rootView or activity.");
            return;
        }

        View drawerRoot = rootView.findViewById(R.id.lucent_queue_drawer_root);
        View scrim = rootView.findViewById(R.id.lucent_queue_scrim);
        View panel = rootView.findViewById(R.id.lucent_queue_panel);

        if (drawerRoot == null || panel == null) {
            android.util.Log.e("LucentQueue", "show() aborted: drawerRoot=" + drawerRoot + ", panel=" + panel);
            return;
        }

        // Bring to front so it is rendered above control bar and other sibling layouts
        drawerRoot.bringToFront();

        // Cancel previous animations
        panel.animate().cancel();
        panel.animate().setListener(null);
        if (scrim != null) {
            scrim.animate().cancel();
            scrim.animate().setListener(null);
        }

        panel.setOnClickListener(v -> {});

        boolean isDark = ThemeManager.getInstance(activity).isBlackTheme();
        applyTheme(rootView, activity, isDark);

        // Close button & scrim
        ImageButton btnClose = rootView.findViewById(R.id.btn_queue_close);
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> hide(rootView));
        }
        if (scrim != null) {
            scrim.setOnClickListener(v -> hide(rootView));
        }

        // Setup RecyclerView
        RecyclerView recycler = rootView.findViewById(R.id.recycler_queue_items);
        TextView tvCount = rootView.findViewById(R.id.tv_queue_count);
        TextView tvEmpty = rootView.findViewById(R.id.tv_queue_empty);
        TextView tvTitle = rootView.findViewById(R.id.tv_queue_title);

        boolean queueMatchesCurrent = false;
        boolean isShow = false;
        if (PlayerService.sPlayerService != null) {
            com.archos.mediacenter.utils.videodb.VideoDbInfo info = PlayerService.sPlayerService.getVideoInfo();
            if (info != null) {
                isShow = info.isShow;
                if (!PlaybackQueue.getInstance().getItems().isEmpty()) {
                    PlaybackQueueItem cur = PlaybackQueue.getInstance().getCurrentItem();
                    if (cur != null && (cur.getId() == info.id || (info.uri != null && info.uri.equals(cur.getFileUri())))) {
                        if (!isShow || PlaybackQueue.getInstance().getCount() > 1) {
                            queueMatchesCurrent = true;
                        }
                    }
                }
            }
        }
        if (!queueMatchesCurrent) {
            populateQueueFallback(activity);
        }

        if (tvTitle != null) {
            tvTitle.setText(PlaybackQueue.getInstance().getQueueTitle());
        }

        List<PlaybackQueueItem> items = PlaybackQueue.getInstance().getItems();
        int activeIndex = PlaybackQueue.getInstance().getCurrentIndex();
        android.util.Log.i("LucentQueue", "Queue items count=" + items.size() + ", activeIndex=" + activeIndex);

        if (items.isEmpty()) {
            if (tvCount != null) tvCount.setText("");
            if (tvEmpty != null) tvEmpty.setVisibility(View.VISIBLE);
            if (recycler != null) recycler.setVisibility(View.GONE);
        } else {
            if (tvEmpty != null) tvEmpty.setVisibility(View.GONE);
            if (recycler != null) {
                recycler.setVisibility(View.VISIBLE);
                recycler.setLayoutManager(new LinearLayoutManager(activity));

                // Keep previous episodes (list starts at 0), and load up to activeIndex + 10 items initially
                final int currentPlayingIndex = activeIndex >= 0 ? activeIndex : 0;
                final int initialCount = Math.min(items.size(), Math.max(10, currentPlayingIndex + 10));

                QueueAdapter adapter = new QueueAdapter(activity, items, initialCount, activeIndex, isDark, tvCount, absolutePosition -> {
                    hide(rootView);
                    activity.playQueueItem(absolutePosition);
                });
                recycler.setAdapter(adapter);

                if (activeIndex > 0 && activeIndex < initialCount) {
                    recycler.scrollToPosition(activeIndex);
                } else {
                    recycler.scrollToPosition(0);
                }
            }
        }

        // Popover presentation animation matching LucentPlayerSettingsDrawer
        if (sQueueListener != null) {
            PlaybackQueue.getInstance().removeListener(sQueueListener);
        }
        sQueueListener = new PlaybackQueue.QueueListener() {
            @Override
            public void onQueueChanged() {
                if (!isOpen(rootView)) return;
                if (tvTitle != null) {
                    tvTitle.setText(PlaybackQueue.getInstance().getQueueTitle());
                }
                List<PlaybackQueueItem> updated = PlaybackQueue.getInstance().getItems();
                int newActive = PlaybackQueue.getInstance().getCurrentIndex();
                if (updated.isEmpty()) {
                    if (tvCount != null) tvCount.setText("");
                    if (tvEmpty != null) tvEmpty.setVisibility(View.VISIBLE);
                    if (recycler != null) recycler.setVisibility(View.GONE);
                } else {
                    if (tvEmpty != null) tvEmpty.setVisibility(View.GONE);
                    if (recycler != null) {
                        recycler.setVisibility(View.VISIBLE);
                        int curPos = newActive >= 0 ? newActive : 0;
                        int initCount = Math.min(updated.size(), Math.max(10, curPos + 10));
                        QueueAdapter newAdapter = new QueueAdapter(activity, updated, initCount, newActive, isDark, tvCount, absolutePosition -> {
                            hide(rootView);
                            activity.playQueueItem(absolutePosition);
                        });
                        recycler.setAdapter(newAdapter);
                        if (newActive > 0 && newActive < initCount) {
                            recycler.scrollToPosition(newActive);
                        }
                    }
                }
            }

            @Override
            public void onCurrentIndexChanged(int newIndex) {
                onQueueChanged();
            }
        };
        PlaybackQueue.getInstance().addListener(sQueueListener);

        if (panel instanceof LiquidGlassFrameLayout) {
            ((LiquidGlassFrameLayout) panel).setBehindView(activity.getWindow().getDecorView());
        }

        drawerRoot.setVisibility(View.VISIBLE);
        panel.setAlpha(0f);
        panel.setScaleX(0.88f);
        panel.setScaleY(0.88f);

        Interpolator popInterpolator;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popInterpolator = new PathInterpolator(0.2f, 0f, 0f, 1f);
        } else {
            popInterpolator = new DecelerateInterpolator(1.8f);
        }

        panel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220)
                .setInterpolator(popInterpolator)
                .start();

        if (scrim != null) {
            scrim.setAlpha(0f);
            scrim.animate().alpha(1f).setDuration(220).start();
        }
    }

    private static void populateQueueFallback(PlayerActivity activity) {
        try {
            if (PlayerService.sPlayerService == null) return;
            com.archos.mediacenter.utils.videodb.VideoDbInfo info = PlayerService.sPlayerService.getVideoInfo();
            if (info == null) return;

            PlaybackQueueHelper.populateQueueForVideoDbInfo(activity, info);
        } catch (Exception e) {
            android.util.Log.e("LucentQueue", "Error in populateQueueFallback: " + e.getMessage(), e);
        }
    }

    public static void hide(View rootView) {
        android.util.Log.i("LucentQueue", "LucentPlaybackQueueDrawer.hide() called");
        if (sQueueListener != null) {
            PlaybackQueue.getInstance().removeListener(sQueueListener);
            sQueueListener = null;
        }
        if (rootView == null) return;
        View drawerRoot = rootView.findViewById(R.id.lucent_queue_drawer_root);
        View panel = rootView.findViewById(R.id.lucent_queue_panel);
        View scrim = rootView.findViewById(R.id.lucent_queue_scrim);

        if (drawerRoot == null || panel == null || drawerRoot.getVisibility() != View.VISIBLE) return;

        panel.animate().cancel();
        panel.animate().setListener(null);
        if (scrim != null) {
            scrim.animate().cancel();
            scrim.animate().setListener(null);
        }

        panel.animate()
                .alpha(0f)
                .scaleX(0.88f)
                .scaleY(0.88f)
                .setDuration(160)
                .setInterpolator(new AccelerateInterpolator(1.5f))
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        drawerRoot.setVisibility(View.GONE);
                        panel.animate().setListener(null);
                    }
                })
                .start();

        if (scrim != null) {
            scrim.animate().alpha(0f).setDuration(160).start();
        }
    }

    private static void applyTheme(View rootView, PlayerActivity activity, boolean isDark) {
        View panel = rootView.findViewById(R.id.lucent_queue_panel);
        float density = activity.getResources().getDisplayMetrics().density;
        if (panel instanceof LiquidGlassFrameLayout) {
            LiquidGlassFrameLayout glassPanel = (LiquidGlassFrameLayout) panel;
            glassPanel.setGlassCornerRadius(18f * density);
            glassPanel.setGlassBorderWidth(1.2f * density);
            glassPanel.setGlassBlurLevel(1.2f);
            glassPanel.setGlassBackgroundOpacity(isDark ? 0.16f : 0.60f);
            glassPanel.setGlassSpecularOpacity(0.65f);
            glassPanel.setGlassPrismEffect(true);
            glassPanel.setElevation(16f * density);
            glassPanel.setBackground(null);
            glassPanel.setBehindView(activity.getWindow().getDecorView());
        } else if (panel != null) {
            panel.setBackgroundResource(isDark ? R.drawable.player_settings_card_thick_glass : R.drawable.player_settings_card_glass_light);
        }

        View scrim = rootView.findViewById(R.id.lucent_queue_scrim);
        if (scrim != null) {
            scrim.setBackgroundColor(isDark ? Color.parseColor("#40000000") : Color.parseColor("#26000000"));
        }

        TextView tvTitle = rootView.findViewById(R.id.tv_queue_title);
        if (tvTitle != null) {
            tvTitle.setTextColor(isDark ? Color.WHITE : Color.parseColor("#111318"));
        }
        TextView tvCount = rootView.findViewById(R.id.tv_queue_count);
        if (tvCount != null) {
            tvCount.setTextColor(isDark ? Color.argb(128, 255, 255, 255) : Color.parseColor("#66111318"));
        }
        View divider = rootView.findViewById(R.id.queue_divider);
        if (divider != null) {
            divider.setBackgroundColor(isDark ? Color.argb(32, 255, 255, 255) : Color.argb(20, 0, 0, 0));
        }
        ImageButton btnClose = rootView.findViewById(R.id.btn_queue_close);
        if (btnClose != null) {
            btnClose.setColorFilter(isDark ? Color.WHITE : Color.parseColor("#111318"));
        }
    }

    public interface OnItemClickListener {
        void onItemClick(int absolutePosition);
    }

    private static class QueueAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int TYPE_ITEM = 0;
        private static final int TYPE_LOAD_MORE = 1;

        private final Context mContext;
        private final List<PlaybackQueueItem> mAllItems;
        private int mVisibleCount;
        private final int mActiveIndex;
        private final boolean mIsDark;
        private final TextView mTvCount;
        private final OnItemClickListener mListener;

        public QueueAdapter(Context context, List<PlaybackQueueItem> allItems, int initialCount, int activeIndex,
                            boolean isDark, TextView tvCount, OnItemClickListener listener) {
            mContext = context;
            mAllItems = allItems;
            mVisibleCount = initialCount;
            mActiveIndex = activeIndex;
            mIsDark = isDark;
            mTvCount = tvCount;
            mListener = listener;
            updateHeaderCount();
        }

        private void updateHeaderCount() {
            if (mTvCount != null) {
                if (mVisibleCount < mAllItems.size()) {
                    mTvCount.setText("(1-" + mVisibleCount + " of " + mAllItems.size() + ")");
                } else {
                    mTvCount.setText("(" + mAllItems.size() + ")");
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == mVisibleCount && mVisibleCount < mAllItems.size()) {
                return TYPE_LOAD_MORE;
            }
            return TYPE_ITEM;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == TYPE_LOAD_MORE) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_queue_load_more, parent, false);
                return new LoadMoreViewHolder(v);
            } else {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.lucent_item_playback_queue, parent, false);
                return new QueueViewHolder(v);
            }
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder rawHolder, int position) {
            if (rawHolder instanceof LoadMoreViewHolder holder) {
                int remaining = mAllItems.size() - mVisibleCount;
                int nextBatch = Math.min(10, remaining);
                holder.text.setText("+ " + nextBatch + " More (" + remaining + " remaining)");

                float density = mContext.getResources().getDisplayMetrics().density;
                holder.container.setBackground(LucentPlayerSettingsDrawer.createItemRippleDrawable(density, mIsDark));

                holder.container.setOnClickListener(v -> {
                    mVisibleCount = Math.min(mAllItems.size(), mVisibleCount + 10);
                    updateHeaderCount();
                    notifyDataSetChanged();
                });
                return;
            }

            if (rawHolder instanceof QueueViewHolder holder) {
                PlaybackQueueItem item = mAllItems.get(position);
                boolean isCurrent = (position == mActiveIndex);
                boolean isWatched = item.isWatched();

                holder.title.setText(item.getTitle());
                int primaryColor = mIsDark ? Color.WHITE : Color.parseColor("#111318");
                holder.title.setTextColor(isCurrent ? Color.parseColor("#007AFF") : primaryColor);
                holder.title.setTypeface(Typeface.create("sans-serif", isCurrent ? Typeface.BOLD : Typeface.NORMAL));

                String sub = item.getSubtitle();
                if (sub != null && !sub.isEmpty()) {
                    holder.subtitle.setText(sub);
                    holder.subtitle.setVisibility(View.VISIBLE);
                    holder.subtitle.setTextColor(mIsDark ? Color.argb(140, 255, 255, 255) : Color.parseColor("#70111318"));
                } else {
                    holder.subtitle.setVisibility(View.GONE);
                }

                if (isCurrent) {
                    holder.nowPlaying.setVisibility(View.VISIBLE);
                    holder.nowPlaying.setText("Playing");
                    holder.nowPlaying.setTextColor(Color.parseColor("#007AFF"));
                } else if (isWatched) {
                    holder.nowPlaying.setVisibility(View.VISIBLE);
                    holder.nowPlaying.setText("Watched");
                    holder.nowPlaying.setTextColor(mIsDark ? Color.parseColor("#34C759") : Color.parseColor("#28A745"));
                } else {
                    holder.nowPlaying.setVisibility(View.GONE);
                }

                // Thumbnail loading with optimized decoding dimensions
                if (item.getPosterUri() != null && !item.getPosterUri().isEmpty()) {
                    Picasso.get().load(Uri.parse(item.getPosterUri()))
                            .resize(120, 80)
                            .centerCrop()
                            .placeholder(R.drawable.filetype_new_video)
                            .error(R.drawable.filetype_new_video)
                            .into(holder.thumbnail);
                } else {
                    holder.thumbnail.setImageResource(R.drawable.filetype_new_video);
                }

                // Background ripple / highlight
                float density = mContext.getResources().getDisplayMetrics().density;
                holder.container.setBackground(isCurrent ?
                        LucentPlayerSettingsDrawer.createSelectedItemDrawable(density, mIsDark) :
                        LucentPlayerSettingsDrawer.createItemRippleDrawable(density, mIsDark));

                holder.itemView.setOnClickListener(v -> {
                    if (mListener != null) {
                        mListener.onItemClick(position);
                    }
                });
            }
        }

        @Override
        public int getItemCount() {
            return (mVisibleCount < mAllItems.size()) ? mVisibleCount + 1 : mVisibleCount;
        }
    }

    private static class LoadMoreViewHolder extends RecyclerView.ViewHolder {
        View container;
        ImageView icon;
        TextView text;

        public LoadMoreViewHolder(@NonNull View itemView) {
            super(itemView);
            container = itemView.findViewById(R.id.btn_load_more_container);
            icon = itemView.findViewById(R.id.iv_load_more_icon);
            text = itemView.findViewById(R.id.tv_load_more_text);
        }
    }

    private static class QueueViewHolder extends RecyclerView.ViewHolder {
        View container;
        ImageView thumbnail;
        TextView title;
        TextView subtitle;
        TextView nowPlaying;

        public QueueViewHolder(@NonNull View itemView) {
            super(itemView);
            container = itemView.findViewById(R.id.queue_item_container);
            thumbnail = itemView.findViewById(R.id.iv_queue_thumb);
            title = itemView.findViewById(R.id.tv_queue_item_title);
            subtitle = itemView.findViewById(R.id.tv_queue_item_subtitle);
            nowPlaying = itemView.findViewById(R.id.tv_queue_now_playing);
        }
    }
}
