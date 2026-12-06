package com.example.storyverse.data.remote.firebase;

import com.google.android.gms.tasks.Task;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.HttpsCallableReference;
import com.google.firebase.functions.HttpsCallableResult;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Client for the server-side, secret-backed callable AI function. */
public final class AiAssistantDataSource {

    private static final String REGION = "asia-southeast1";
    private final HttpsCallableReference assistant;

    public AiAssistantDataSource() {
        assistant = FirebaseFunctions.getInstance(REGION)
                .getHttpsCallable("storyverseAssistant");
    }

    public Task<HttpsCallableResult> send(List<Map<String, String>> messages) {
        return send(messages, null, null);
    }

    public Task<HttpsCallableResult> send(
            List<Map<String, String>> messages,
            String storyId,
            String chapterId
    ) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("messages", messages);
        if (storyId != null && !storyId.trim().isEmpty()) {
            payload.put("storyId", storyId.trim());
        }
        if (chapterId != null && !chapterId.trim().isEmpty()) {
            payload.put("chapterId", chapterId.trim());
        }
        return assistant.call(payload);
    }
}
