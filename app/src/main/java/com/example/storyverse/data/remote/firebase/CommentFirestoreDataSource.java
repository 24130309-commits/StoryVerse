package com.example.storyverse.data.remote.firebase;

import com.example.storyverse.data.local.entity.CommentEntity;
import com.example.storyverse.utils.Constants;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CommentFirestoreDataSource {

    private final FirebaseFirestore firestore;

    public CommentFirestoreDataSource() {
        firestore = FirebaseFirestore.getInstance();
    }

    public interface CommentsCallback {
        void onLoaded(List<CommentEntity> comments);
        void onError(Exception error);
    }

    public ListenerRegistration observeRootComments(
            String storyId,
            CommentsCallback callback
    ) {
        if (storyId == null || storyId.trim().isEmpty()) {
            if (callback != null) {
                callback.onError(new IllegalArgumentException("Story ID không hợp lệ"));
            }
            return null;
        }

        return firestore.collection(Constants.COLLECTION_COMMENTS)
                .whereEqualTo("storyId", storyId.trim())
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        if (callback != null) callback.onError(error);
                        return;
                    }

                    List<CommentEntity> comments = new ArrayList<>();
                    if (snapshots != null) {
                        for (com.google.firebase.firestore.DocumentSnapshot document : snapshots.getDocuments()) {
                            CommentEntity comment = documentToComment(document);
                            if (comment != null
                                    && comment.getParentCommentId() == null
                                    && (comment.getStatus() == null
                                    || "active".equalsIgnoreCase(comment.getStatus()))) {
                                comments.add(comment);
                            }
                        }
                    }

                    comments.sort((first, second) -> Long.compare(
                            second.getCreatedAt(), first.getCreatedAt()
                    ));

                    if (callback != null) callback.onLoaded(comments);
                });
    }

    public void addComment(CommentEntity comment, FirestoreManager.FirestoreCallback<String> callback) {
        if (comment == null) {
            if (callback != null) callback.onFailure(new IllegalArgumentException("Bình luận không hợp lệ"));
            return;
        }

        String commentId = comment.getCommentId();
        if (commentId == null || commentId.trim().isEmpty()) {
            commentId = firestore.collection(Constants.COLLECTION_COMMENTS).document().getId();
            comment.setCommentId(commentId);
        } else {
            commentId = commentId.trim();
        }

        Map<String, Object> data = new HashMap<>();
        data.put("commentId", commentId);
        data.put("userId", comment.getUserId());
        data.put("userName", comment.getUserName());
        data.put("storyId", comment.getStoryId());
        data.put("chapterId", comment.getChapterId());
        data.put("content", comment.getContent());
        data.put("parentCommentId", comment.getParentCommentId());
        data.put("likeCount", comment.getLikeCount());
        data.put("status", comment.getStatus());
        data.put("createdAt", comment.getCreatedAt());
        data.put("updatedAt", comment.getUpdatedAt());

        final String finalCommentId = commentId;
        com.google.firebase.firestore.DocumentReference reference = firestore
                .collection(Constants.COLLECTION_COMMENTS).document(finalCommentId);
        firestore.runTransaction(transaction -> {
                    com.google.firebase.firestore.DocumentSnapshot existing = transaction.get(reference);
                    if (existing.exists()) throw new IllegalStateException("Comment ID đã tồn tại; không ghi đè dữ liệu cũ.");
                    transaction.set(reference, data);
                    return finalCommentId;
                })
                .addOnSuccessListener(createdId -> {
                    if (callback != null) callback.onSuccess(createdId);
                })
                .addOnFailureListener(error -> {
                    if (callback != null) callback.onFailure(error);
                });
    }

    public void getReplies(String parentCommentId, CommentsCallback callback) {
        if (parentCommentId == null || parentCommentId.trim().isEmpty()) {
            if (callback != null) callback.onError(new IllegalArgumentException("Comment ID không hợp lệ"));
            return;
        }
        firestore.collection(Constants.COLLECTION_COMMENTS)
                .whereEqualTo("parentCommentId", parentCommentId.trim())
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<CommentEntity> replies = new ArrayList<>();
                    for (com.google.firebase.firestore.DocumentSnapshot document : snapshot.getDocuments()) {
                        CommentEntity reply = documentToComment(document);
                        if (reply != null && (reply.getStatus() == null
                                || "active".equalsIgnoreCase(reply.getStatus()))) replies.add(reply);
                    }
                    replies.sort((first, second) -> Long.compare(first.getCreatedAt(), second.getCreatedAt()));
                    if (callback != null) callback.onLoaded(replies);
                })
                .addOnFailureListener(error -> { if (callback != null) callback.onError(error); });
    }

    public void toggleLike(String commentId, boolean currentlyLiked,
                           FirestoreManager.FirestoreCallback<Long> callback) {
        if (commentId == null || commentId.trim().isEmpty()) {
            if (callback != null) callback.onFailure(new IllegalArgumentException("Comment ID không hợp lệ"));
            return;
        }
        com.google.firebase.firestore.DocumentReference reference = firestore
                .collection(Constants.COLLECTION_COMMENTS).document(commentId.trim());
        firestore.runTransaction(transaction -> {
            com.google.firebase.firestore.DocumentSnapshot snapshot = transaction.get(reference);
            if (!snapshot.exists()) throw new IllegalStateException("Bình luận không còn tồn tại");
            Long oldValue = snapshot.getLong("likeCount");
            long count = Math.max(0L, oldValue == null ? 0L : oldValue);
            long updated = currentlyLiked ? Math.max(0L, count - 1L) : count + 1L;
            transaction.update(reference, "likeCount", updated,
                    "updatedAt", System.currentTimeMillis());
            return updated;
        }).addOnSuccessListener(count -> { if (callback != null) callback.onSuccess(count); })
                .addOnFailureListener(error -> { if (callback != null) callback.onFailure(error); });
    }

    private CommentEntity documentToComment(com.google.firebase.firestore.DocumentSnapshot document) {
        CommentEntity comment = new CommentEntity();
        comment.setCommentId(document.getId());
        comment.setUserId(document.getString("userId"));
        comment.setUserName(document.getString("userName"));
        comment.setStoryId(document.getString("storyId"));
        comment.setChapterId(document.getString("chapterId"));
        comment.setContent(document.getString("content"));
        comment.setParentCommentId(document.getString("parentCommentId"));
        comment.setStatus(document.getString("status"));

        Long likeCount = document.getLong("likeCount");
        Long createdAt = document.getLong("createdAt");
        Long updatedAt = document.getLong("updatedAt");

        comment.setLikeCount(likeCount == null ? 0 : likeCount);
        comment.setCreatedAt(createdAt == null ? 0 : createdAt);
        comment.setUpdatedAt(updatedAt == null ? 0 : updatedAt);
        return comment;
    }
}
