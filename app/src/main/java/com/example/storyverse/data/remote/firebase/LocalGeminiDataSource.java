package com.example.storyverse.data.remote.firebase;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Debug-only client for the developer's loopback Gemini proxy. No provider key is stored in Android. */
public final class LocalGeminiDataSource {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .callTimeout(45, TimeUnit.SECONDS)
            .build();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Callback {
        void onSuccess(@NonNull String reply);
        void onError(@NonNull String message);
    }

    public void send(
            String endpoint,
            List<Map<String, String>> messages,
            Map<String, String> story,
            Map<String, String> chapter,
            Callback callback
    ) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                JSONArray history = new JSONArray();
                for (Map<String, String> message : messages) {
                    JSONObject item = new JSONObject();
                    item.put("role", message.get("role"));
                    item.put("content", message.get("content"));
                    history.put(item);
                }
                payload.put("messages", history);
                if (story != null) payload.put("story", new JSONObject(story));
                if (chapter != null) payload.put("chapter", new JSONObject(chapter));

                Request request = new Request.Builder()
                        .url(endpoint)
                        .post(RequestBody.create(JSON, payload.toString()))
                        .build();
                try (Response response = HTTP.newCall(request).execute()) {
                    String responseBody = response.body() == null
                            ? "" : response.body().string();
                    if (!response.isSuccessful()) {
                        throw new IOException("Backend cục bộ trả HTTP " + response.code());
                    }
                    JSONObject result = new JSONObject(responseBody);
                    String reply = result.optString("reply", "").trim();
                    if (reply.isEmpty()) throw new IOException("Gemini chưa trả về nội dung.");
                    MAIN.post(() -> callback.onSuccess(reply));
                }
            } catch (Exception error) {
                String message = error.getMessage();
                if (message == null || message.trim().isEmpty()) {
                    message = "Không kết nối được backend Gemini cục bộ.";
                }
                final String failure = message;
                MAIN.post(() -> callback.onError(failure));
            }
        });
    }
}
