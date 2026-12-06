
package com.example.storyverse.ui.explore;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.storyverse.R;
import com.example.storyverse.adapter.StoryAdapter;
import com.example.storyverse.data.local.entity.AuthorEntity;
import com.example.storyverse.data.local.entity.CategoryEntity;
import com.example.storyverse.data.local.entity.StoryEntity;
import com.example.storyverse.data.repository.StoryRepository;
import com.example.storyverse.viewmodel.ExploreViewModel;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

public class ExploreFragment extends Fragment {

    private StoryRepository metadataRepository;
    private int metadataRequest = 0;

    private MaterialCardView cardExploreSearch;

    private TextView tvSeeAllFeatured;
    private TextView tvExploreSectionTitle;
    private TextView tvExploreSort;
    private TextView tvEmptyExplore;

    private RecyclerView rvFeaturedStories;
    private RecyclerView rvExploreStories;

    private ChipGroup chipGroupExploreCategory;
    private Chip chipExploreAll;

    private ProgressBar progressBarExplore;

    private NestedScrollView nestedScrollExplore;

    private StoryAdapter featuredAdapter;
    private StoryAdapter exploreAdapter;

    private ExploreViewModel viewModel;

    private boolean isShowingError = false;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(
                R.layout.fragment_explore,
                container,
                false
        );
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);

        initViews(view);

        viewModel = new ViewModelProvider(this)
                .get(ExploreViewModel.class);
        metadataRepository = new StoryRepository(requireContext());

        setupRecyclerViews();
        setupListeners();
        setupPagination();
        observeViewModel();
    }

    private void initViews(View view) {

        nestedScrollExplore =
                (NestedScrollView) view;

        cardExploreSearch =
                view.findViewById(R.id.cardExploreSearch);

        tvSeeAllFeatured =
                view.findViewById(R.id.tvSeeAllFeatured);

        tvExploreSectionTitle =
                view.findViewById(R.id.tvExploreSectionTitle);

        tvExploreSort =
                view.findViewById(R.id.tvExploreSort);

        tvEmptyExplore =
                view.findViewById(R.id.tvEmptyExplore);

        rvFeaturedStories =
                view.findViewById(R.id.rvFeaturedStories);

        rvExploreStories =
                view.findViewById(R.id.rvExploreStories);

        chipGroupExploreCategory =
                view.findViewById(R.id.chipGroupExploreCategory);

        chipExploreAll =
                view.findViewById(R.id.chipExploreAll);

        progressBarExplore =
                view.findViewById(R.id.progressBarExplore);
    }

    private void setupRecyclerViews() {

        rvFeaturedStories.setLayoutManager(
                new LinearLayoutManager(
                        requireContext(),
                        LinearLayoutManager.HORIZONTAL,
                        false
                )
        );

        featuredAdapter = new StoryAdapter(
                StoryAdapter.MODE_HORIZONTAL,
                this::openStoryDetail
        );

        rvFeaturedStories.setAdapter(featuredAdapter);

        rvExploreStories.setLayoutManager(new GridLayoutManager(requireContext(), 2));

        exploreAdapter = new StoryAdapter(
                StoryAdapter.MODE_GRID,
                this::openStoryDetail
        );

        rvExploreStories.setAdapter(exploreAdapter);

        rvFeaturedStories.setNestedScrollingEnabled(false);
        rvExploreStories.setNestedScrollingEnabled(false);
    }

    private void setupListeners() {

        cardExploreSearch.setOnClickListener(
                v -> navigateToSearch()
        );

        tvSeeAllFeatured.setOnClickListener(v -> {

            chipExploreAll.setChecked(true);

            tvExploreSectionTitle.setText(
                    "Danh Sách Truyện"
            );

            tvExploreSort.setText("Phổ biến");

            viewModel.selectCategory("Tất cả");

            viewModel.selectSortType(
                    ExploreViewModel.SORT_POPULAR
            );
        });

        chipGroupExploreCategory.setOnCheckedStateChangeListener(
                (group, checkedIds) -> {

                    if (checkedIds.isEmpty()) {
                        return;
                    }

                    Chip selectedChip =
                            group.findViewById(checkedIds.get(0));

                    if (selectedChip == null) {
                        return;
                    }

                    String category =
                            selectedChip.getText().toString();

                    if ("Tất cả".equalsIgnoreCase(category)) {
                        tvExploreSectionTitle.setText(
                                "Danh Sách Truyện"
                        );
                    } else {
                        tvExploreSectionTitle.setText(
                                "Thể loại: " + category
                        );
                    }

                    viewModel.selectCategory(category);
                }
        );

        tvExploreSort.setOnClickListener(
                this::showSortMenu
        );
    }

    private void loadStoryMetadata(java.util.List<StoryEntity> stories) {
        if (metadataRepository == null || stories == null || stories.isEmpty()) return;
        final int request = ++metadataRequest;
        metadataRepository.getAuthors(new StoryRepository.RepositoryCallback<java.util.List<AuthorEntity>>() {
            @Override public void onSuccess(java.util.List<AuthorEntity> authors) {
                if (!isAdded() || request != metadataRequest) return;
                java.util.Map<String, String> authorNames = new java.util.HashMap<>();
                if (authors != null) for (AuthorEntity author : authors) {
                    if (author != null && author.getAuthorId() != null && author.getName() != null)
                        authorNames.put(author.getAuthorId(), author.getName());
                }
                java.util.Map<String, String> genres = new java.util.HashMap<>();
                int[] completed = {0};
                for (StoryEntity story : stories) {
                    if (story == null || story.getStoryId() == null) { completed[0]++; continue; }
                    metadataRepository.getCategoriesByStoryId(story.getStoryId(),
                            new StoryRepository.RepositoryCallback<java.util.List<CategoryEntity>>() {
                                @Override public void onSuccess(java.util.List<CategoryEntity> categories) {
                                    if (!isAdded() || request != metadataRequest) return;
                                    if (categories != null) {
                                        java.util.List<String> names = new java.util.ArrayList<>();
                                        for (CategoryEntity category : categories) {
                                            if (category != null && category.getName() != null
                                                    && !category.getName().trim().isEmpty()) names.add(category.getName().trim());
                                        }
                                        if (!names.isEmpty()) genres.put(story.getStoryId(), android.text.TextUtils.join(", ", names));
                                    }
                                    if (++completed[0] >= stories.size()) exploreAdapter.setLocalMetadata(authorNames, genres);
                                }
                                @Override public void onError(Exception error) {
                                    if (!isAdded() || request != metadataRequest) return;
                                    if (++completed[0] >= stories.size()) exploreAdapter.setLocalMetadata(authorNames, genres);
                                }
                            });
                }
                if (completed[0] >= stories.size()) exploreAdapter.setLocalMetadata(authorNames, genres);
            }
            @Override public void onError(Exception error) {
                if (isAdded() && request == metadataRequest) exploreAdapter.setLocalMetadata(null, null);
            }
        });
    }

    private void showSortMenu(View anchor) {

        PopupMenu popupMenu = new PopupMenu(
                requireContext(),
                anchor
        );

        popupMenu.getMenu().add(
                0,
                ExploreViewModel.SORT_POPULAR,
                0,
                "Phổ biến"
        );

        popupMenu.getMenu().add(
                0,
                ExploreViewModel.SORT_NEWEST,
                1,
                "Mới nhất"
        );

        popupMenu.getMenu().add(
                0,
                ExploreViewModel.SORT_RATING,
                2,
                "Đánh giá cao"
        );

        popupMenu.setOnMenuItemClickListener(item -> {

            tvExploreSort.setText(item.getTitle());

            viewModel.selectSortType(item.getItemId());

            return true;
        });

        popupMenu.show();
    }

    private void setupPagination() {

        nestedScrollExplore.setOnScrollChangeListener(
                (NestedScrollView.OnScrollChangeListener)
                        (scrollView, scrollX, scrollY,
                         oldScrollX, oldScrollY) -> {

                            View content =
                                    scrollView.getChildAt(0);

                            if (content == null) {
                                return;
                            }

                            int distanceToBottom =
                                    content.getMeasuredHeight()
                                            - scrollView.getHeight()
                                            - scrollY;

                            if (distanceToBottom <= 300) {
                                viewModel.loadNextPage();
                            }
                        }
        );
    }

    private void observeViewModel() {

        viewModel.getIsLoading().observe(
                getViewLifecycleOwner(),
                loading -> {

                    boolean isLoading =
                            Boolean.TRUE.equals(loading);

                    progressBarExplore.setVisibility(
                            isLoading ? View.VISIBLE : View.GONE
                    );
                }
        );

        viewModel.getFeaturedStories().observe(
                getViewLifecycleOwner(),
                stories -> featuredAdapter.setStories(stories)
        );

        viewModel.getCategories().observe(
                getViewLifecycleOwner(),
                this::renderCategoryChips
        );

        viewModel.getExploreStories().observe(
                getViewLifecycleOwner(),
                stories -> {

                    exploreAdapter.setStories(stories);
                    loadStoryMetadata(stories);

                    boolean isEmpty =
                            stories == null || stories.isEmpty();

                    rvExploreStories.setVisibility(
                            isEmpty ? View.GONE : View.VISIBLE
                    );

                    tvEmptyExplore.setVisibility(
                            isEmpty ? View.VISIBLE : View.GONE
                    );
                }
        );

        viewModel.getError().observe(
                getViewLifecycleOwner(),
                message -> {

                    if (message == null || message.trim().isEmpty()) {
                        isShowingError = false;
                        return;
                    }

                    if (!isShowingError && isAdded()) {

                        isShowingError = true;

                        Toast.makeText(
                                requireContext(),
                                message,
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
        );
    }

    private void renderCategoryChips(java.util.List<com.example.storyverse.data.local.entity.CategoryEntity> categories) {
        if (chipGroupExploreCategory == null || !isAdded()) return;
        chipGroupExploreCategory.setOnCheckedStateChangeListener(null);
        chipGroupExploreCategory.removeAllViews();
        chipExploreAll = createCategoryChip("Tất cả");
        chipExploreAll.setId(View.generateViewId());
        chipExploreAll.setChecked(true);
        chipGroupExploreCategory.addView(chipExploreAll);
        if (categories != null) {
            for (com.example.storyverse.data.local.entity.CategoryEntity category : categories) {
                if (category == null || category.getName() == null
                        || category.getName().trim().isEmpty()) continue;
                chipGroupExploreCategory.addView(createCategoryChip(category.getName().trim()));
            }
        }
        chipGroupExploreCategory.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds == null || checkedIds.isEmpty()) return;
            Chip selected = group.findViewById(checkedIds.get(0));
            if (selected == null) return;
            String categoryName = selected.getText().toString();
            tvExploreSectionTitle.setText("Tất cả".equalsIgnoreCase(categoryName)
                    ? "Toàn bộ truyện" : "Thể loại: " + categoryName);
            viewModel.selectCategory(categoryName);
        });
    }

    private Chip createCategoryChip(String name) {
        Chip chip = new Chip(requireContext(), null,
                com.google.android.material.R.attr.chipStyle);
        chip.setId(View.generateViewId());
        chip.setText(name);
        chip.setCheckable(true);
        chip.setClickable(true);
        chip.setEnsureMinTouchTargetSize(true);
        return chip;
    }

    private void navigateToSearch() {

        NavController navController =
                Navigation.findNavController(requireView());

        navController.navigate(
                R.id.action_exploreFragment_to_searchFragment
        );
    }

    private void openStoryDetail(StoryEntity story) {

        if (story == null
                || story.getStoryId() == null
                || story.getStoryId().trim().isEmpty()) {

            Toast.makeText(
                    requireContext(),
                    "Không tìm thấy mã truyện",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        Bundle args = new Bundle();

        args.putString(
                "storyId",
                story.getStoryId()
        );

        NavController navController =
                Navigation.findNavController(requireView());

        navController.navigate(
                R.id.action_exploreFragment_to_storyDetailFragment,
                args
        );
    }
}
