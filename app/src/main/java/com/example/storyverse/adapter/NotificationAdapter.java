package com.example.storyverse.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.storyverse.data.local.entity.NotificationEntity;

import java.util.ArrayList;
import java.util.List;

public class NotificationAdapter
        extends RecyclerView.Adapter<NotificationAdapter.NotificationViewHolder> {

    private final List<NotificationEntity> notifications = new ArrayList<>();

    @NonNull
    @Override
    public NotificationViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(
                        android.R.layout.simple_list_item_1,
                        parent,
                        false
                );

        return new NotificationViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull NotificationViewHolder holder,
            int position
    ) {
        NotificationEntity notification = notifications.get(position);

        String title = notification.getTitle() == null ? "Thông báo" : notification.getTitle();
        String message = notification.getMessage() == null ? "" : notification.getMessage();
        holder.title.setText(message.isEmpty() ? title : title + "\n" + message);
        holder.itemView.setContentDescription(title + ". " + message);
    }

    @Override
    public int getItemCount() {
        return notifications.size();
    }

    public void setNotifications(
            List<NotificationEntity> newNotifications
    ) {
        List<NotificationEntity> oldItems = new ArrayList<>(notifications);
        List<NotificationEntity> newItems = newNotifications == null
                ? new ArrayList<>() : new ArrayList<>(newNotifications);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(
                new DiffUtil.Callback() {
                    @Override public int getOldListSize() { return oldItems.size(); }
                    @Override public int getNewListSize() { return newItems.size(); }
                    @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
                        return java.util.Objects.equals(
                                oldItems.get(oldPosition).getNotificationId(),
                                newItems.get(newPosition).getNotificationId());
                    }
                    @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
                        NotificationEntity oldItem = oldItems.get(oldPosition);
                        NotificationEntity newItem = newItems.get(newPosition);
                        return java.util.Objects.equals(oldItem.getTitle(), newItem.getTitle())
                                && java.util.Objects.equals(oldItem.getMessage(), newItem.getMessage())
                                && oldItem.isRead() == newItem.isRead()
                                && oldItem.getCreatedAt() == newItem.getCreatedAt();
                    }
                }
        );
        notifications.clear();
        notifications.addAll(newItems);
        diff.dispatchUpdatesTo(this);
    }

    public static class NotificationViewHolder
            extends RecyclerView.ViewHolder {

        final TextView title;

        public NotificationViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(android.R.id.text1);
        }
    }
}
