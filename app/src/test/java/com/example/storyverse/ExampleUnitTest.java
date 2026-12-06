package com.example.storyverse;

import org.junit.Test;

import com.example.storyverse.data.remote.api.GutendexApiService;
import com.example.storyverse.data.remote.api.RetrofitClient;

import static org.junit.Assert.*;

public class ExampleUnitTest {
    @Test
    public void debugBuildTargetsOnlyTheLocalGeminiProxy() {
        assertTrue(BuildConfig.DEBUG);
        assertEquals("http://10.0.2.2:8787/v1/chat", BuildConfig.STORYVERSE_AI_LOCAL_URL);
    }

    @Test
    public void gutendexServiceBuildsExpectedBooksRequestWithoutNetwork() {
        GutendexApiService service = RetrofitClient.createService(
                "https://gutendex.com",
                GutendexApiService.class
        );
        String requestUrl = service.getBooks(2, "en", "false", null,
                "pride prejudice", null, "popular").request().url().toString();

        assertTrue(requestUrl.startsWith("https://gutendex.com/books?"));
        assertTrue(requestUrl.contains("page=2"));
        assertTrue(requestUrl.contains("languages=en"));
        assertTrue(requestUrl.contains("search=pride%20prejudice")
                || requestUrl.contains("search=pride+prejudice"));
    }
}
