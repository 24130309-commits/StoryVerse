package com.example.storyverse.ui.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.navigation.fragment.NavHostFragment;

import com.example.storyverse.BuildConfig;
import com.example.storyverse.R;
import com.example.storyverse.data.local.database.StoryVerseDatabase;
import com.example.storyverse.data.local.entity.AuthorEntity;
import com.example.storyverse.data.local.entity.CategoryEntity;
import com.example.storyverse.data.local.entity.StoryCategoryEntity;
import com.example.storyverse.data.remote.firebase.AiAssistantDataSource;
import com.example.storyverse.data.remote.firebase.LocalGeminiDataSource;
import com.example.storyverse.data.local.entity.ChapterEntity;
import com.example.storyverse.data.local.entity.StoryEntity;
import com.example.storyverse.data.repository.ChapterRepository;
import com.example.storyverse.data.repository.StoryRepository;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.functions.FirebaseFunctionsException;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.UUID;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.text.Normalizer;

public class AiFragment extends Fragment {

    private static final int MAX_CONTEXT_MESSAGES = 12;
    private static final String PREF_AI_HISTORY = "storyverse_ai_history";
    private LinearLayout conversation;
    private ScrollView conversationScroll;
    private TextInputEditText queryInput;
    private MaterialButton sendButton;
    private ProgressBar progressBar;
    private TextView backendStatus;
    private AiAssistantDataSource dataSource;
    private LocalGeminiDataSource localGeminiDataSource;
    private StoryRepository storyRepository;
    private ChapterRepository chapterRepository;
    private StoryVerseDatabase database;
    private final ExecutorService lookupExecutor = Executors.newSingleThreadExecutor();
    private final List<Map<String, String>> messages = new ArrayList<>();
    private boolean requestInFlight;
    private String contextStoryId;
    private String contextChapterId;
    private String contextStoryTitle;

    public AiFragment() {
    }

    @Override
    public View onCreateView(
            LayoutInflater inflater,
            ViewGroup container,
            Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_ai, container, false);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);
        conversation = view.findViewById(R.id.aiConversation);
        conversationScroll = view.findViewById(R.id.scrollAiConversation);
        queryInput = view.findViewById(R.id.etAiQuery);
        sendButton = view.findViewById(R.id.btnAiSearch);
        progressBar = view.findViewById(R.id.progressAiSearch);
        backendStatus = view.findViewById(R.id.tvAiBackendStatus);
        dataSource = new AiAssistantDataSource();
        localGeminiDataSource = new LocalGeminiDataSource();
        storyRepository = new StoryRepository(requireContext());
        chapterRepository = new ChapterRepository(requireContext());
        database = StoryVerseDatabase.getInstance(requireContext().getApplicationContext());
        Bundle arguments = getArguments();
        if (arguments != null) {
            contextStoryId = arguments.getString("storyId");
            contextChapterId = arguments.getString("chapterId");
            contextStoryTitle = arguments.getString("storyTitle");
        }

        view.findViewById(R.id.btnAiBack).setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigateUp());
        sendButton.setOnClickListener(v -> sendMessage());
        queryInput.setOnEditorActionListener((textView, actionId, event) -> {
            boolean sendAction = actionId == EditorInfo.IME_ACTION_SEND;
            boolean enterAction = event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_UP;
            if (sendAction || enterAction) {
                sendMessage();
                return true;
            }
            return false;
        });

        backendStatus.setText(contextStoryTitle == null || contextStoryTitle.trim().isEmpty()
                ? "Sẵn sàng gợi ý và tra cứu truyện phù hợp với yêu cầu của bạn."
                : "Ngữ cảnh đang đọc: " + contextStoryTitle.trim()
                + (contextChapterId == null ? "" : " · chương hiện tại"));
        loadSavedHistory();
    }

    private void sendMessage() {
        if (requestInFlight || queryInput == null) return;
        String text = queryInput.getText() == null
                ? "" : queryInput.getText().toString().trim();
        if (text.isEmpty()) {
            queryInput.setError("Nhập câu hỏi của bạn");
            return;
        }

        queryInput.setText("");
        hideKeyboard();
        recordMessage("user", text);
        appendBubble(text, true, null);

        if (isLocalGeminiEnabled()) {
            answerFromLocalCatalog(text);
            return;
        }

        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            answerFromLocalCatalog(text);
            return;
        }

        requestInFlight = true;
        sendButton.setEnabled(false);
        progressBar.setVisibility(View.VISIBLE);
        backendStatus.setText("Đang tìm ngữ cảnh đã xuất bản và tạo câu trả lời…");

        dataSource.send(new ArrayList<>(messages), contextStoryId, contextChapterId)
                .addOnSuccessListener(result -> {
                    if (!isAdded() || conversation == null) return;
                    requestInFlight = false;
                    sendButton.setEnabled(true);
                    progressBar.setVisibility(View.GONE);

                    Object rawData = result.getData();
                    if (!(rawData instanceof Map)) {
                        showUnavailable();
                        return;
                    }

                    Map<?, ?> data = (Map<?, ?>) rawData;
                    String answer = data.get("reply") instanceof String
                            ? ((String) data.get("reply")).trim() : "";
                    if (answer.isEmpty()) {
                        showUnavailable();
                        return;
                    }

                    recordMessage("assistant", answer);
                    appendBubble(answer, false, readSources(data.get("sources")));
                    backendStatus.setText("Đã nhận câu trả lời generative từ Firebase Functions.");
                })
                .addOnFailureListener(error -> {
                    if (!isAdded() || conversation == null) return;
                    requestInFlight = false;
                    sendButton.setEnabled(true);
                    progressBar.setVisibility(View.GONE);
                    if (error instanceof FirebaseFunctionsException
                            && (((FirebaseFunctionsException) error).getCode() == FirebaseFunctionsException.Code.UNAUTHENTICATED
                            || ((FirebaseFunctionsException) error).getCode() == FirebaseFunctionsException.Code.NOT_FOUND
                            || ((FirebaseFunctionsException) error).getCode() == FirebaseFunctionsException.Code.UNIMPLEMENTED
                            || ((FirebaseFunctionsException) error).getCode() == FirebaseFunctionsException.Code.FAILED_PRECONDITION)) {
                        answerFromLocalCatalog(text);
                    } else {
                        appendBubble(assistantErrorMessage(error), false, null);
                        backendStatus.setText("Trợ lý tạm thời chưa sẵn sàng.");
                    }
                });
    }

    private void answerFromLocalCatalog(String question) {
        if (storyRepository == null) return;
        requestInFlight = true;
        if (sendButton != null) sendButton.setEnabled(false);
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        backendStatus.setText(isLocalGeminiEnabled()
                ? "Đang lấy truyện/chương từ Room để gửi cho Gemini…"
                : "Đang tra cứu catalog demo trong bộ nhớ cục bộ…");
        storyRepository.getPublishedStories(new StoryRepository.RepositoryCallback<List<StoryEntity>>() {
            @Override public void onSuccess(List<StoryEntity> stories) {
                if (!isAdded() || conversation == null) return;
                lookupExecutor.execute(() -> {
                    Map<String, String> authorNames = loadAuthorNameMap();
                    CategoryEntity matchedCategory = findMatchedCategory(question);
                    Set<String> categoryStoryIds = matchedCategory == null
                            ? new HashSet<>()
                            : loadStoryIdsForCategory(matchedCategory.getCategoryId());

                    String normalizedQuestion = normalize(question);
                    List<StoryEntity> rankedMatches = new ArrayList<>();
                    List<Integer> rankedScores = new ArrayList<>();

                    for (StoryEntity story : stories) {
                        if (contextStoryId != null && contextStoryId.equals(story.getStoryId())) {
                            rankedMatches.clear();
                            rankedScores.clear();
                            rankedMatches.add(story);
                            rankedScores.add(Integer.MAX_VALUE);
                            break;
                        }
                        String authorName = authorNames.getOrDefault(story.getAuthorId(), "");
                        String haystack = normalize((story.getTitle() == null ? "" : story.getTitle()) + " "
                                + (story.getDescription() == null ? "" : story.getDescription()) + " "
                                + authorName);
                        int score = categoryStoryIds.contains(story.getStoryId()) ? 10 : 0;
                        for (String term : normalizedQuestion.split("\\s+")) {
                            if (term.length() >= 3 && haystack.contains(term)) score++;
                        }
                        if (score > 0) {
                            insertRanked(rankedMatches, rankedScores, story, score, 4);
                        }
                    }

                    boolean broadRecommendation = normalizedQuestion.contains("goi y")
                            || normalizedQuestion.contains("de xuat")
                            || normalizedQuestion.contains("recommend")
                            || normalizedQuestion.contains("doc gi")
                            || normalizedQuestion.equals("truyen");
                    if (rankedMatches.isEmpty() && broadRecommendation && stories != null) {
                        for (int i = 0; i < stories.size() && i < 4; i++) {
                            rankedMatches.add(stories.get(i));
                            rankedScores.add(0);
                        }
                    }

                    final StoryEntity selectedStory = rankedMatches.isEmpty() ? null : rankedMatches.get(0);
                    final int selectedScore = rankedScores.isEmpty() ? 0 : rankedScores.get(0);
                    final String matchedCategoryName = matchedCategory == null ? null : matchedCategory.getName();
                    final String selectedAuthor = selectedStory == null
                            ? "" : authorNames.getOrDefault(selectedStory.getAuthorId(), "");

                    if (!isAdded()) return;
                    requireActivity().runOnUiThread(() -> {
                        if (!isAdded() || conversation == null) return;
                        if (selectedStory != null && contextChapterId != null
                                && !contextChapterId.trim().isEmpty()) {
                            backendStatus.setText("Đang tra cứu chương đang đọc trong Room…");
                            chapterRepository.getChapterById(contextChapterId,
                                    new ChapterRepository.RepositoryCallback<ChapterEntity>() {
                                        @Override public void onSuccess(ChapterEntity chapter) {
                                            if (!isAdded() || conversation == null) return;
                                            ChapterEntity matchingChapter = chapter != null
                                                    && selectedStory.getStoryId().equals(chapter.getStoryId())
                                                    ? chapter : null;
                                            showLocalCatalogAnswer(selectedStory, selectedAuthor, selectedScore,
                                                    matchingChapter, rankedMatches, authorNames, matchedCategoryName);
                                        }
                                        @Override public void onError(Exception error) {
                                            if (isAdded() && conversation != null) {
                                                showLocalCatalogAnswer(selectedStory, selectedAuthor, selectedScore,
                                                        null, rankedMatches, authorNames, matchedCategoryName);
                                            }
                                        }
                                    });
                            return;
                        }
                        showLocalCatalogAnswer(selectedStory, selectedAuthor, selectedScore,
                                null, rankedMatches, authorNames, matchedCategoryName);
                    });
                });
            }
            @Override public void onError(Exception error) {
                if (!isAdded() || conversation == null) return;
                requestInFlight = false;
                if (sendButton != null) sendButton.setEnabled(true);
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                appendBubble("Hiện chưa có truyện nào được đồng bộ trên thiết bị. Hãy mở trang chủ khi có kết nối mạng rồi thử lại nhé.", false, null);
                backendStatus.setText("Chưa có dữ liệu truyện trên thiết bị.");
            }
        });
    }

    private Map<String, String> loadAuthorNameMap() {
        Map<String, String> map = new HashMap<>();
        if (database == null) return map;
        List<AuthorEntity> authors = database.authorDao().getAllAuthors();
        if (authors != null) {
            for (AuthorEntity author : authors) {
                if (author != null && author.getAuthorId() != null && author.getName() != null) {
                    map.put(author.getAuthorId(), author.getName());
                }
            }
        }
        return map;
    }

    @Nullable
    private CategoryEntity findMatchedCategory(String question) {
        if (database == null || question == null) return null;
        String normalizedQuestion = normalize(question);
        List<CategoryEntity> categories = database.categoryDao().getAllCategories();
        if (categories == null) return null;
        for (CategoryEntity category : categories) {
            if (category == null || category.getName() == null) continue;
            String normalizedCat = normalize(category.getName());
            if (!normalizedCat.isEmpty() && normalizedQuestion.contains(normalizedCat)) {
                return category;
            }
        }
        return null;
    }

    private Set<String> loadStoryIdsForCategory(String categoryId) {
        Set<String> ids = new HashSet<>();
        if (database == null || categoryId == null) return ids;
        List<StoryCategoryEntity> relations = database.storyCategoryDao().getStoriesByCategoryId(categoryId);
        if (relations != null) {
            for (StoryCategoryEntity rel : relations) {
                if (rel != null && rel.getStoryId() != null) ids.add(rel.getStoryId());
            }
        }
        return ids;
    }

    private void insertRanked(
            List<StoryEntity> matches,
            List<Integer> scores,
            StoryEntity story,
            int score,
            int limit
    ) {
        int idx = 0;
        while (idx < scores.size() && scores.get(idx) >= score) {
            idx++;
        }
        if (idx < limit) {
            matches.add(idx, story);
            scores.add(idx, score);
            if (matches.size() > limit) {
                matches.remove(limit);
                scores.remove(limit);
            }
        }
    }

    private void showLocalCatalogAnswer(
            StoryEntity story,
            String authorName,
            int score,
            ChapterEntity chapter,
            List<StoryEntity> rankedMatches,
            Map<String, String> authorNames,
            @Nullable String matchedCategoryName
    ) {
        if (!isAdded() || conversation == null) return;
        if (isLocalGeminiEnabled()) {
            Map<String, String> storyContext = null;
            Map<String, String> chapterContext = null;
            if (story != null) {
                storyContext = new HashMap<>();
                storyContext.put("title", story.getTitle() == null ? "" : story.getTitle());
                storyContext.put("description", story.getDescription() == null ? "" : story.getDescription());
                storyContext.put("author", authorName == null ? "" : authorName);
                storyContext.put("dataSource", story.getDataSource() == null ? "" : story.getDataSource());
            } else if (contextStoryTitle != null) {
                storyContext = new HashMap<>();
                storyContext.put("title", contextStoryTitle);
                storyContext.put("description", "");
                storyContext.put("author", "");
                storyContext.put("dataSource", "");
            }
            if (chapter != null) {
                chapterContext = new HashMap<>();
                chapterContext.put("title", chapter.getTitle() == null ? "" : chapter.getTitle());
                chapterContext.put("content", chapter.getContent() == null ? "" : chapter.getContent());
                chapterContext.put("dataSource", chapter.getDataSource() == null ? "" : chapter.getDataSource());
            }
            final StoryEntity sourceStory = story;
            requestInFlight = true;
            sendButton.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);
            backendStatus.setText("Đang trò chuyện với Gemini qua backend trên máy tính…");
            localGeminiDataSource.send(
                    BuildConfig.STORYVERSE_AI_LOCAL_URL,
                    new ArrayList<>(messages),
                    storyContext,
                    chapterContext,
                    new LocalGeminiDataSource.Callback() {
                        @Override public void onSuccess(@NonNull String reply) {
                            if (!isAdded() || conversation == null) return;
                            requestInFlight = false;
                            sendButton.setEnabled(true);
                            progressBar.setVisibility(View.GONE);
                            recordMessage("assistant", reply);
                            List<StorySource> sources = new ArrayList<>();
                            if (sourceStory != null) {
                                sources.add(new StorySource(sourceStory.getStoryId(), sourceStory.getTitle()));
                            }
                            appendBubble(reply, false, sources);
                            backendStatus.setText("Gemini đã trả lời qua backend cục bộ (API key không nằm trong APK).");
                        }

                        @Override public void onError(@NonNull String message) {
                            if (!isAdded() || conversation == null) return;
                            showCatalogLookupAnswer(sourceStory, score, chapter, rankedMatches,
                                    authorNames, matchedCategoryName,
                                    "Gemini cục bộ chưa sẵn sàng: " + message);
                        }
                    }
            );
            return;
        }
        showCatalogLookupAnswer(story, score, chapter, rankedMatches, authorNames, matchedCategoryName, null);
    }

    private void showCatalogLookupAnswer(
            StoryEntity story,
            int score,
            ChapterEntity chapter,
            List<StoryEntity> rankedMatches,
            Map<String, String> authorNames,
            @Nullable String matchedCategoryName,
            @Nullable String backendFailure
    ) {
        if (!isAdded() || conversation == null) return;
        requestInFlight = false;
        if (sendButton != null) sendButton.setEnabled(true);
        if (progressBar != null) progressBar.setVisibility(View.GONE);
        String answer;
        List<StorySource> sources = new ArrayList<>();
        if (story == null) {
            answer = "Mình chưa tìm thấy truyện khớp với yêu cầu của bạn. Bạn thử nhập tên truyện, tác giả hoặc thể loại (vd: Tiên hiệp, Ngôn tình, Trinh thám) nhé!";
        } else if (contextStoryId == null && rankedMatches != null && rankedMatches.size() > 1) {
            StringBuilder sb = new StringBuilder();
            if (matchedCategoryName != null) {
                sb.append("Dưới đây là các truyện thuộc thể loại ").append(matchedCategoryName).append(" phù hợp với yêu cầu của bạn:\n");
            } else if (score > 0) {
                sb.append("Dưới đây là các truyện phù hợp với yêu cầu của bạn:\n");
            } else {
                sb.append("Dưới đây là một số truyện gợi ý phù hợp với yêu cầu của bạn:\n");
            }
            for (int i = 0; i < rankedMatches.size(); i++) {
                StoryEntity item = rankedMatches.get(i);
                String itemTitle = item.getTitle() == null ? "(chưa có tiêu đề)" : item.getTitle();
                String itemAuthor = authorNames == null ? "" : authorNames.getOrDefault(item.getAuthorId(), "");
                sb.append(i + 1).append(". ").append(itemTitle);
                if (!itemAuthor.isEmpty()) sb.append(" — ").append(itemAuthor);
                sb.append(" (").append(item.getChapterCount()).append(" chương)\n");
                sources.add(new StorySource(item.getStoryId(), itemTitle));
            }
            answer = sb.toString().trim();
        } else {
            String title = story.getTitle() == null ? "(chưa có tiêu đề)" : story.getTitle();
            String description = cleanDescription(story.getDescription());
            String itemAuthor = authorNames == null ? "" : authorNames.getOrDefault(story.getAuthorId(), "");
            answer = (contextStoryId != null && contextStoryId.equals(story.getStoryId())
                    ? "Bạn đang đọc “"
                    : score > 0
                    ? "Truyện phù hợp với yêu cầu của bạn là “"
                    : "Một truyện gợi ý dành cho bạn là “")
                    + title + "”"
                    + (itemAuthor.isEmpty() ? "." : " của tác giả " + itemAuthor + ".");
            if (chapter != null && chapter.getContent() != null
                    && !chapter.getContent().trim().isEmpty()) {
                String excerpt = chapter.getContent().trim();
                if (excerpt.length() > 600) excerpt = excerpt.substring(0, 600).trim() + "…";
                answer += " Trích đoạn từ "
                        + (chapter.getTitle() == null ? "chương hiện tại" : chapter.getTitle())
                        + ": " + excerpt;
            } else if (!description.isEmpty()) {
                answer += " " + description;
            }
            sources.add(new StorySource(story.getStoryId(), title));
        }
        recordMessage("assistant", answer);
        appendBubble(answer, false, sources);
        backendStatus.setText("Đã gợi ý truyện phù hợp với yêu cầu của bạn.");
    }

    private String cleanDescription(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim()
                .replace("Tác phẩm được tạo làm dữ liệu minh họa để nhóm kiểm thử danh mục, tìm kiếm, lọc truyện và chức năng đọc của STORYVERSE.", "")
                .replace("Đây là nội dung hư cấu dùng cho đồ án.", "")
                .trim();
        return cleaned;
    }

    private boolean isLocalGeminiEnabled() {
        return BuildConfig.DEBUG
                && BuildConfig.STORYVERSE_AI_LOCAL_URL != null
                && !BuildConfig.STORYVERSE_AI_LOCAL_URL.trim().isEmpty();
    }

    private String normalize(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .toLowerCase(Locale.ROOT);
        return normalized.replaceAll("[^a-z0-9]+", " ").trim();
    }

    private String assistantErrorMessage(Exception error) {
        if (!(error instanceof FirebaseFunctionsException)) {
            return "Không kết nối được với trợ lý. Hãy thử lại sau.";
        }
        FirebaseFunctionsException.Code code =
                ((FirebaseFunctionsException) error).getCode();
        if (code == FirebaseFunctionsException.Code.NOT_FOUND
                || code == FirebaseFunctionsException.Code.UNIMPLEMENTED) {
            return "Backend hội thoại chưa được triển khai cho Firebase project này.";
        }
        if (code == FirebaseFunctionsException.Code.UNAUTHENTICATED) {
            return "Phiên đăng nhập không hợp lệ. Hãy đăng nhập lại.";
        }
        if (code == FirebaseFunctionsException.Code.FAILED_PRECONDITION) {
            return "Backend chưa được cấu hình đầy đủ để tạo câu trả lời.";
        }
        if (code == FirebaseFunctionsException.Code.PERMISSION_DENIED) {
            return "Firebase từ chối yêu cầu trợ lý. Kiểm tra quyền truy cập rồi thử lại.";
        }
        return "Trợ lý tạm thời không khả dụng. Hãy thử lại sau.";
    }

    private void showUnavailable() {
        requestInFlight = false;
        sendButton.setEnabled(true);
        progressBar.setVisibility(View.GONE);
        appendBubble("Trợ lý chưa trả về câu trả lời hợp lệ. Hãy thử lại.", false, null);
        backendStatus.setText("Trợ lý chưa sẵn sàng.");
    }

    private List<StorySource> readSources(Object value) {
        List<StorySource> sources = new ArrayList<>();
        if (!(value instanceof List)) return sources;
        for (Object item : (List<?>) value) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> source = (Map<?, ?>) item;
            Object storyId = source.get("storyId");
            Object title = source.get("title");
            if (storyId instanceof String && title instanceof String
                    && !((String) storyId).trim().isEmpty()) {
                sources.add(new StorySource((String) storyId, (String) title));
            }
        }
        return sources;
    }

    private void appendBubble(String text, boolean user, List<StorySource> sources) {
        if (conversation == null || getContext() == null) return;
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(user ? android.view.Gravity.END : android.view.Gravity.START);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowParams.topMargin = dp(6);
        rowParams.bottomMargin = dp(6);
        conversation.addView(row, rowParams);

        LinearLayout bubbleContent = new LinearLayout(requireContext());
        bubbleContent.setOrientation(LinearLayout.VERTICAL);

        MaterialCardView card = new MaterialCardView(requireContext());
        card.setRadius(dp(18));
        card.setCardElevation(dp(1));
        card.setCardBackgroundColor(getResources().getColor(
                user ? R.color.primary : R.color.surface,
                requireContext().getTheme()
        ));
        TextView body = new TextView(requireContext());
        body.setText(text);
        body.setTextSize(15);
        body.setLineSpacing(dp(3), 1f);
        body.setTextColor(getResources().getColor(
                user ? R.color.on_primary : R.color.text_primary,
                requireContext().getTheme()
        ));
        body.setPadding(dp(14), dp(11), dp(14), dp(11));
        card.addView(body);
        bubbleContent.addView(card);

        if (sources != null) {
            for (StorySource source : sources) {
                MaterialButton sourceButton = new MaterialButton(
                        requireContext(), null,
                        com.google.android.material.R.attr.materialButtonOutlinedStyle
                );
                sourceButton.setText("Mở truyện: " + source.title);
                sourceButton.setAllCaps(false);
                sourceButton.setOnClickListener(v -> {
                    Bundle arguments = new Bundle();
                    arguments.putString("storyId", source.storyId);
                    Navigation.findNavController(v).navigate(
                            R.id.storyDetailFragment,
                            arguments
                    );
                });
                LinearLayout.LayoutParams sourceParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                sourceParams.topMargin = dp(4);
                bubbleContent.addView(sourceButton, sourceParams);
            }
        }

        int maxWidth = getResources().getDisplayMetrics().widthPixels - dp(64);
        row.addView(bubbleContent, new LinearLayout.LayoutParams(
                maxWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        if (conversationScroll != null) {
            conversationScroll.post(() -> conversationScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void hideKeyboard() {
        if (queryInput == null || getContext() == null) return;
        InputMethodManager manager = (InputMethodManager) requireContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) manager.hideSoftInputFromWindow(queryInput.getWindowToken(), 0);
        queryInput.clearFocus();
    }

    private void trimConversation() {
        while (messages.size() > MAX_CONTEXT_MESSAGES) messages.remove(0);
    }

    private void recordMessage(String role, String content) {
        messages.add(message(role, content));
        trimConversation();
        saveHistoryLocally();
        saveMessageToFirestore(role, content);
    }

    private String historyKey() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String uid = user != null ? user.getUid() : "guest";
        return uid + "_" + conversationDocId();
    }

    private String conversationDocId() {
        return contextStoryId != null && !contextStoryId.trim().isEmpty()
                ? "story_" + contextStoryId.trim()
                : "general";
    }

    private void saveHistoryLocally() {
        if (getContext() == null) return;
        try {
            JSONArray array = new JSONArray();
            for (Map<String, String> item : messages) {
                JSONObject obj = new JSONObject();
                obj.put("role", item.get("role"));
                obj.put("content", item.get("content"));
                array.put(obj);
            }
            SharedPreferences prefs = requireContext().getApplicationContext()
                    .getSharedPreferences(PREF_AI_HISTORY, Context.MODE_PRIVATE);
            prefs.edit().putString(historyKey(), array.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void loadSavedHistory() {
        if (getContext() == null || conversation == null) return;
        messages.clear();
        SharedPreferences prefs = requireContext().getApplicationContext()
                .getSharedPreferences(PREF_AI_HISTORY, Context.MODE_PRIVATE);
        String raw = prefs.getString(historyKey(), "");
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.optJSONObject(i);
                    if (obj == null) continue;
                    String role = obj.optString("role", "");
                    String content = obj.optString("content", "");
                    if (!role.isEmpty() && !content.isEmpty()) {
                        messages.add(message(role, content));
                        appendBubble(content, "user".equals(role), null);
                    }
                }
            } catch (Exception ignored) {
            }
        }

        if (messages.isEmpty()) {
            appendWelcomeBubble();
            loadHistoryFromFirestore();
        }
    }

    private void appendWelcomeBubble() {
        appendBubble(
                contextStoryTitle == null || contextStoryTitle.trim().isEmpty()
                        ? "Xin chào! Tôi có thể gợi ý và tìm truyện theo tên, tác giả hoặc thể loại bạn thích."
                        : "Bạn có thể hỏi bất kỳ điều gì về truyện “" + contextStoryTitle.trim() + "”.",
                false,
                null
        );
    }

    private void saveMessageToFirestore(String role, String content) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String uid = user.getUid();
        String convId = conversationDocId();
        long now = System.currentTimeMillis();

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        Map<String, Object> convData = new HashMap<>();
        convData.put("userId", uid);
        convData.put("storyId", contextStoryId == null ? "" : contextStoryId.trim());
        convData.put("updatedAt", now);

        db.collection("users").document(uid)
                .collection("aiConversations").document(convId)
                .set(convData, SetOptions.merge());

        Map<String, Object> msgData = new HashMap<>();
        msgData.put("role", role);
        msgData.put("content", content);
        msgData.put("createdAt", now);

        db.collection("users").document(uid)
                .collection("aiConversations").document(convId)
                .collection("messages").document(UUID.randomUUID().toString())
                .set(msgData);
    }

    private void loadHistoryFromFirestore() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String uid = user.getUid();
        String convId = conversationDocId();

        FirebaseFirestore.getInstance()
                .collection("users").document(uid)
                .collection("aiConversations").document(convId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(MAX_CONTEXT_MESSAGES)
                .get()
                .addOnSuccessListener(snapshots -> {
                    if (!isAdded() || conversation == null || snapshots == null || snapshots.isEmpty()) {
                        return;
                    }
                    if (!messages.isEmpty()) return;
                    conversation.removeAllViews();
                    for (DocumentSnapshot doc : snapshots.getDocuments()) {
                        String role = doc.getString("role");
                        String content = doc.getString("content");
                        if (role != null && content != null && !content.isEmpty()) {
                            messages.add(message(role, content));
                            appendBubble(content, "user".equals(role), null);
                        }
                    }
                    saveHistoryLocally();
                });
    }

    private static Map<String, String> message(String role, String content) {
        Map<String, String> item = new HashMap<>();
        item.put("role", role);
        item.put("content", content);
        return item;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroyView() {
        conversation = null;
        conversationScroll = null;
        queryInput = null;
        sendButton = null;
        progressBar = null;
        backendStatus = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        lookupExecutor.shutdownNow();
        super.onDestroy();
    }

    private static final class StorySource {
        final String storyId;
        final String title;

        StorySource(String storyId, String title) {
            this.storyId = storyId;
            this.title = title;
        }
    }
}
