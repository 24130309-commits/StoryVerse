package com.example.storyverse.data.remote.firebase;

import com.example.storyverse.data.local.entity.NotificationEntity;
import com.example.storyverse.utils.Constants;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class NotificationFirestoreDataSource {
    private final FirebaseFirestore firestore = FirebaseFirestore.getInstance();

    public interface Callback {
        void onLoaded(List<NotificationEntity> notifications);
        void onError(Exception error);
    }

    public ListenerRegistration observeNotifications(String userId, Callback callback) {
        return firestore.collection(Constants.COLLECTION_NOTIFICATIONS)
                .whereEqualTo("userId", userId)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        if (callback != null) callback.onError(error);
                        return;
                    }
                    List<NotificationEntity> notifications = new ArrayList<>();
                    if (snapshots != null) {
                        snapshots.getDocuments().forEach(document -> {
                            NotificationEntity item = new NotificationEntity();
                            item.setNotificationId(document.getId());
                            item.setUserId(document.getString("userId"));
                            item.setType(document.getString("type"));
                            item.setTitle(document.getString("title"));
                            item.setMessage(document.getString("message"));
                            item.setReferenceId(document.getString("referenceId"));
                            Boolean isRead = document.getBoolean("isRead");
                            Long createdAt = document.getLong("createdAt");
                            item.setRead(isRead != null && isRead);
                            item.setCreatedAt(createdAt == null ? 0 : createdAt);
                            notifications.add(item);
                        });
                    }
                    notifications.sort((a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                    if (callback != null) callback.onLoaded(notifications);
                });
    }

    public void createNotification(NotificationEntity notification) {
        if (notification == null
                || notification.getUserId() == null
                || notification.getUserId().trim().isEmpty()) {
            return;
        }
        String id = notification.getNotificationId();
        if (id == null || id.trim().isEmpty()) {
            id = UUID.randomUUID().toString();
            notification.setNotificationId(id);
        }

        Map<String, Object> data = new HashMap<>();
        data.put("notificationId", id);
        data.put("userId", notification.getUserId().trim());
        data.put("type", notification.getType() != null ? notification.getType() : "GENERAL");
        data.put("title", notification.getTitle() != null ? notification.getTitle() : "Thông báo");
        data.put("message", notification.getMessage() != null ? notification.getMessage() : "");
        data.put("referenceId", notification.getReferenceId());
        data.put("isRead", notification.isRead());
        data.put("createdAt", notification.getCreatedAt());

        firestore.collection(Constants.COLLECTION_NOTIFICATIONS)
                .document(id)
                .set(data);
    }

    public void markAsRead(String notificationId) {
        if (notificationId == null || notificationId.trim().isEmpty()) {
            return;
        }
        firestore.collection(Constants.COLLECTION_NOTIFICATIONS)
                .document(notificationId.trim())
                .update("isRead", true);
    }

    public void markAllAsRead(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            return;
        }
        firestore.collection(Constants.COLLECTION_NOTIFICATIONS)
                .whereEqualTo("userId", userId.trim())
                .whereEqualTo("isRead", false)
                .get()
                .addOnSuccessListener(snapshots -> {
                    if (snapshots == null || snapshots.isEmpty()) return;
                    WriteBatch batch = firestore.batch();
                    for (DocumentSnapshot doc : snapshots.getDocuments()) {
                        batch.update(doc.getReference(), "isRead", true);
                    }
                    batch.commit();
                });
    }
}
