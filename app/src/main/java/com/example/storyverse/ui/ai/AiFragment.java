package com.example.storyverse.ui.ai;

import android.content.Context;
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
import com.google.firebase.functions.FirebaseFunctionsException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.text.Normalizer;

public class AiFragment extends Fragment {

    private static final int MAX_CONTEXT_MESSAGES = 12;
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

        backendStatus.setText(isLocalGeminiEnabled()
                ? "Bản debug dùng backend Gemini cục bộ; cần bật server và API key trong terminal."
                : contextStoryTitle == null || contextStoryTitle.trim().isEmpty()
                ? "AI tạo sinh qua Firebase Functions khi được cấu hình; hiện có chế độ tra cứu catalog demo."
                : "Ngữ cảnh đang đọc: " + contextStoryTitle.trim()
                + (contextChapterId == null ? "" : " · chương hiện tại"));
        appendBubble(
                contextStoryTitle == null || contextStoryTitle.trim().isEmpty()
                        ? "Tôi có thể giúp bạn khám phá catalog truyện STORYVERSE. Khi backend Gemini chưa sẵn sàng, câu trả lời tra cứu sẽ được gắn nhãn rõ ràng."
                        : "Bạn có thể hỏi về “" + contextStoryTitle.trim()
                                + "”. Khi backend Gemini chưa sẵn sàng, câu trả lời tra cứu sẽ được gắn nhãn rõ ràng.",
                false,
                null
        );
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
        messages.add(message("user", text));
        trimConversation();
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

                    messages.add(message("assistant", answer));
                    trimConversation();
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
                StoryEntity best = null;
                int bestScore = 0;
                String normalizedQuestion = normalize(question);
                for (StoryEntity story : stories) {
                    if (contextStoryId != null && contextStoryId.equals(story.getStoryId())) {
                        best = story;
                        bestScore = Integer.MAX_VALUE;
                        break;
                    }
                    String haystack = normalize((story.getTitle() == null ? "" : story.getTitle()) + " "
                            + (story.getDescription() == null ? "" : story.getDescription()));
                    int score = 0;
                    for (String term : normalizedQuestion.split("\\s+")) {
                        if (term.length() >= 3 && haystack.contains(term)) score++;
                    }
                    if (score > bestScore) { best = story; bestScore = score; }
                }
                boolean broadRecommendation = normalizedQuestion.contains("goi y")
                        || normalizedQuestion.contains("de xuat")
                        || normalizedQuestion.contains("recommend")
                        || normalizedQuestion.contains("doc gi")
                        || normalizedQuestion.equals("truyen");
                if (best == null && broadRecommendation && !stories.isEmpty()) best = stories.get(0);
                final StoryEntity selectedStory = best;
                final int selectedScore = bestScore;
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
                                    showLocalCatalogAnswer(selectedStory, selectedScore, matchingChapter);
                                }
                                @Override public void onError(Exception error) {
                                    if (isAdded() && conversation != null) {
                                        showLocalCatalogAnswer(selectedStory, selectedScore, null);
                                    }
                                }
                            });
                    return;
                }
                showLocalCatalogAnswer(selectedStory, selectedScore, null);
            }
            @Override public void onError(Exception error) {
                if (!isAdded() || conversation == null) return;
                requestInFlight = false;
                if (sendButton != null) sendButton.setEnabled(true);
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                appendBubble("[TRA CỨU DEMO] Catalog chưa khả dụng trên thiết bị. Hãy thử lại sau khi đồng bộ truyện.", false, null);
                backendStatus.setText("Catalog cục bộ chưa sẵn sàng.");
            }
        });
    }

    private void showLocalCatalogAnswer(StoryEntity story, int score, ChapterEntity chapter) {
        if (!isAdded() || conversation == null) return;
        if (isLocalGeminiEnabled()) {
            Map<String, String> storyContext = null;
            Map<String, String> chapterContext = null;
            if (story != null) {
                storyContext = new HashMap<>();
                storyContext.put("title", story.getTitle() == null ? "" : story.getTitle());
                storyContext.put("description", story.getDescription() == null ? "" : story.getDescription());
                storyContext.put("author", "");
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
                            messages.add(message("assistant", reply));
                            trimConversation();
                            List<StorySource> sources = new ArrayList<>();
                            if (sourceStory != null) {
                                sources.add(new StorySource(sourceStory.getStoryId(), sourceStory.getTitle()));
                            }
                            appendBubble(reply, false, sources);
                            backendStatus.setText("Gemini đã trả lời qua backend cục bộ (API key không nằm trong APK).");
                        }

                        @Override public void onError(@NonNull String message) {
                            if (!isAdded() || conversation == null) return;
                            showCatalogLookupAnswer(sourceStory, score, chapter,
                                    "Gemini cục bộ chưa sẵn sàng: " + message);
                        }
                    }
            );
            return;
        }
        showCatalogLookupAnswer(story, score, chapter, null);
    }

    private void showCatalogLookupAnswer(
            StoryEntity story,
            int score,
            ChapterEntity chapter,
            @Nullable String backendFailure
    ) {
        if (!isAdded() || conversation == null) return;
        requestInFlight = false;
        if (sendButton != null) sendButton.setEnabled(true);
        if (progressBar != null) progressBar.setVisibility(View.GONE);
        String answer;
        List<StorySource> sources = new ArrayList<>();
        if (story == null) {
            answer = "[TRA CỨU DEMO · không phải AI tạo sinh] Chưa có truyện nào được đồng bộ vào thiết bị. Hãy mở Home khi có kết nối rồi thử lại.";
        } else {
            String title = story.getTitle() == null ? "(chưa có tiêu đề)" : story.getTitle();
            String description = story.getDescription() == null ? "" : story.getDescription().trim();
            answer = "[TRA CỨU DEMO · không phải AI tạo sinh] "
                    + (contextStoryId != null && contextStoryId.equals(story.getStoryId())
                    ? "Bạn đang đọc “" : score > 0 ? "Truyện gần với câu hỏi của bạn là “" : "Một gợi ý trong catalog là “")
                    + title + "”.";
            if (chapter != null && chapter.getContent() != null
                    && !chapter.getContent().trim().isEmpty()) {
                String excerpt = chapter.getContent().trim();
                if (excerpt.length() > 600) excerpt = excerpt.substring(0, 600).trim() + "…";
                answer += " Theo nội dung đã lưu của "
                        + (chapter.getTitle() == null ? "chương hiện tại" : chapter.getTitle())
                        + ": " + excerpt;
            } else if (!description.isEmpty()) {
                answer += " Theo mô tả catalog: " + description;
            }
            sources.add(new StorySource(story.getStoryId(), title));
            if (story.getDataSource() != null
                    && story.getDataSource().startsWith("STORYVERSE_MOCK")) {
                answer += " Đây là nội dung hư cấu dùng cho đồ án.";
            }
        }
        messages.add(message("assistant", answer));
        trimConversation();
        appendBubble(answer, false, sources);
        backendStatus.setText(backendFailure == null
                ? "Tra cứu catalog/chương đã lưu; không gọi mô hình generative."
                : backendFailure + " · đang dùng tra cứu Room, không phải AI tạo sinh.");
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

    private static final class StorySource {
        final String storyId;
        final String title;

        StorySource(String storyId, String title) {
            this.storyId = storyId;
            this.title = title;
        }
    }
}
