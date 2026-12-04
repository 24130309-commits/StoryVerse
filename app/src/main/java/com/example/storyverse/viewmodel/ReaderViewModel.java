package com.example.storyverse.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.storyverse.data.local.entity.ChapterEntity;
import com.example.storyverse.data.local.entity.ReadingHistoryEntity;
import com.example.storyverse.data.local.entity.ReadingProgressEntity;
import com.example.storyverse.data.repository.ChapterRepository;
import com.example.storyverse.data.repository.ReadingRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class ReaderViewModel extends AndroidViewModel {

    private final ChapterRepository chapterRepository;
    private final ReadingRepository readingRepository;

    private final ExecutorService executorService =
            Executors.newSingleThreadExecutor();

    private final AtomicInteger chapterRequestId = new AtomicInteger(0);

    private final MutableLiveData<List<ChapterEntity>> chapters =
            new MutableLiveData<>(new ArrayList<>());

    private final MutableLiveData<ChapterEntity> currentChapter =
            new MutableLiveData<>();

    private final MutableLiveData<ReadingProgressEntity> readingProgress =
            new MutableLiveData<>();

    private final MutableLiveData<Boolean> loading =
            new MutableLiveData<>(false);

    private final MutableLiveData<Boolean> progressLoading =
            new MutableLiveData<>(false);

    private final MutableLiveData<Boolean> emptyState =
            new MutableLiveData<>(false);

    private final MutableLiveData<Boolean> previewOnly =
            new MutableLiveData<>(false);

    private final MutableLiveData<String> error =
            new MutableLiveData<>();

    private final MutableLiveData<String> chapterError =
            new MutableLiveData<>();

    private volatile String currentStoryId;
    private volatile String currentProgressUserId;

    public ReaderViewModel(@NonNull Application application) {
        super(application);

        chapterRepository = new ChapterRepository(application);
        readingRepository = new ReadingRepository(application);
    }

    public LiveData<List<ChapterEntity>> getChapters() {
        return chapters;
    }

    public LiveData<ChapterEntity> getCurrentChapter() {
        return currentChapter;
    }

    public LiveData<ReadingProgressEntity> getReadingProgress() {
        return readingProgress;
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<Boolean> getProgressLoading() {
        return progressLoading;
    }

    public LiveData<Boolean> getEmptyState() {
        return emptyState;
    }

    public LiveData<Boolean> getPreviewOnly() {
        return previewOnly;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<String> getChapterError() {
        return chapterError;
    }

    public void setCurrentChapter(ChapterEntity chapter) {
        currentChapter.setValue(chapter);
    }

    public void setReadingProgress(ReadingProgressEntity progress) {
        readingProgress.setValue(progress);
    }

    public void loadChapters(String storyId) {
        loadChapters(storyId, false);
    }

    private void loadChapters(String storyId, boolean forceRefresh) {

        if (!isValidId(storyId)) {
            loading.setValue(false);
            emptyState.setValue(false);
            chapterError.setValue("Không tìm thấy mã truyện hợp lệ.");
            return;
        }

        currentStoryId = storyId.trim();
        currentProgressUserId = null;

        int requestId = chapterRequestId.incrementAndGet();

        chapters.setValue(new ArrayList<>());
        currentChapter.setValue(null);
        readingProgress.setValue(null);

        loading.setValue(true);
        progressLoading.setValue(false);
        emptyState.setValue(false);
        chapterError.setValue(null);
        error.setValue(null);

        chapterRepository.getChaptersFromCacheOrFirestore(
                currentStoryId,
                forceRefresh,
                new ChapterRepository.RepositoryCallback<List<ChapterEntity>>() {

                    @Override
                    public void onSuccess(List<ChapterEntity> result) {

                        if (!isCurrentRequest(
                                currentStoryId,
                                requestId
                        )) {
                            return;
                        }

                        List<ChapterEntity> safeResult =
                                result != null
                                        ? new ArrayList<>(result)
                                        : new ArrayList<>();

                        chapters.postValue(safeResult);

                        previewOnly.postValue(
                                chapterRepository.isPreviewOnly(
                                        currentStoryId
                                )
                        );

                        loading.postValue(false);

                        emptyState.postValue(safeResult.isEmpty());
                        chapterError.postValue(null);
                    }

                    @Override
                    public void onError(Exception e) {

                        if (!isCurrentRequest(
                                currentStoryId,
                                requestId
                        )) {
                            return;
                        }

                        loading.postValue(false);
                        emptyState.postValue(false);

                        chapterError.postValue(
                                getErrorMessage(
                                        e,
                                        "Không thể tải danh sách chương. Vui lòng thử lại."
                                )
                        );
                    }
                }
        );
    }

    public void retryLoadChapters() {
        if (isValidId(currentStoryId)) {
            loadChapters(currentStoryId, true);
        }
    }

    /**
     * Chỉ cho phép chọn chương thuộc danh sách chương
     * đã tải của truyện hiện tại.
     */
    public void selectChapter(ChapterEntity chapter) {

        if (chapter == null
                || !isValidId(chapter.getChapterId())) {

            error.setValue("Chương không hợp lệ.");
            return;
        }

        List<ChapterEntity> chapterList = chapters.getValue();

        if (chapterList == null || chapterList.isEmpty()) {
            error.setValue("Danh sách chương chưa được tải.");
            return;
        }

        int index = findChapterIndex(
                chapterList,
                chapter.getChapterId()
        );

        if (index < 0) {
            error.setValue(
                    "Chương không thuộc truyện đang đọc."
            );
            return;
        }

        ChapterEntity verifiedChapter = chapterList.get(index);

        if (!isValidId(verifiedChapter.getStoryId())
                || !verifiedChapter.getStoryId().equals(
                currentStoryId
        )) {

            error.setValue(
                    "Dữ liệu chương không khớp với truyện hiện tại."
            );
            return;
        }

        currentChapter.setValue(verifiedChapter);
        error.setValue(null);
    }

    private int findChapterIndex(
            List<ChapterEntity> chapterList,
            String chapterId
    ) {

        if (chapterList == null || chapterId == null) {
            return -1;
        }

        for (int i = 0; i < chapterList.size(); i++) {

            ChapterEntity chapter = chapterList.get(i);

            if (chapter != null
                    && chapterId.equals(chapter.getChapterId())) {
                return i;
            }
        }

        return -1;
    }

    public void nextChapter() {

        List<ChapterEntity> chapterList = chapters.getValue();
        ChapterEntity current = currentChapter.getValue();

        if (chapterList == null || chapterList.isEmpty()) {
            error.setValue("Danh sách chương hiện không có dữ liệu.");
            return;
        }

        if (current == null) {
            selectChapter(chapterList.get(0));
            return;
        }

        int currentIndex = findChapterIndex(
                chapterList,
                current.getChapterId()
        );

        if (currentIndex < 0) {
            error.setValue("Không tìm thấy chương hiện tại.");
            return;
        }

        if (currentIndex < chapterList.size() - 1) {
            selectChapter(chapterList.get(currentIndex + 1));
        }
    }

    public void previousChapter() {

        List<ChapterEntity> chapterList = chapters.getValue();
        ChapterEntity current = currentChapter.getValue();

        if (chapterList == null || chapterList.isEmpty()) {
            error.setValue("Danh sách chương hiện không có dữ liệu.");
            return;
        }

        if (current == null) {
            selectChapter(chapterList.get(0));
            return;
        }

        int currentIndex = findChapterIndex(
                chapterList,
                current.getChapterId()
        );

        if (currentIndex < 0) {
            error.setValue("Không tìm thấy chương hiện tại.");
            return;
        }

        if (currentIndex > 0) {
            selectChapter(chapterList.get(currentIndex - 1));
        }
    }

    public void saveProgress(ReadingProgressEntity progress) {

        if (progress == null) {
            return;
        }

        if (!isValidId(progress.getUserId())
                || !isValidId(progress.getStoryId())
                || !isValidId(progress.getChapterId())) {

            error.postValue("Thông tin tiến độ đọc không hợp lệ.");
            return;
        }

        executorService.execute(() -> {

            try {

                readingRepository.saveProgress(progress);

                if (progress.getStoryId().equals(currentStoryId)
                        && progress.getUserId().equals(
                        currentProgressUserId
                )) {

                    readingProgress.postValue(progress);
                }

            } catch (Exception e) {

                error.postValue(
                        getErrorMessage(
                                e,
                                "Không thể lưu tiến độ đọc."
                        )
                );
            }
        });
    }

    public void loadProgress(String userId, String storyId) {

        if (!isValidId(userId) || !isValidId(storyId)) {

            progressLoading.setValue(false);

            error.setValue(
                    "Thông tin người dùng hoặc truyện không hợp lệ."
            );
            return;
        }

        if (!storyId.equals(currentStoryId)) {
            return;
        }

        currentProgressUserId = userId;

        progressLoading.setValue(true);
        readingProgress.setValue(null);

        executorService.execute(() -> {

            try {

                ReadingProgressEntity result =
                        readingRepository.getProgress(
                                userId,
                                storyId
                        );

                if (!isCurrentProgressRequest(
                        userId,
                        storyId
                )) {
                    return;
                }

                readingProgress.postValue(result);
                progressLoading.postValue(false);

            } catch (Exception e) {

                if (!isCurrentProgressRequest(
                        userId,
                        storyId
                )) {
                    return;
                }

                progressLoading.postValue(false);

                error.postValue(
                        getErrorMessage(
                                e,
                                "Không thể tải tiến độ đọc."
                        )
                );
            }
        });
    }

    public void saveHistory(ReadingHistoryEntity history) {

        if (history == null) {
            return;
        }

        if (!isValidId(history.getUserId())
                || !isValidId(history.getStoryId())
                || !isValidId(history.getChapterId())) {

            error.postValue("Thông tin lịch sử đọc không hợp lệ.");
            return;
        }

        executorService.execute(() -> {

            try {

                readingRepository.insertHistory(history);

            } catch (Exception e) {

                error.postValue(
                        getErrorMessage(
                                e,
                                "Không thể lưu lịch sử đọc."
                        )
                );
            }
        });
    }

    private boolean isCurrentRequest(
            String storyId,
            int requestId
    ) {

        return storyId != null
                && storyId.equals(currentStoryId)
                && chapterRequestId.get() == requestId;
    }

    private boolean isCurrentProgressRequest(
            String userId,
            String storyId
    ) {

        return storyId != null
                && userId != null
                && storyId.equals(currentStoryId)
                && userId.equals(currentProgressUserId);
    }

    private boolean isValidId(String id) {
        return id != null && !id.trim().isEmpty();
    }

    private String getErrorMessage(
            Exception e,
            String defaultMessage
    ) {

        return e != null
                && e.getMessage() != null
                && !e.getMessage().trim().isEmpty()
                ? e.getMessage()
                : defaultMessage;
    }

    public void clearError() {
        error.setValue(null);
    }

    public void clearChapterError() {
        chapterError.setValue(null);
    }

    @Override
    protected void onCleared() {

        super.onCleared();

        chapterRequestId.incrementAndGet();
        executorService.shutdown();
    }
}