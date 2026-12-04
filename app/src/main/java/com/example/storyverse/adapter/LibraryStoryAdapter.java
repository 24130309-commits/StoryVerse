
package com.example.storyverse.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.storyverse.R;
import com.example.storyverse.data.local.entity.ReadingProgressEntity;
import com.example.storyverse.data.local.entity.StoryEntity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class LibraryStoryAdapter
        extends RecyclerView.Adapter<LibraryStoryAdapter.LibraryViewHolder> {

    public static final int MODE_FAVORITES = 0;
    public static final int MODE_READING = 1;
    public static final int MODE_HISTORY = 2;

    private static final int PLACEHOLDER =
            android.R.drawable.ic_menu_gallery;

    private final List<StoryEntity> stories = new ArrayList<>();
    private final OnLibraryItemListener listener;

    private final Map<String, ReadingProgressEntity> readingProgressMap =
            new LinkedHashMap<>();

    private final Map<String, Long> historyReadAtMap =
            new LinkedHashMap<>();

    private int displayMode = MODE_FAVORITES;

    public interface OnLibraryItemListener {
        void onStoryClick(StoryEntity story);

        void onRemoveClick(StoryEntity story);
    }

    public LibraryStoryAdapter(OnLibraryItemListener listener) {
        this.listener = listener;
    }

    public void setStories(List<StoryEntity> newStories) {
        List<StoryEntity> oldItems = new ArrayList<>(stories);
        List<StoryEntity> newItems = newStories == null
                ? new ArrayList<>() : new ArrayList<>(newStories);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(
                new DiffUtil.Callback() {
                    @Override public int getOldListSize() { return oldItems.size(); }
                    @Override public int getNewListSize() { return newItems.size(); }
                    @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
                        return oldItems.get(oldPosition).getStoryId().equals(
                                newItems.get(newPosition).getStoryId());
                    }
                    @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
                        StoryEntity oldItem = oldItems.get(oldPosition);
                        StoryEntity newItem = newItems.get(newPosition);
                        return java.util.Objects.equals(oldItem.getTitle(), newItem.getTitle())
                                && java.util.Objects.equals(oldItem.getDescription(), newItem.getDescription())
                                && java.util.Objects.equals(oldItem.getCoverUrl(), newItem.getCoverUrl())
                                && oldItem.getChapterCount() == newItem.getChapterCount()
                                && oldItem.getRatingAverage() == newItem.getRatingAverage()
                                && oldItem.getViewCount() == newItem.getViewCount();
                    }
                }
        );
        stories.clear();
        stories.addAll(newItems);
        diff.dispatchUpdatesTo(this);
    }

    public void setDisplayMode(int mode) {
        if (displayMode != mode) {
            displayMode = mode;
            notifyItemRangeChanged(0, stories.size(), "displayMode");
        }
    }

    public void setReadingProgressMap(
            Map<String, ReadingProgressEntity> progressMap
    ) {
        readingProgressMap.clear();

        if (progressMap != null) {
            readingProgressMap.putAll(progressMap);
        }

        if (displayMode == MODE_READING) {
            notifyItemRangeChanged(0, stories.size(), "readingProgress");
        }
    }

    public void setHistoryReadAtMap(Map<String, Long> readAtMap) {
        historyReadAtMap.clear();

        if (readAtMap != null) {
            historyReadAtMap.putAll(readAtMap);
        }

        if (displayMode == MODE_HISTORY) {
            notifyItemRangeChanged(0, stories.size(), "historyReadAt");
        }
    }

    @NonNull
    @Override
    public LibraryViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_library_story, parent, false);

        return new LibraryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull LibraryViewHolder holder,
            int position
    ) {
        StoryEntity story = stories.get(position);

        String storyId = story.getStoryId();

        String title = story.getTitle();
        String description = story.getDescription();

        holder.tvTitle.setText(
                title != null && !title.trim().isEmpty()
                        ? title
                        : "Không có tiêu đề"
        );

        holder.tvDescription.setText(
                description != null && !description.trim().isEmpty()
                        ? description
                        : "Chưa có mô tả"
        );

        holder.tvChapters.setText(
                story.getChapterCount() + " chương"
        );

        loadCover(holder.ivCover, story.getCoverUrl());

        holder.tvRating.setVisibility(
                displayMode == MODE_FAVORITES
                        ? View.VISIBLE
                        : View.GONE
        );

        holder.progressReading.setVisibility(View.GONE);
        holder.tvMeta.setVisibility(View.GONE);

        holder.btnRemove.setVisibility(
                displayMode == MODE_FAVORITES
                        ? View.VISIBLE
                        : View.GONE
        );

        switch (displayMode) {
            case MODE_READING:
                bindReadingInfo(holder, storyId);
                break;

            case MODE_HISTORY:
                bindHistoryInfo(holder, storyId);
                break;

            case MODE_FAVORITES:
            default:
                holder.tvRating.setText(
                        String.format(
                                Locale.getDefault(),
                                "★ %.1f · %d đánh giá",
                                story.getRatingAverage(),
                                story.getRatingCount()
                        )
                );
                break;
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onStoryClick(story);
            }
        });

        holder.btnRemove.setOnClickListener(v -> {
            if (listener != null) {
                listener.onRemoveClick(story);
            }
        });
    }

    private void bindReadingInfo(
            LibraryViewHolder holder,
            String storyId
    ) {
        ReadingProgressEntity progress =
                readingProgressMap.get(storyId);

        if (progress == null) {
            holder.tvMeta.setText("Chưa có thông tin tiến độ");
            holder.tvMeta.setVisibility(View.VISIBLE);
            return;
        }

        int percent = Math.round(progress.getProgressPercent());
        percent = Math.max(0, Math.min(100, percent));

        holder.progressReading.setProgress(percent);
        holder.progressReading.setVisibility(View.VISIBLE);

        String progressText = "Đã đọc " + percent + "%";

        long lastReadAt = progress.getLastReadAt();

        if (lastReadAt > 0) {
            progressText += " · " + formatDate(lastReadAt);
        }

        holder.tvMeta.setText(progressText);
        holder.tvMeta.setVisibility(View.VISIBLE);
    }

    private void bindHistoryInfo(
            LibraryViewHolder holder,
            String storyId
    ) {
        Long readAt = historyReadAtMap.get(storyId);

        if (readAt == null || readAt <= 0) {
            holder.tvMeta.setText("Đã có trong lịch sử đọc");
        } else {
            holder.tvMeta.setText(
                    "Đọc gần nhất: " + formatDate(readAt)
            );
        }

        holder.tvMeta.setVisibility(View.VISIBLE);
    }

    private String formatDate(long timestamp) {
        SimpleDateFormat dateFormat = new SimpleDateFormat(
                "dd/MM/yyyy HH:mm",
                Locale.getDefault()
        );

        return dateFormat.format(new Date(timestamp));
    }

    private void loadCover(ImageView imageView, String imageUrl) {
        Glide.with(imageView)
                .load(imageUrl == null || imageUrl.trim().isEmpty() ? null : imageUrl.trim())
                .placeholder(PLACEHOLDER)
                .error(PLACEHOLDER)
                .centerCrop()
                .into(imageView);
    }

    @Override
    public int getItemCount() {
        return stories.size();
    }

    static class LibraryViewHolder extends RecyclerView.ViewHolder {

        final ImageView ivCover;
        final TextView tvTitle;
        final TextView tvDescription;
        final TextView tvChapters;
        final TextView tvRating;
        final TextView tvMeta;
        final ProgressBar progressReading;
        final ImageButton btnRemove;

        LibraryViewHolder(@NonNull View itemView) {
            super(itemView);

            ivCover = itemView.findViewById(R.id.ivItemCover);
            tvTitle = itemView.findViewById(R.id.tvItemTitle);
            tvDescription = itemView.findViewById(R.id.tvItemDescription);
            tvChapters = itemView.findViewById(R.id.tvItemChapters);
            tvRating = itemView.findViewById(R.id.tvItemRating);
            tvMeta = itemView.findViewById(R.id.tvItemMeta);
            progressReading = itemView.findViewById(
                    R.id.progressItemReading
            );
            btnRemove = itemView.findViewById(R.id.btnRemoveFavorite);
        }
    }
}
