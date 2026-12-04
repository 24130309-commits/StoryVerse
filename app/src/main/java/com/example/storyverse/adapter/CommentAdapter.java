package com.example.storyverse.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.storyverse.R;
import com.example.storyverse.data.local.entity.CommentEntity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CommentAdapter
        extends RecyclerView.Adapter<CommentAdapter.CommentViewHolder> {

    public interface InteractionListener {
        void onLike(CommentEntity comment, boolean liked);
        void onReply(CommentEntity comment);
    }

    private final List<CommentEntity> comments = new ArrayList<>();
    private final java.util.Set<String> likedInSession = new java.util.HashSet<>();
    private final java.util.Set<String> pendingLikes = new java.util.HashSet<>();
    private InteractionListener interactionListener;

    public void setInteractionListener(InteractionListener listener) {
        interactionListener = listener;
    }

    @NonNull
    @Override
    public CommentViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_comment, parent, false);
        return new CommentViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull CommentViewHolder holder,
            int position
    ) {
        CommentEntity comment = comments.get(position);

        holder.tvAuthor.setText(
                comment.getUserName() == null || comment.getUserName().trim().isEmpty()
                        ? "Người đọc"
                        : comment.getUserName().trim()
        );
        holder.tvContent.setText(comment.getContent());
        String authorName = comment.getUserName();
        holder.tvAvatar.setText(authorName == null || authorName.trim().isEmpty()
                ? "S" : authorName.trim().substring(0, 1).toUpperCase(Locale.getDefault()));

        if (comment.getCreatedAt() > 0) {
            SimpleDateFormat format = new SimpleDateFormat(
                    "dd/MM/yyyy HH:mm",
                    Locale.getDefault()
            );
            holder.tvTime.setText(format.format(new Date(comment.getCreatedAt())));
        } else {
            holder.tvTime.setText("Vừa xong");
        }

        boolean liked = likedInSession.contains(comment.getCommentId());
        holder.btnLike.setEnabled(!pendingLikes.contains(comment.getCommentId()));
        holder.btnLike.setText((liked ? "Đã thích · " : "Thích · ") + comment.getLikeCount());
        holder.btnLike.setOnClickListener(v -> {
            if (!pendingLikes.add(comment.getCommentId())) return;
            holder.btnLike.setEnabled(false);
            boolean nextLiked = !likedInSession.contains(comment.getCommentId());
            if (interactionListener != null) interactionListener.onLike(comment, nextLiked);
            else cancelLike(comment.getCommentId());
        });
        holder.btnReply.setOnClickListener(v -> {
            if (interactionListener != null) interactionListener.onReply(comment);
        });
    }

    @Override
    public int getItemCount() {
        return comments.size();
    }

    public void setComments(List<CommentEntity> newComments) {
        List<CommentEntity> oldItems = new ArrayList<>(comments);
        List<CommentEntity> newItems = newComments == null
                ? new ArrayList<>() : new ArrayList<>(newComments);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(
                new DiffUtil.Callback() {
                    @Override public int getOldListSize() { return oldItems.size(); }
                    @Override public int getNewListSize() { return newItems.size(); }
                    @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
                        return java.util.Objects.equals(
                                oldItems.get(oldPosition).getCommentId(),
                                newItems.get(newPosition).getCommentId());
                    }
                    @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
                        CommentEntity oldItem = oldItems.get(oldPosition);
                        CommentEntity newItem = newItems.get(newPosition);
                        return java.util.Objects.equals(oldItem.getUserName(), newItem.getUserName())
                                && java.util.Objects.equals(oldItem.getContent(), newItem.getContent())
                                && java.util.Objects.equals(oldItem.getStatus(), newItem.getStatus())
                                && oldItem.getLikeCount() == newItem.getLikeCount()
                                && oldItem.getCreatedAt() == newItem.getCreatedAt();
                    }
                }
        );
        comments.clear();
        comments.addAll(newItems);
        diff.dispatchUpdatesTo(this);
    }

    public void setLikeState(String commentId, boolean liked, long count) {
        pendingLikes.remove(commentId);
        if (liked) likedInSession.add(commentId); else likedInSession.remove(commentId);
        for (int i = 0; i < comments.size(); i++) {
            CommentEntity comment = comments.get(i);
            if (commentId.equals(comment.getCommentId())) {
                comment.setLikeCount(count);
                notifyItemChanged(i, "like");
                return;
            }
        }
    }

    public void cancelLike(String commentId) {
        pendingLikes.remove(commentId);
        for (int i = 0; i < comments.size(); i++) {
            if (commentId.equals(comments.get(i).getCommentId())) {
                notifyItemChanged(i, "like");
                return;
            }
        }
    }

    public static class CommentViewHolder extends RecyclerView.ViewHolder {
        final TextView tvAuthor;
        final TextView tvContent;
        final TextView tvTime;
        final TextView btnLike;
        final TextView btnReply;
        final TextView tvAvatar;

        public CommentViewHolder(@NonNull View itemView) {
            super(itemView);
            tvAuthor = itemView.findViewById(R.id.tvCommentAuthor);
            tvContent = itemView.findViewById(R.id.tvCommentContent);
            tvTime = itemView.findViewById(R.id.tvCommentTime);
            btnLike = itemView.findViewById(R.id.btnCommentLike);
            btnReply = itemView.findViewById(R.id.btnCommentReply);
            tvAvatar = itemView.findViewById(R.id.tvCommentAvatar);
        }
    }
}
