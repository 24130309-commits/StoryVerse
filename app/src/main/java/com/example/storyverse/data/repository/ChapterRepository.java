package com.example.storyverse.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.example.storyverse.data.local.dao.ChapterDao;
import com.example.storyverse.data.local.database.StoryVerseDatabase;
import com.example.storyverse.data.local.entity.ChapterEntity;
import com.example.storyverse.data.local.entity.StoryEntity;
import com.example.storyverse.data.remote.firebase.ChapterFirestoreDataSource;
import com.example.storyverse.data.remote.firebase.FirestoreManager;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class ChapterRepository {

    public static final int GUEST_PREVIEW_CHAPTERS = 3;

    // Bump the namespace once so previews cached by older releases are revalidated.
    private static final String PREF_CHAPTER_SYNC = "chapter_sync_v2";
    private static final String SYNC_FULL = "full";
    private static final String SYNC_PREVIEW = "preview";
    private static final long STALE_AFTER_MS = 12L * 60L * 60L * 1000L;

    private final StoryVerseDatabase database;
    private final SharedPreferences syncPreferences;
    private final ChapterDao chapterDao;
    private final ChapterFirestoreDataSource chapterFirestoreDataSource;

    private final ExecutorService executorService =
            Executors.newSingleThreadExecutor();

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private final OkHttpClient httpClient =
            new OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(120, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .callTimeout(180, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .build();

    public ChapterRepository(Context context) {

        Context appContext = context.getApplicationContext();

        database = StoryVerseDatabase.getInstance(appContext);

        syncPreferences = appContext.getSharedPreferences(
                PREF_CHAPTER_SYNC,
                Context.MODE_PRIVATE
        );

        chapterDao = database.chapterDao();
        chapterFirestoreDataSource = new ChapterFirestoreDataSource();
    }

    public void insertChapter(
            ChapterEntity chapter,
            Runnable onComplete,
            ErrorCallback onError
    ) {

        executorService.execute(() -> {

            try {
                if (chapter == null) {
                    throw new IllegalArgumentException(
                            "Chapter không được null"
                    );
                }

                chapterDao.insertChapter(chapter);
                postComplete(onComplete);

            } catch (Exception e) {
                postError(onError, e);
            }
        });
    }

    public void insertChapters(
            List<ChapterEntity> chapters,
            Runnable onComplete,
            ErrorCallback onError
    ) {

        executorService.execute(() -> {

            try {
                if (chapters == null) {
                    throw new IllegalArgumentException(
                            "Danh sách chapter không được null"
                    );
                }

                if (!chapters.isEmpty()) {
                    chapterDao.insertChapters(chapters);
                }

                postComplete(onComplete);

            } catch (Exception e) {
                postError(onError, e);
            }
        });
    }

    public void getChaptersByStoryId(
            String storyId,
            RepositoryCallback<List<ChapterEntity>> callback
    ) {

        if (!isValidId(storyId)) {
            postError(
                    callback,
                    new IllegalArgumentException("Story ID không hợp lệ")
            );
            return;
        }

        executorService.execute(() -> {

            try {
                List<ChapterEntity> result =
                        chapterDao.getChaptersByStoryId(storyId);

                postSuccess(callback, result);

            } catch (Exception e) {
                postError(callback, e);
            }
        });
    }

    public void getChapterById(
            String chapterId,
            RepositoryCallback<ChapterEntity> callback
    ) {

        if (!isValidId(chapterId)) {
            postError(
                    callback,
                    new IllegalArgumentException("Chapter ID không hợp lệ")
            );
            return;
        }

        executorService.execute(() -> {

            try {
                ChapterEntity result =
                        chapterDao.getChapterById(chapterId);

                postSuccess(callback, result);

            } catch (Exception e) {
                postError(callback, e);
            }
        });
    }

    public void getChapterByNumber(
            String storyId,
            int chapterNumber,
            RepositoryCallback<ChapterEntity> callback
    ) {

        if (!isValidId(storyId) || chapterNumber < 1) {
            postError(
                    callback,
                    new IllegalArgumentException(
                            "Thông tin chương không hợp lệ"
                    )
            );
            return;
        }

        executorService.execute(() -> {

            try {
                ChapterEntity result =
                        chapterDao.getChapterByNumber(
                                storyId,
                                chapterNumber
                        );

                postSuccess(callback, result);

            } catch (Exception e) {
                postError(callback, e);
            }
        });
    }

    public void getChaptersByStoryIdPaged(
            String storyId,
            int limit,
            int offset,
            RepositoryCallback<List<ChapterEntity>> callback
    ) {

        if (!isValidId(storyId)) {
            postError(
                    callback,
                    new IllegalArgumentException("Story ID không hợp lệ")
            );
            return;
        }

        int safeLimit = Math.max(1, Math.min(limit, 100));
        int safeOffset = Math.max(0, offset);

        executorService.execute(() -> {

            try {
                postSuccess(
                        callback,
                        chapterDao.getChaptersByStoryIdPaged(
                                storyId.trim(),
                                safeLimit,
                                safeOffset
                        )
                );

            } catch (Exception error) {
                postError(callback, error);
            }
        });
    }

    public void getNextChapter(
            String storyId,
            int currentChapterNumber,
            RepositoryCallback<ChapterEntity> callback
    ) {

        if (!isValidId(storyId) || currentChapterNumber < 1) {
            postError(
                    callback,
                    new IllegalArgumentException(
                            "Thông tin chương không hợp lệ"
                    )
            );
            return;
        }

        executorService.execute(() -> {

            try {
                postSuccess(
                        callback,
                        chapterDao.getNextChapter(
                                storyId.trim(),
                                currentChapterNumber
                        )
                );

            } catch (Exception error) {
                postError(callback, error);
            }
        });
    }

    public void getPreviousChapter(
            String storyId,
            int currentChapterNumber,
            RepositoryCallback<ChapterEntity> callback
    ) {

        if (!isValidId(storyId) || currentChapterNumber < 1) {
            postError(
                    callback,
                    new IllegalArgumentException(
                            "Thông tin chương không hợp lệ"
                    )
            );
            return;
        }

        executorService.execute(() -> {

            try {
                postSuccess(
                        callback,
                        chapterDao.getPreviousChapter(
                                storyId.trim(),
                                currentChapterNumber
                        )
                );

            } catch (Exception error) {
                postError(callback, error);
            }
        });
    }

    public void isChapterCached(
            String chapterId,
            RepositoryCallback<Boolean> callback
    ) {

        if (!isValidId(chapterId)) {
            postError(
                    callback,
                    new IllegalArgumentException("Chapter ID không hợp lệ")
            );
            return;
        }

        executorService.execute(() -> {

            try {
                boolean result =
                        chapterDao.isChapterCached(chapterId);

                postSuccess(callback, result);

            } catch (Exception e) {
                postError(callback, e);
            }
        });
    }

    public void getChapterCountByStoryId(
            String storyId,
            RepositoryCallback<Integer> callback
    ) {

        if (!isValidId(storyId)) {
            postError(
                    callback,
                    new IllegalArgumentException("Story ID không hợp lệ")
            );
            return;
        }

        executorService.execute(() -> {

            try {
                int result =
                        chapterDao.getChapterCountByStoryId(storyId);

                postSuccess(callback, result);

            } catch (Exception e) {
                postError(callback, e);
            }
        });
    }

    public void fetchAndCacheChapters(
            String storyId,
            Runnable onComplete,
            ErrorCallback onError
    ) {

        if (!isValidId(storyId)) {
            postError(
                    onError,
                    new IllegalArgumentException("Story ID không hợp lệ")
            );
            return;
        }

        fetchFromFirestore(
                storyId.trim(),
                new RepositoryCallback<List<ChapterEntity>>() {

                    @Override
                    public void onSuccess(List<ChapterEntity> result) {
                        postComplete(onComplete);
                    }

                    @Override
                    public void onError(Exception e) {
                        postError(onError, e);
                    }
                }
        );
    }

    public void getChaptersFromCacheOrFirestore(
            String storyId,
            RepositoryCallback<List<ChapterEntity>> callback
    ) {

        getChaptersFromCacheOrFirestore(
                storyId,
                false,
                callback
        );
    }

    public void getChaptersFromCacheOrFirestore(
            String storyId,
            boolean forceRefresh,
            RepositoryCallback<List<ChapterEntity>> callback
    ) {

        if (!isValidId(storyId)) {
            postError(
                    callback,
                    new IllegalArgumentException("Story ID không hợp lệ")
            );
            return;
        }

        final String validStoryId = storyId.trim();

        executorService.execute(() -> {

            List<ChapterEntity> visibleCache = null;

            try {
                visibleCache = normalize(
                        applyAccessRule(
                                chapterDao.getChaptersByStoryId(validStoryId)
                        )
                );

                if (!forceRefresh
                        && !needsRefresh(validStoryId, visibleCache)) {

                    if (isSignedIn()
                            && SYNC_FULL.equals(readSyncLevel(validStoryId))) {
                        database.storyDao().updateChapterCountFromChapters(
                                validStoryId,
                                chapterDao.getChapterCountByStoryId(validStoryId)
                        );
                    }

                    postSuccess(callback, visibleCache);
                    return;
                }

            } catch (Exception e) {
                postError(callback, e);
                return;
            }

            final List<ChapterEntity> fallback = visibleCache;

            fetchFromFirestore(
                    validStoryId,
                    new RepositoryCallback<List<ChapterEntity>>() {

                        @Override
                        public void onSuccess(List<ChapterEntity> result) {
                            postSuccessDirect(callback, result);
                        }

                        @Override
                        public void onError(Exception e) {

                            if (fallback != null && !fallback.isEmpty()) {
                                postSuccessDirect(callback, fallback);
                            } else {
                                postErrorDirect(callback, e);
                            }
                        }
                    }
            );
        });
    }

    public boolean isPreviewOnly(String storyId) {
        return !isSignedIn()
                || !SYNC_FULL.equals(readSyncLevel(storyId));
    }

    private boolean isSignedIn() {
        return FirebaseAuth.getInstance().getCurrentUser() != null;
    }

    private boolean needsRefresh(
            String storyId,
            List<ChapterEntity> visibleCache
    ) {

        if (visibleCache == null || visibleCache.isEmpty()) {
            return true;
        }

        String syncLevel = readSyncLevel(storyId);
        if (!isSignedIn()) {
            if (!SYNC_PREVIEW.equals(syncLevel)) {
                return true;
            }
            long previewSyncTime = syncPreferences.getLong(
                    syncTimeKey(storyId), 0L
            );
            return System.currentTimeMillis() - previewSyncTime > STALE_AFTER_MS;
        }

        if (!SYNC_FULL.equals(syncLevel)) {
            return true;
        }

        long lastSync = syncPreferences.getLong(
                syncTimeKey(storyId),
                0L
        );

        return System.currentTimeMillis() - lastSync > STALE_AFTER_MS;
    }

    private String readSyncLevel(String storyId) {
        return syncPreferences.getString(
                syncLevelKey(storyId),
                ""
        );
    }

    private void markSynced(String storyId, boolean full) {

        syncPreferences.edit()
                .putString(
                        syncLevelKey(storyId),
                        full ? SYNC_FULL : SYNC_PREVIEW
                )
                .putLong(
                        syncTimeKey(storyId),
                        System.currentTimeMillis()
                )
                .apply();
    }

    private String syncLevelKey(String storyId) {
        return "level_" + projectCacheNamespace() + "_" + storyId;
    }

    private String syncTimeKey(String storyId) {
        return "time_" + projectCacheNamespace() + "_" + storyId;
    }

    private String projectCacheNamespace() {
        FirebaseApp app = FirebaseApp.getInstance();
        String projectId = app.getOptions().getProjectId();
        return projectId == null || projectId.trim().isEmpty()
                ? "unknown_project"
                : projectId.trim();
    }

    private List<ChapterEntity> applyAccessRule(
            List<ChapterEntity> chapters
    ) {

        List<ChapterEntity> result = new ArrayList<>();

        if (chapters == null) {
            return result;
        }

        boolean signedIn = isSignedIn();

        for (ChapterEntity chapter : chapters) {

            if (chapter == null) {
                continue;
            }

            if (signedIn
                    || chapter.getChapterNumber()
                    <= GUEST_PREVIEW_CHAPTERS) {

                result.add(chapter);
            }
        }

        return result;
    }

    private List<ChapterEntity> normalize(
            List<ChapterEntity> chapters
    ) {

        Map<Integer, ChapterEntity> byNumber =
                new LinkedHashMap<>();

        if (chapters != null) {

            for (ChapterEntity chapter : chapters) {

                if (chapter == null
                        || chapter.getChapterNumber() < 1
                        || !isValidId(chapter.getChapterId())) {
                    continue;
                }

                ChapterEntity existing =
                        byNumber.get(chapter.getChapterNumber());

                if (existing == null
                        || chapter.getUpdatedAt()
                        >= existing.getUpdatedAt()) {

                    byNumber.put(
                            chapter.getChapterNumber(),
                            chapter
                    );
                }
            }
        }

        List<ChapterEntity> result =
                new ArrayList<>(byNumber.values());

        result.sort((a, b) -> Integer.compare(
                a.getChapterNumber(),
                b.getChapterNumber()
        ));

        return result;
    }

    private void fetchFromFirestore(
            String storyId,
            RepositoryCallback<List<ChapterEntity>> callback
    ) {

        final boolean signedIn = isSignedIn();

        chapterFirestoreDataSource.getChaptersByStoryId(
                storyId,
                new FirestoreManager.FirestoreCallback<List<ChapterEntity>>() {

                    @Override
                    public void onSuccess(List<ChapterEntity> chapters) {

                        executorService.execute(() -> {

                            try {

                                if (chapters == null) {
                                    throw new IllegalStateException(
                                            "Không nhận được danh sách chương từ Firestore"
                                    );
                                }

                                List<ChapterEntity> clean =
                                        normalize(chapters);

                                if (signedIn && clean.isEmpty()) {
                                    StoryEntity story =
                                            database.storyDao().getStoryById(storyId);
                                    if (story != null && story.getChapterCount() > 0) {
                                        throw new IllegalStateException(
                                                "Firestore trả về 0 chương cho truyện có "
                                                        + story.getChapterCount()
                                                        + " chương đã khai báo"
                                        );
                                    }
                                }

                                database.runInTransaction(() -> {
                                    if (!clean.isEmpty()) {
                                        chapterDao.insertChapters(clean);
                                    }

                                    if (signedIn) {
                                        database.storyDao().updateChapterCountFromChapters(
                                                storyId,
                                                clean.size()
                                        );
                                    }
                                });

                                markSynced(storyId, signedIn);

                                if (callback != null) {
                                    callback.onSuccess(
                                            applyAccessRule(clean)
                                    );
                                }

                            } catch (Exception e) {

                                if (callback != null) {
                                    callback.onError(e);
                                }
                            }
                        });
                    }

                    @Override
                    public void onFailure(Exception e) {

                        if (callback != null) {
                            callback.onError(e);
                        }
                    }
                }
        );
    }

    public void saveFullTextChapter(
            String storyId,
            String chapterId,
            String title,
            String content,
            RepositoryCallback<ChapterEntity> callback
    ) {

        if (!isValidId(storyId)
                || !isValidId(chapterId)
                || !isValidId(title)
                || content == null
                || content.trim().isEmpty()) {

            postError(
                    callback,
                    new IllegalArgumentException(
                            "Thông tin toàn văn không hợp lệ"
                    )
            );

            return;
        }

        executorService.execute(() -> {

            try {

                String cleanContent = content.trim();

                int wordCount =
                        cleanContent.split("\\s+").length;

                long currentTime =
                        System.currentTimeMillis();

                ChapterEntity chapter = new ChapterEntity(
                        chapterId,
                        storyId,
                        1,
                        title.trim(),
                        cleanContent,
                        wordCount,
                        0,
                        currentTime,
                        currentTime
                );

                chapterDao.insertChapter(chapter);

                postSuccess(callback, chapter);

            } catch (Exception e) {
                postError(callback, e);
            }
        });
    }

    public void fetchAndSaveWikisourceFullText(
            String storyId,
            String chapterId,
            String wikisourceTitle,
            RepositoryCallback<ChapterEntity> callback
    ) {

        if (!isValidId(storyId)
                || !isValidId(chapterId)
                || !isValidId(wikisourceTitle)) {

            postError(
                    callback,
                    new IllegalArgumentException(
                            "Thông tin tác phẩm không hợp lệ"
                    )
            );

            return;
        }

        WikisourceContentFetcher fetcher =
                new WikisourceContentFetcher();

        fetcher.fetch(
                wikisourceTitle,
                new WikisourceContentFetcher.FetchCallback() {

                    @Override
                    public void onSuccess(
                            String fetchedTitle,
                            String content
                    ) {

                        saveFullTextChapter(
                                storyId,
                                chapterId,
                                fetchedTitle,
                                content,
                                new RepositoryCallback<ChapterEntity>() {

                                    @Override
                                    public void onSuccess(
                                            ChapterEntity chapter
                                    ) {

                                        chapterFirestoreDataSource.saveChapter(
                                                chapter,
                                                new FirestoreManager.FirestoreCallback<Void>() {

                                                    @Override
                                                    public void onSuccess(Void result) {
                                                        postSuccess(
                                                                callback,
                                                                chapter
                                                        );
                                                    }

                                                    @Override
                                                    public void onFailure(Exception e) {
                                                        postError(
                                                                callback,
                                                                e
                                                        );
                                                    }
                                                }
                                        );
                                    }

                                    @Override
                                    public void onError(Exception e) {
                                        postError(callback, e);
                                    }
                                }
                        );
                    }

                    @Override
                    public void onError(String message) {
                        postError(
                                callback,
                                new Exception(message)
                        );
                    }
                }
        );
    }

    public void fetchAndSaveGutendexBook(
            int bookId,
            String storyId,
            String chapterId,
            RepositoryCallback<ChapterEntity> callback
    ) {

        if (bookId <= 0
                || !isValidId(storyId)
                || !isValidId(chapterId)) {

            postError(
                    callback,
                    new IllegalArgumentException(
                            "Thông tin sách không hợp lệ"
                    )
            );

            return;
        }

        executorService.execute(() -> {

            try {

                Request infoRequest = new Request.Builder()
                        .url("https://gutendex.com/books/?ids=" + bookId)
                        .header("User-Agent", "STORYVERSE/1.0")
                        .build();

                String title;
                String downloadUrl = null;

                try (Response response =
                             httpClient.newCall(infoRequest).execute()) {

                    if (!response.isSuccessful()
                            || response.body() == null) {

                        throw new IOException(
                                "Không lấy được thông tin ebook. HTTP "
                                        + response.code()
                        );
                    }

                    JSONObject root =
                            new JSONObject(response.body().string());

                    JSONArray results =
                            root.optJSONArray("results");

                    if (results == null
                            || results.length() == 0) {

                        throw new IOException(
                                "Không tìm thấy ebook ID " + bookId
                        );
                    }

                    JSONObject book =
                            results.getJSONObject(0);

                    if (book.isNull("copyright")
                            || book.optBoolean("copyright", true)) {

                        throw new IOException(
                                "Không nhập toàn văn: nguồn không xác nhận sách thuộc phạm vi công cộng."
                        );
                    }

                    title = book.optString(
                            "title",
                            "Untitled"
                    );

                    JSONObject formats =
                            book.getJSONObject("formats");

                    Iterator<String> keys =
                            formats.keys();

                    while (keys.hasNext()) {

                        String key = keys.next();

                        if (key.startsWith("text/plain")
                                && key.toLowerCase(java.util.Locale.ROOT).contains("utf-8")) {

                            downloadUrl = formats.optString(key);
                            break;
                        }
                    }

                    if (downloadUrl == null) {

                        keys = formats.keys();

                        while (keys.hasNext()) {

                            String key = keys.next();

                            if (key.startsWith("text/plain")) {
                                downloadUrl = formats.optString(key);
                                break;
                            }
                        }
                    }
                }

                if (downloadUrl == null
                        || downloadUrl.isEmpty()) {

                    throw new IOException(
                            "Ebook không có định dạng văn bản phù hợp"
                    );
                }

                Request contentRequest = new Request.Builder()
                        .url(downloadUrl)
                        .header("User-Agent", "STORYVERSE/1.0")
                        .build();

                String content;

                try (Response response =
                             httpClient.newCall(contentRequest).execute()) {

                    if (!response.isSuccessful()
                            || response.body() == null) {

                        throw new IOException(
                                "Không tải được nội dung ebook. HTTP "
                                        + response.code()
                        );
                    }

                    content = response.body().string();
                }

                if (content.trim().isEmpty()) {
                    throw new IOException(
                            "Nội dung ebook trống"
                    );
                }

                LogGutendex("Đã tải nội dung: " + title);
                LogGutendex(
                        "Số ký tự tải được: " + content.length()
                );

                saveFullTextChapter(
                        storyId,
                        chapterId,
                        title,
                        content,
                        new RepositoryCallback<ChapterEntity>() {

                            @Override
                            public void onSuccess(
                                    ChapterEntity chapter
                            ) {

                                chapterFirestoreDataSource.saveChapter(
                                        chapter,
                                        new FirestoreManager.FirestoreCallback<Void>() {

                                            @Override
                                            public void onSuccess(Void result) {
                                                postSuccess(
                                                        callback,
                                                        chapter
                                                );
                                            }

                                            @Override
                                            public void onFailure(Exception e) {
                                                postError(
                                                        callback,
                                                        e
                                                );
                                            }
                                        }
                                );
                            }

                            @Override
                            public void onError(Exception e) {
                                postError(callback, e);
                            }
                        }
                );

            } catch (Exception e) {
                postError(callback, e);
            }
        });
    }

    private void LogGutendex(String message) {
        android.util.Log.d(
                "STORYVERSE_IMPORT",
                message
        );
    }

    public void deleteChapter(
            ChapterEntity chapter,
            Runnable onComplete,
            ErrorCallback onError
    ) {

        executorService.execute(() -> {

            try {

                if (chapter == null) {
                    throw new IllegalArgumentException(
                            "Chapter không được null"
                    );
                }

                chapterDao.deleteChapter(chapter);
                postComplete(onComplete);

            } catch (Exception e) {
                postError(onError, e);
            }
        });
    }

    public void deleteChaptersByStoryId(
            String storyId,
            Runnable onComplete,
            ErrorCallback onError
    ) {

        if (!isValidId(storyId)) {
            postError(
                    onError,
                    new IllegalArgumentException("Story ID không hợp lệ")
            );

            return;
        }

        executorService.execute(() -> {

            try {
                chapterDao.deleteChaptersByStoryId(storyId);
                postComplete(onComplete);

            } catch (Exception e) {
                postError(onError, e);
            }
        });
    }

    public void deleteAllChapters(
            Runnable onComplete,
            ErrorCallback onError
    ) {

        executorService.execute(() -> {

            try {
                chapterDao.deleteAllChapters();
                postComplete(onComplete);

            } catch (Exception e) {
                postError(onError, e);
            }
        });
    }

    private boolean isValidId(String id) {
        return id != null && !id.trim().isEmpty();
    }

    private void postComplete(Runnable callback) {

        if (callback != null) {
            mainHandler.post(callback);
        }
    }

    private <T> void postSuccess(
            RepositoryCallback<T> callback,
            T result
    ) {

        if (callback != null) {
            mainHandler.post(
                    () -> callback.onSuccess(result)
            );
        }
    }

    private void postError(
            ErrorCallback callback,
            Exception error
    ) {

        if (callback != null) {
            mainHandler.post(
                    () -> callback.onError(error)
            );
        }
    }

    private <T> void postSuccessDirect(
            RepositoryCallback<T> callback,
            T result
    ) {
        postSuccess(callback, result);
    }

    private <T> void postErrorDirect(
            RepositoryCallback<T> callback,
            Exception error
    ) {
        postError(callback, error);
    }

    private <T> void postError(
            RepositoryCallback<T> callback,
            Exception error
    ) {

        if (callback != null) {
            mainHandler.post(
                    () -> callback.onError(error)
            );
        }
    }

    public interface RepositoryCallback<T> {
        void onSuccess(T result);
        void onError(Exception e);
    }

    public interface ErrorCallback {
        void onError(Exception e);
    }

}
