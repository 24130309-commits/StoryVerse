package com.example.storyverse.ui.story;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.example.storyverse.R;
import com.example.storyverse.adapter.ChapterAdapter;
import com.example.storyverse.data.local.database.StoryVerseDatabase;
import com.example.storyverse.data.local.entity.AuthorEntity;
import com.example.storyverse.data.local.entity.ChapterEntity;
import com.example.storyverse.data.local.entity.FavoriteEntity;
import com.example.storyverse.data.local.entity.StoryEntity;
import com.example.storyverse.data.repository.ChapterRepository;
import com.example.storyverse.data.repository.FavoriteRepository;
import com.example.storyverse.data.repository.StoryRepository;
import com.example.storyverse.utils.UserSessionManager;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class StoryDetailFragment extends Fragment {

    private static final String ARG_STORY_ID = "storyId";
    private static final String ARG_CHAPTER_ID = "chapterId";

    private TextView tvTitle;
    private TextView tvAuthor;
    private TextView tvStatus;
    private TextView tvStats;
    private TextView tvDescription;
    private TextView tvChapterCount;
    private TextView tvChapterAccessNote;
    private TextView tvChapterEmpty;
    private TextView tvChapterError;

    private ImageView ivCover;
    private ProgressBar progressCover;
    private ProgressBar progressChapters;

    private ImageButton btnBack;
    private ImageButton btnFavorite;
    private Button btnReadNow;
    private Button btnOpenDiscussion;

    private RecyclerView rvChapters;

    private StoryRepository storyRepository;
    private FavoriteRepository favoriteRepository;
    private ChapterRepository chapterRepository;

    private ChapterAdapter chapterAdapter;

    private final ExecutorService executorService =
            Executors.newSingleThreadExecutor();

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private String storyId;
    private StoryEntity currentStory;
    private String currentAuthorName;

    private boolean storyRequestedFromRemote = false;
    private boolean gutendaxImportStarted = false;
    private long lastNavigationTime = 0L;

    private boolean isFav = false;
    private boolean isFavoriteRequestRunning = false;

    public static StoryDetailFragment newInstance(String storyId) {
        StoryDetailFragment fragment = new StoryDetailFragment();

        Bundle args = new Bundle();
        args.putString(ARG_STORY_ID, storyId);
        fragment.setArguments(args);

        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(
                R.layout.fragment_story_detail,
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

        storyRepository = new StoryRepository(requireContext());
        favoriteRepository = new FavoriteRepository(requireContext());
        chapterRepository = new ChapterRepository(requireContext());

        if (getArguments() != null) {
            storyId = getArguments().getString(ARG_STORY_ID);
        }

        setupChapterList();
        setupListeners(view);
        tvChapterAccessNote.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(
                        R.id.action_storyDetailFragment_to_loginFragment
                )
        );

        if (storyId == null || storyId.trim().isEmpty()) {
            showError("Không tìm thấy mã truyện.", null);
            btnReadNow.setEnabled(false);
            return;
        }

        loadStoryDetail();
        loadChapters();
        checkFavoriteStatus();
    }

    private void initViews(View view) {
        tvTitle = view.findViewById(R.id.tvStoryTitle);
        tvAuthor = view.findViewById(R.id.tvStoryAuthor);
        tvStatus = view.findViewById(R.id.tvStoryStatus);
        tvStats = view.findViewById(R.id.tvStoryStats);
        tvDescription = view.findViewById(R.id.tvStoryDescription);

        tvChapterCount = view.findViewById(R.id.tvChapterCount);
        tvChapterAccessNote = view.findViewById(R.id.tvChapterAccessNote);
        tvChapterEmpty = view.findViewById(R.id.tvChapterEmpty);
        tvChapterError = view.findViewById(R.id.tvChapterError);

        ivCover = view.findViewById(R.id.ivStoryCover);
        progressCover = view.findViewById(R.id.progressCover);
        progressChapters = view.findViewById(R.id.progressChapters);

        btnBack = view.findViewById(R.id.btnBack);
        btnFavorite = view.findViewById(R.id.btnFavorite);
        btnReadNow = view.findViewById(R.id.btnReadNow);
        btnOpenDiscussion = view.findViewById(R.id.btnOpenDiscussion);

        rvChapters = view.findViewById(R.id.rvChapters);
    }

    private void setupChapterList() {
        rvChapters.setLayoutManager(
                new LinearLayoutManager(requireContext())
        );

        chapterAdapter = new ChapterAdapter(this::openChapter);
        rvChapters.setAdapter(chapterAdapter);
    }

    private void setupListeners(View view) {
        btnBack.setOnClickListener(v -> {
            NavController navController =
                    Navigation.findNavController(view);

            navController.navigateUp();
        });

        btnFavorite.setOnClickListener(v -> toggleFavorite());

        btnReadNow.setOnClickListener(v -> openReader(null));

        btnOpenDiscussion.setOnClickListener(v -> {
            if (storyId == null || storyId.trim().isEmpty()) {
                Snackbar.make(v, "Không tìm thấy mã truyện.", Snackbar.LENGTH_SHORT).show();
                return;
            }
            Bundle arguments = new Bundle();
            arguments.putString(ARG_STORY_ID, storyId);
            Navigation.findNavController(v).navigate(
                    R.id.action_storyDetailFragment_to_communityFragment,
                    arguments
            );
        });

        tvChapterError.setOnClickListener(v -> loadChapters());
    }

    private void loadStoryDetail() {
        executorService.execute(() -> {
            try {
                StoryEntity localStory =
                        storyRepository.getStoryById(storyId);

                String authorName = resolveAuthorName(localStory);

                mainHandler.post(() -> {
                    if (!isAdded() || getView() == null) {
                        return;
                    }

                    if (localStory != null) {
                        bindStoryData(localStory, authorName);
                    } else {
                        fetchStoryFromRemote();
                    }
                });

            } catch (Exception e) {
                mainHandler.post(() -> showError(
                        "Không thể tải thông tin truyện.",
                        this::loadStoryDetail
                ));
            }
        });
    }

    // Truyện chưa có trong Room (mở từ nguồn khác): lấy từ Firestore một lần.
    private void fetchStoryFromRemote() {
        if (storyRequestedFromRemote) {
            showError("Không tìm thấy dữ liệu truyện.", null);
            return;
        }

        storyRequestedFromRemote = true;

        storyRepository.fetchStoryById(
                storyId,
                new StoryRepository.RepositoryCallback<StoryEntity>() {
                    @Override
                    public void onSuccess(StoryEntity result) {
                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        if (result == null) {
                            showError("Không tìm thấy dữ liệu truyện.", null);
                            return;
                        }

                        loadStoryDetail();
                    }

                    @Override
                    public void onError(Exception e) {
                        showError(
                                "Không thể tải thông tin truyện. Kiểm tra kết nối mạng.",
                                () -> {
                                    storyRequestedFromRemote = false;
                                    loadStoryDetail();
                                }
                        );
                    }
                }
        );
    }

    // Tên tác giả lấy từ bảng authors, không hiển thị mã nội bộ.
    private String resolveAuthorName(@Nullable StoryEntity story) {
        if (story == null
                || story.getAuthorId() == null
                || story.getAuthorId().trim().isEmpty()) {
            return null;
        }

        try {
            AuthorEntity author = StoryVerseDatabase
                    .getInstance(requireContext().getApplicationContext())
                    .authorDao()
                    .getAuthorById(story.getAuthorId());

            if (author != null
                    && author.getName() != null
                    && !author.getName().trim().isEmpty()) {
                return author.getName().trim();
            }
        } catch (Exception ignored) {
            // Không có tác giả thì hiển thị "Đang cập nhật".
        }

        return null;
    }

    private void bindStoryData(
            StoryEntity story,
            @Nullable String authorName
    ) {
        currentStory = story;
        currentAuthorName = authorName;

        tvTitle.setText(
                story.getTitle() != null && !story.getTitle().trim().isEmpty()
                        ? story.getTitle()
                        : "Chưa có tên"
        );

        tvAuthor.setText(
                "Tác giả: " + (authorName != null ? authorName : "Đang cập nhật")
        );

        String status = story.getStatus() != null ? story.getStatus() : "Đang phát hành";
        boolean demo = (story.getDataSource() != null
                && story.getDataSource().startsWith("STORYVERSE_MOCK"))
                || "STORYVERSE_MOCK".equals(story.getSource());
        tvStatus.setText(demo ? "BẢN DEMO • " + status : status);

        renderStats(story.getChapterCount());

        tvDescription.setText(
                story.getDescription() != null
                        && !story.getDescription().trim().isEmpty()
                        ? story.getDescription()
                        : "Chưa có mô tả cho truyện này."
        );

        loadCoverImage(story.getCoverUrl());
    }

    private void renderStats(long chapterCount) {
        renderStats(chapterCount, false);
    }

    private void renderStats(long chapterCount, boolean exactCountLoaded) {
        renderStats(chapterCount, exactCountLoaded, false);
    }

    private void renderStats(
            long chapterCount,
            boolean exactCountLoaded,
            boolean previewOnly
    ) {
        if (currentStory == null) {
            return;
        }

        String ratingLabel = currentStory.getRatingCount() > 0
                ? String.format(Locale.getDefault(), "%.1f ★", currentStory.getRatingAverage())
                : "Chưa có đánh giá";

        String chapterLabel = chapterCount > 0
                ? chapterCount + (previewOnly ? " chương xem trước" : " chương")
                : exactCountLoaded ? "0 chương" : "Số chương đang cập nhật";
        tvStats.setText(
                chapterLabel
                        + " • " + ratingLabel
        );
    }

    private void loadCoverImage(String coverUrl) {
        if (coverUrl == null || coverUrl.trim().isEmpty()) {
            progressCover.setVisibility(View.GONE);
            ivCover.setImageResource(
                    android.R.drawable.ic_menu_gallery
            );
            return;
        }

        progressCover.setVisibility(View.VISIBLE);

        Glide.with(this)
                .load(coverUrl.trim())
                .placeholder(android.R.drawable.ic_menu_gallery)
                .error(android.R.drawable.ic_menu_gallery)
                .centerCrop()
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(
                            @Nullable GlideException e,
                            Object model,
                            Target<Drawable> target,
                            boolean isFirstResource
                    ) {
                        if (isAdded() && progressCover != null) {
                            progressCover.setVisibility(View.GONE);
                        }
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(
                            Drawable resource,
                            Object model,
                            Target<Drawable> target,
                            DataSource dataSource,
                            boolean isFirstResource
                    ) {
                        if (isAdded() && progressCover != null) {
                            progressCover.setVisibility(View.GONE);
                        }
                        return false;
                    }
                })
                .into(ivCover);
    }

    private void loadChapters() {
        if (!isAdded() || getView() == null) {
            return;
        }

        progressChapters.setVisibility(View.VISIBLE);
        tvChapterEmpty.setVisibility(View.GONE);
        tvChapterError.setVisibility(View.GONE);
        rvChapters.setVisibility(View.GONE);
        btnReadNow.setEnabled(false);

        chapterRepository.getChaptersFromCacheOrFirestore(
                storyId,
                new ChapterRepository.RepositoryCallback<List<ChapterEntity>>() {
                    @Override
                    public void onSuccess(List<ChapterEntity> result) {
                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        List<ChapterEntity> chapters = result == null
                                ? new ArrayList<>()
                                : new ArrayList<>(result);

                        chapters.sort(Comparator.comparingInt(
                                ChapterEntity::getChapterNumber
                        ));

                        if (chapters.isEmpty() && tryAutoImportGutendax()) {
                            return;
                        }

                        displayChapterList(chapters);
                    }

                    @Override
                    public void onError(Exception e) {
                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        progressChapters.setVisibility(View.GONE);
                        rvChapters.setVisibility(View.GONE);
                        btnReadNow.setEnabled(false);
                        tvChapterError.setVisibility(View.VISIBLE);
                        tvChapterError.setText(
                                "Không thể tải danh sách chương. Nhấn để thử lại."
                        );
                    }
                }
        );
    }

    /**
     * Với truyện Gutendax public-domain, tự tải toàn văn thành một chương
     * khi chưa có chương nào trong Room/Firestore.
     * Không áp dụng cho Google Books, Open Library hoặc nguồn khác.
     */
    private boolean tryAutoImportGutendax() {
        if (gutendaxImportStarted || storyId == null
                || !storyId.startsWith("gutendax_")) {
            return false;
        }

        String bookIdText = storyId.substring("gutendax_".length());
        int bookId;

        try {
            bookId = Integer.parseInt(bookIdText);
        } catch (NumberFormatException e) {
            return false;
        }

        if (bookId <= 0) {
            return false;
        }

        gutendaxImportStarted = true;
        progressChapters.setVisibility(View.VISIBLE);
        tvChapterEmpty.setVisibility(View.GONE);
        tvChapterError.setVisibility(View.GONE);
        rvChapters.setVisibility(View.GONE);
        btnReadNow.setEnabled(false);
        tvChapterCount.setText("Đang tải toàn văn...");
        tvChapterAccessNote.setVisibility(View.GONE);

        String chapterId = "gutendax_" + bookId + "_fulltext";

        chapterRepository.fetchAndSaveGutendexBook(
                bookId,
                storyId,
                chapterId,
                new ChapterRepository.RepositoryCallback<ChapterEntity>() {
                    @Override
                    public void onSuccess(ChapterEntity chapter) {
                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        if (chapter == null) {
                            showGutendaxImportFailure(
                                    "Không nhận được nội dung sách từ nguồn."
                            );
                            return;
                        }

                        List<ChapterEntity> imported = new ArrayList<>();
                        imported.add(chapter);
                        displayChapterList(imported);
                    }

                    @Override
                    public void onError(Exception e) {
                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        // Importer lưu Room trước khi đồng bộ Firestore.
                        // Nếu đồng bộ Firestore lỗi, kiểm tra Room để không báo lỗi
                        // khi nội dung đã được lưu cục bộ thành công.
                        chapterRepository.getChaptersFromCacheOrFirestore(
                                storyId,
                                new ChapterRepository.RepositoryCallback<List<ChapterEntity>>() {
                                    @Override
                                    public void onSuccess(List<ChapterEntity> cached) {
                                        if (!isAdded() || getView() == null) {
                                            return;
                                        }

                                        if (cached != null && !cached.isEmpty()) {
                                            displayChapterList(cached);
                                        } else {
                                            showGutendaxImportFailure(
                                                    "Không thể tải toàn văn. Chạm vào thông báo để thử lại."
                                            );
                                        }
                                    }

                                    @Override
                                    public void onError(Exception cacheError) {
                                        if (!isAdded() || getView() == null) {
                                            return;
                                        }

                                        showGutendaxImportFailure(
                                                "Không thể tải toàn văn. Chạm vào thông báo để thử lại."
                                        );
                                    }
                                }
                        );
                    }
                }
        );

        return true;
    }

    private void showGutendaxImportFailure(String message) {
        if (!isAdded() || getView() == null) {
            return;
        }

        progressChapters.setVisibility(View.GONE);
        rvChapters.setVisibility(View.GONE);
        btnReadNow.setEnabled(false);
        tvChapterCount.setText("0 chương");
        tvChapterEmpty.setText(message);
        tvChapterEmpty.setVisibility(View.VISIBLE);
        tvChapterEmpty.setOnClickListener(v -> {
            gutendaxImportStarted = false;
            loadChapters();
        });
    }

    private void displayChapterList(List<ChapterEntity> chapters) {
        if (!isAdded() || getView() == null) {
            return;
        }

        progressChapters.setVisibility(View.GONE);
        tvChapterEmpty.setVisibility(View.GONE);
        tvChapterEmpty.setOnClickListener(null);

        List<ChapterEntity> safeChapters = chapters == null
                ? new ArrayList<>()
                : new ArrayList<>(chapters);

        safeChapters.sort(Comparator.comparingInt(
                ChapterEntity::getChapterNumber
        ));

        boolean previewOnly = chapterRepository.isPreviewOnly(storyId);

        if (safeChapters.isEmpty()) {
            tvChapterCount.setText("0 chương");
            tvChapterAccessNote.setVisibility(View.GONE);
            renderStats(0, true);
            rvChapters.setVisibility(View.GONE);
            tvChapterEmpty.setText(
                    "Truyện này chưa có chương nào được đăng."
            );
            tvChapterEmpty.setVisibility(View.VISIBLE);
            btnReadNow.setEnabled(false);
            return;
        }

        if (previewOnly) {
            tvChapterCount.setText(safeChapters.size() + " chương xem trước");
            tvChapterAccessNote.setVisibility(View.VISIBLE);
            renderStats(safeChapters.size(), true, true);
        } else {
            tvChapterCount.setText(safeChapters.size() + " chương");
            tvChapterAccessNote.setVisibility(View.GONE);
            renderStats(safeChapters.size(), true);
        }

        rvChapters.setVisibility(View.VISIBLE);
        chapterAdapter.setChapters(safeChapters);
        btnReadNow.setEnabled(true);
    }

    private void openChapter(ChapterEntity chapter) {
        if (chapter == null || chapter.getChapterId() == null) {
            return;
        }

        openReader(chapter.getChapterId());
    }

    private void openReader(@Nullable String chapterId) {
        if (storyId == null || storyId.trim().isEmpty()) {
            return;
        }

        // Chặn nhấn liên tiếp gây điều hướng trùng.
        long now = System.currentTimeMillis();

        if (now - lastNavigationTime < 800L) {
            return;
        }

        lastNavigationTime = now;

        Bundle args = new Bundle();
        args.putString(ARG_STORY_ID, storyId);

        if (chapterId != null && !chapterId.trim().isEmpty()) {
            args.putString(ARG_CHAPTER_ID, chapterId);
        }

        if (currentStory != null) {
            args.putString("storyTitle", currentStory.getTitle());
            args.putString("storyAuthor", currentAuthorName);
            args.putString("storySource", currentStory.getSource());
            args.putString("storySourceUrl", currentStory.getSourceUrl());
            args.putString("storyLicense", currentStory.getLicense());
        }

        NavController navController =
                Navigation.findNavController(requireView());

        navController.navigate(
                R.id.action_storyDetailFragment_to_readerFragment,
                args
        );
    }

    private void checkFavoriteStatus() {
        String userId = getCurrentUserId();

        executorService.execute(() -> {
            try {
                boolean favorite = favoriteRepository.isFavorite(
                        userId,
                        storyId
                );

                mainHandler.post(() -> {
                    if (!isAdded() || getView() == null) {
                        return;
                    }

                    isFav = favorite;
                    updateFavoriteIcon();
                });

            } catch (Exception ignored) {
                // Giữ trạng thái mặc định nếu không kiểm tra được.
            }
        });
    }

    private void toggleFavorite() {
        if (storyId == null || isFavoriteRequestRunning) {
            return;
        }

        isFavoriteRequestRunning = true;
        btnFavorite.setEnabled(false);

        String userId = getCurrentUserId();
        boolean shouldRemove = isFav;

        executorService.execute(() -> {
            try {
                if (shouldRemove) {
                    favoriteRepository.deleteFavorite(
                            userId,
                            storyId
                    );
                } else {
                    FavoriteEntity favorite = new FavoriteEntity(
                            UUID.randomUUID().toString(),
                            userId,
                            storyId,
                            System.currentTimeMillis()
                    );

                    favoriteRepository.insertFavorite(favorite);
                }

                mainHandler.post(() -> {
                    if (!isAdded() || getView() == null) {
                        return;
                    }

                    isFav = !shouldRemove;
                    isFavoriteRequestRunning = false;
                    btnFavorite.setEnabled(true);

                    updateFavoriteIcon();

                    showMessage(
                            isFav
                                    ? "Đã lưu vào thư viện"
                                    : "Đã bỏ khỏi thư viện"
                    );
                });

            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (!isAdded() || getView() == null) {
                        return;
                    }

                    isFavoriteRequestRunning = false;
                    btnFavorite.setEnabled(true);

                    showError(
                            "Không thể cập nhật thư viện.",
                            this::toggleFavorite
                    );
                });
            }
        });
    }

    private void updateFavoriteIcon() {
        if (btnFavorite == null) {
            return;
        }

        btnFavorite.setImageResource(
                isFav
                        ? R.drawable.ic_favorite_filled
                        : R.drawable.ic_favorite_outline
        );

        btnFavorite.setContentDescription(
                isFav ? "Bỏ yêu thích" : "Thêm vào yêu thích"
        );
    }

    private void showMessage(String message) {
        View root = getView();

        if (root == null) {
            return;
        }

        Snackbar.make(root, message, Snackbar.LENGTH_SHORT).show();
    }

    private void showError(String message, @Nullable Runnable retry) {
        View root = getView();

        if (!isAdded() || root == null) {
            return;
        }

        Snackbar snackbar = Snackbar.make(root, message, Snackbar.LENGTH_LONG);

        if (retry != null) {
            snackbar.setAction("Thử lại", v -> retry.run());
        }

        snackbar.show();
    }

    private String getCurrentUserId() {
        return UserSessionManager.getCurrentUserId(
                requireContext()
        );
    }

    @Override
    public void onDestroy() {
        if (ivCover != null) {
            Glide.with(this).clear(ivCover);
        }

        executorService.shutdown();
        mainHandler.removeCallbacksAndMessages(null);

        super.onDestroy();
    }
}
