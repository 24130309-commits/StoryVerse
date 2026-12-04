package com.example.storyverse.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.storyverse.data.local.entity.CategoryEntity;

import java.util.ArrayList;
import java.util.List;

public class CategoryAdapter
        extends RecyclerView.Adapter<CategoryAdapter.CategoryViewHolder> {

    private final List<CategoryEntity> categories = new ArrayList<>();

    @NonNull
    @Override
    public CategoryViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(
                        android.R.layout.simple_list_item_1,
                        parent,
                        false
                );

        return new CategoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull CategoryViewHolder holder,
            int position
    ) {
        CategoryEntity category = categories.get(position);
        holder.title.setText(category.getName());
        holder.itemView.setContentDescription(category.getName());
    }

    @Override
    public int getItemCount() {
        return categories.size();
    }

    public void setCategories(List<CategoryEntity> newCategories) {
        List<CategoryEntity> oldItems = new ArrayList<>(categories);
        List<CategoryEntity> newItems = newCategories == null
                ? new ArrayList<>() : new ArrayList<>(newCategories);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(
                new DiffUtil.Callback() {
                    @Override public int getOldListSize() { return oldItems.size(); }
                    @Override public int getNewListSize() { return newItems.size(); }
                    @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
                        return java.util.Objects.equals(
                                oldItems.get(oldPosition).getCategoryId(),
                                newItems.get(newPosition).getCategoryId());
                    }
                    @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
                        return java.util.Objects.equals(
                                oldItems.get(oldPosition).getName(),
                                newItems.get(newPosition).getName());
                    }
                }
        );
        categories.clear();
        categories.addAll(newItems);
        diff.dispatchUpdatesTo(this);
    }

    public static class CategoryViewHolder
            extends RecyclerView.ViewHolder {

        final TextView title;

        public CategoryViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(android.R.id.text1);
        }
    }
}
