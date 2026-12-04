package com.example.storyverse.adapter;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.storyverse.R;
import com.example.storyverse.data.local.entity.StoryEntity;
import com.example.storyverse.data.model.Story;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StoryAdapter extends RecyclerView.Adapter<StoryAdapter.StoryViewHolder> {

    public static final int MODE_HORIZONTAL = 0;
    public static final int MODE_VERTICAL = 1;
    public static final int MODE_GRID = 2;

    private final List<StoryEntity> localStories = new ArrayList<>();
    private final List<Story> apiStories = new ArrayList<>();
    private final List<SearchStoryItem> mixedStories = new ArrayList<>();

    private final Map<String, String> authorNames = new HashMap<>();
    private final Map<String, String> storyGenres = new HashMap<>();

    private boolean isApiData = false;
    private boolean isMixedData = false;
    private boolean useHomeLayout = false;
    private int displayMode = MODE_VERTICAL;

    private OnStoryClickListener listener;
    private OnLocalStoryClickListener localClickListener;
    private OnApiStoryItemClickListener apiItemClickListener;

    public interface OnStoryClickListener {
        void onApiStoryClick(Story story);

        void onLocalStoryClick(StoryEntity story);
    }

    public interface OnLocalStoryClickListener {
        void onStoryClick(StoryEntity story);
    }

    public interface OnApiStoryItemClickListener {
        void onStoryClick(Story story);
    }

    public StoryAdapter() {
    }

    // Dùng cho Reader và Search.
    public StoryAdapter(OnStoryClickListener listener) {
        this.listener = listener;
    }

    // Dùng cho Home và Explore.
    public StoryAdapter(
            int displayMode,
            OnLocalStoryClickListener listener
    ) {
        this.displayMode = displayMode;
        this.localClickListener = listener;
        this.useHomeLayout = true;
    }

    // Dùng cho luồng tìm kiếm cũ nhận danh sách Story.
    public StoryAdapter(
            Context context,
            List<Story> filteredStories,
            OnApiStoryItemClickListener listener
    ) {
        this.apiItemClickListener = listener;

        if (filteredStories != null) {
            apiStories.addAll(filteredStories);
        }

        isApiData = true;
    }

    public void setOnStoryClickListener(OnStoryClickListener listener) {
        this.listener = listener;
    }

    public void setLocalStoryClickListener(
            OnLocalStoryClickListener listener
    ) {
        this.localClickListener = listener;
    }

    public void setApiStoryItemClickListener(
            OnApiStoryItemClickListener listener
    ) {
        this.apiItemClickListener = listener;
    }

    public void setLocalMetadata(
            Map<String, String> authors,
            Map<String, String> genres
    ) {
        authorNames.clear();
        storyGenres.clear();

        if (authors != null) {
            authorNames.putAll(authors);
        }

        if (genres != null) {
            storyGenres.putAll(genres);
        }

        if (!isApiData && !isMixedData && !localStories.isEmpty()) {
            notifyItemRangeChanged(0, localStories.size(), "metadata");
        }
    }

    @NonNull
    @Override
    public StoryViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        int layoutRes;

        if (!useHomeLayout) {
            layoutRes = R.layout.item_story;
        } else if (displayMode == MODE_HORIZONTAL) {
            layoutRes = R.layout.item_story_featured;
        } else if (displayMode == MODE_GRID) {
            layoutRes = R.layout.item_story_grid;
        } else {
            layoutRes = R.layout.item_story_vertical;
        }

        View view = LayoutInflater.from(parent.getContext())
                .inflate(layoutRes, parent, false);

        return new StoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull StoryViewHolder holder,
            int position
    ) {
        if (isMixedData) {
            if (position < 0 || position >= mixedStories.size()) return;
            SearchStoryItem item = mixedStories.get(position);
            if (item.localStory != null) {
                bindLocalStory(holder, item.localStory);
            } else if (item.apiStory != null) {
                bindApiStory(holder, item.apiStory);
            }
        } else if (isApiData) {
            if (position < 0 || position >= apiStories.size()) {
                return;
            }

            bindApiStory(holder, apiStories.get(position));

        } else {
            if (position < 0 || position >= localStories.size()) {
                return;
            }

            bindLocalStory(holder, localStories.get(position));
        }
    }

    private void bindApiStory(
            StoryViewHolder holder,
            Story story
    ) {
        if (story == null) {
            return;
        }

        loadCover(holder.ivCover, story.getCoverUrl());

        setText(holder.tvTitle, story.getTitle());

        if (useHomeLayout) {
            String category = story.getCategory();

            if (category == null || category.trim().isEmpty()) {
                category = getFirstCategory(story.getCategories());
            }

            setText(holder.tvGenre, category);
            setText(holder.tvAuthor, story.getAuthor());
            setText(holder.tvDescription, story.getDescription());
            setText(holder.tvStats, "");

        } else {
            setText(holder.tvTitle, story.getTitle());
            setText(holder.tvAuthor, story.getAuthor());
            setText(holder.tvDescription, story.getDescription());
            setText(holder.tvSource, story.getSource());
        }

        holder.itemView.setContentDescription(story.getTitle());

        holder.itemView.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();

            if (currentPosition == RecyclerView.NO_POSITION) {
                return;
            }

            if (apiItemClickListener != null) {
                apiItemClickListener.onStoryClick(story);
            }

            if (listener != null) {
                listener.onApiStoryClick(story);
            }
        });
    }

    private void bindLocalStory(
            StoryViewHolder holder,
            StoryEntity story
    ) {
        if (story == null) {
            return;
        }

        loadCover(holder.ivCover, story.getCoverUrl());

        String storyId = story.getStoryId();

        String authorName = authorNames.get(story.getAuthorId());

        if (authorName == null || authorName.trim().isEmpty()) {
            authorName = "Đang cập nhật";
        }

        String genre = storyGenres.get(storyId);

        if (genre == null || genre.trim().isEmpty()) {
            genre = "Chưa phân loại";
        }

        setText(holder.tvTitle, story.getTitle());

        if (useHomeLayout) {
            setText(holder.tvGenre, genre);
            setText(holder.tvAuthor, authorName);
            setText(holder.tvDescription, story.getDescription());

            String chapterSummary = story.getChapterCount() > 0
                    ? story.getChapterCount() + " chương"
                    : "Chương đang cập nhật";
            String stats = story.getViewCount()
                    + " lượt xem • "
                    + chapterSummary;

            setText(holder.tvStats, stats);

        } else {
            setText(holder.tvAuthor, authorName);
            setText(holder.tvDescription, story.getDescription());
            setText(holder.tvSource, story.getSource());
        }

        holder.itemView.setContentDescription(story.getTitle());

        holder.itemView.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();

            if (currentPosition == RecyclerView.NO_POSITION) {
                return;
            }

            if (localClickListener != null) {
                localClickListener.onStoryClick(story);
            }

            if (listener != null) {
                listener.onLocalStoryClick(story);
            }
        });
    }

    private String getFirstCategory(List<String> categories) {
        if (categories == null || categories.isEmpty()) {
            return "";
        }

        String category = categories.get(0);

        return category == null ? "" : category;
    }

    private void setText(TextView textView, String value) {
        if (textView != null) {
            textView.setText(
                    value == null || value.trim().isEmpty()
                            ? ""
                            : value
            );
        }
    }

    private void loadCover(ImageView imageView, String imageUrl) {
        if (imageView == null) {
            return;
        }

        Glide.with(imageView)
                .load(imageUrl == null || imageUrl.trim().isEmpty() ? null : imageUrl.trim())
                .placeholder(R.drawable.ic_launcher_background)
                .error(R.drawable.ic_launcher_background)
                .centerCrop()
                .into(imageView);
    }

    @Override
    public int getItemCount() {
        if (isMixedData) return mixedStories.size();
        return isApiData ? apiStories.size() : localStories.size();
    }

    public void setStories(List<StoryEntity> stories) {
        List<StoryEntity> oldStories = isApiData || isMixedData
                ? new ArrayList<>() : new ArrayList<>(localStories);
        List<StoryEntity> newStories = stories == null
                ? new ArrayList<>() : new ArrayList<>(stories);

        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(
                new DiffUtil.Callback() {
                    @Override
                    public int getOldListSize() {
                        return oldStories.size();
                    }

                    @Override
                    public int getNewListSize() {
                        return newStories.size();
                    }

                    @Override
                    public boolean areItemsTheSame(int oldPosition, int newPosition) {
                        return TextUtils.equals(
                                oldStories.get(oldPosition).getStoryId(),
                                newStories.get(newPosition).getStoryId()
                        );
                    }

                    @Override
                    public boolean areContentsTheSame(int oldPosition, int newPosition) {
                        StoryEntity oldStory = oldStories.get(oldPosition);
                        StoryEntity newStory = newStories.get(newPosition);
                        return TextUtils.equals(oldStory.getTitle(), newStory.getTitle())
                                && TextUtils.equals(oldStory.getDescription(), newStory.getDescription())
                                && TextUtils.equals(oldStory.getCoverUrl(), newStory.getCoverUrl())
                                && TextUtils.equals(oldStory.getAuthorId(), newStory.getAuthorId())
                                && TextUtils.equals(oldStory.getStatus(), newStory.getStatus())
                                && oldStory.getViewCount() == newStory.getViewCount()
                                && oldStory.getFavoriteCount() == newStory.getFavoriteCount()
                                && oldStory.getChapterCount() == newStory.getChapterCount()
                                && oldStory.getRatingAverage() == newStory.getRatingAverage()
                                && oldStory.getUpdatedAt() == newStory.getUpdatedAt();
                    }
                }
        );

        isMixedData = false;
        isApiData = false;
        localStories.clear();
        localStories.addAll(newStories);
        diff.dispatchUpdatesTo(this);
    }

    public void setApiStories(List<Story> stories) {
        List<Story> oldItems = isApiData && !isMixedData
                ? new ArrayList<>(apiStories) : new ArrayList<>();
        List<Story> newItems = stories == null
                ? new ArrayList<>() : new ArrayList<>(stories);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(
                new DiffUtil.Callback() {
                    @Override public int getOldListSize() { return oldItems.size(); }
                    @Override public int getNewListSize() { return newItems.size(); }
                    @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
                        return java.util.Objects.equals(
                                oldItems.get(oldPosition).getStoryId(),
                                newItems.get(newPosition).getStoryId());
                    }
                    @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
                        Story oldItem = oldItems.get(oldPosition);
                        Story newItem = newItems.get(newPosition);
                        return java.util.Objects.equals(oldItem.getTitle(), newItem.getTitle())
                                && java.util.Objects.equals(oldItem.getAuthor(), newItem.getAuthor())
                                && java.util.Objects.equals(oldItem.getDescription(), newItem.getDescription())
                                && java.util.Objects.equals(oldItem.getCoverUrl(), newItem.getCoverUrl())
                                && java.util.Objects.equals(oldItem.getCategory(), newItem.getCategory());
                    }
                }
        );
        isMixedData = false;
        isApiData = true;
        apiStories.clear();
        apiStories.addAll(newItems);
        diff.dispatchUpdatesTo(this);
    }

    public void setMixedStories(
            List<StoryEntity> local,
            List<Story> external
    ) {
        List<SearchStoryItem> oldItems = isMixedData
                ? new ArrayList<>(mixedStories) : new ArrayList<>();
        List<SearchStoryItem> newItems = new ArrayList<>();
        if (local != null) {
            for (StoryEntity item : local) {
                if (item != null) newItems.add(new SearchStoryItem(item, null));
            }
        }
        if (external != null) {
            for (Story item : external) {
                if (item != null) newItems.add(new SearchStoryItem(null, item));
            }
        }
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(
                new DiffUtil.Callback() {
                    @Override public int getOldListSize() { return oldItems.size(); }
                    @Override public int getNewListSize() { return newItems.size(); }
                    @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
                        return oldItems.get(oldPosition).key().equals(newItems.get(newPosition).key());
                    }
                    @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
                        return oldItems.get(oldPosition).sameContent(newItems.get(newPosition));
                    }
                }
        );
        isMixedData = true;
        localStories.clear();
        apiStories.clear();
        mixedStories.clear();
        mixedStories.addAll(newItems);
        diff.dispatchUpdatesTo(this);
    }

    private static final class SearchStoryItem {
        final StoryEntity localStory;
        final Story apiStory;

        SearchStoryItem(StoryEntity localStory, Story apiStory) {
            this.localStory = localStory;
            this.apiStory = apiStory;
        }

        String key() {
            if (localStory != null) return "local:" + localStory.getStoryId();
            return "external:" + (apiStory == null ? "" : apiStory.getStoryId());
        }

        boolean sameContent(SearchStoryItem other) {
            if (other == null || (localStory == null) != (other.localStory == null)) return false;
            if (localStory != null) {
                return java.util.Objects.equals(localStory.getTitle(), other.localStory.getTitle())
                        && java.util.Objects.equals(localStory.getDescription(), other.localStory.getDescription())
                        && java.util.Objects.equals(localStory.getCoverUrl(), other.localStory.getCoverUrl());
            }
            return apiStory != null && other.apiStory != null
                    && java.util.Objects.equals(apiStory.getTitle(), other.apiStory.getTitle())
                    && java.util.Objects.equals(apiStory.getAuthor(), other.apiStory.getAuthor())
                    && java.util.Objects.equals(apiStory.getDescription(), other.apiStory.getDescription())
                    && java.util.Objects.equals(apiStory.getCoverUrl(), other.apiStory.getCoverUrl());
        }
    }

    static class StoryViewHolder extends RecyclerView.ViewHolder {

        ImageView ivCover;

        TextView tvTitle;
        TextView tvAuthor;
        TextView tvDescription;
        TextView tvSource;
        TextView tvGenre;
        TextView tvStats;

        StoryViewHolder(@NonNull View itemView) {
            super(itemView);

            ivCover = itemView.findViewById(R.id.iv_story_cover);

            if (ivCover == null) {
                ivCover = itemView.findViewById(R.id.imgStoryCover);
            }

            tvTitle = itemView.findViewById(R.id.tv_story_title);

            if (tvTitle == null) {
                tvTitle = itemView.findViewById(R.id.tvStoryTitle);
            }

            tvAuthor = itemView.findViewById(R.id.tv_story_author);

            if (tvAuthor == null) {
                tvAuthor = itemView.findViewById(R.id.tvStoryAuthor);
            }

            tvDescription = itemView.findViewById(R.id.tv_story_description);

            if (tvDescription == null) {
                tvDescription = itemView.findViewById(R.id.tvStoryDesc);
            }

            tvSource = itemView.findViewById(R.id.tv_story_source);
            tvGenre = itemView.findViewById(R.id.tvStoryGenre);
            tvStats = itemView.findViewById(R.id.tvStoryStats);
        }
    }
}
