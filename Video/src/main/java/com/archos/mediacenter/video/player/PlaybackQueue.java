package com.archos.mediacenter.video.player;

import com.archos.mediacenter.video.browser.adapters.object.Video;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PlaybackQueue {
    private static PlaybackQueue sInstance;

    public interface QueueListener {
        void onQueueChanged();
        void onCurrentIndexChanged(int newIndex);
    }

    private final List<PlaybackQueueItem> mItems = new ArrayList<>();
    private int mCurrentIndex = -1;
    private String mQueueTitle = "Continue Watching";
    private final List<QueueListener> mListeners = new ArrayList<>();

    public static synchronized PlaybackQueue getInstance() {
        if (sInstance == null) {
            sInstance = new PlaybackQueue();
        }
        return sInstance;
    }

    private PlaybackQueue() {}

    public synchronized String getQueueTitle() {
        return mQueueTitle != null ? mQueueTitle : "Continue Watching";
    }

    public synchronized void setQueueTitle(String title) {
        mQueueTitle = title;
    }

    public synchronized void setQueue(List<PlaybackQueueItem> items, int currentIndex, String title) {
        mQueueTitle = title;
        setQueue(items, currentIndex);
    }

    public synchronized void setQueue(List<PlaybackQueueItem> items, int currentIndex) {
        mItems.clear();
        if (items != null) {
            mItems.addAll(items);
        }
        mCurrentIndex = (currentIndex >= 0 && currentIndex < mItems.size()) ? currentIndex : (mItems.isEmpty() ? -1 : 0);
        notifyQueueChanged();
    }

    public synchronized List<PlaybackQueueItem> getItems() {
        return Collections.unmodifiableList(new ArrayList<>(mItems));
    }

    public synchronized int getCount() {
        return mItems.size();
    }

    public synchronized int getCurrentIndex() {
        return mCurrentIndex;
    }

    public synchronized void setCurrentIndex(int index) {
        if (index >= 0 && index < mItems.size()) {
            mCurrentIndex = index;
            notifyCurrentIndexChanged(mCurrentIndex);
        }
    }

    public synchronized PlaybackQueueItem getCurrentItem() {
        if (mCurrentIndex >= 0 && mCurrentIndex < mItems.size()) {
            return mItems.get(mCurrentIndex);
        }
        return null;
    }

    public synchronized boolean hasNext() {
        return mCurrentIndex >= 0 && (mCurrentIndex + 1) < mItems.size();
    }

    public synchronized int getNextIndex() {
        return hasNext() ? mCurrentIndex + 1 : -1;
    }

    public synchronized PlaybackQueueItem getNextItem() {
        return hasNext() ? mItems.get(mCurrentIndex + 1) : null;
    }

    public synchronized boolean isValidIndex(int index) {
        return index >= 0 && index < mItems.size();
    }

    public synchronized PlaybackQueueItem getItem(int index) {
        if (isValidIndex(index)) {
            return mItems.get(index);
        }
        return null;
    }

    public synchronized void addListener(QueueListener listener) {
        if (listener != null && !mListeners.contains(listener)) {
            mListeners.add(listener);
        }
    }

    public synchronized void removeListener(QueueListener listener) {
        mListeners.remove(listener);
    }

    private void notifyQueueChanged() {
        for (QueueListener l : new ArrayList<>(mListeners)) {
            l.onQueueChanged();
        }
    }

    private void notifyCurrentIndexChanged(int newIndex) {
        for (QueueListener l : new ArrayList<>(mListeners)) {
            l.onCurrentIndexChanged(newIndex);
        }
    }

    public synchronized void clear() {
        mItems.clear();
        mCurrentIndex = -1;
        notifyQueueChanged();
    }
}
