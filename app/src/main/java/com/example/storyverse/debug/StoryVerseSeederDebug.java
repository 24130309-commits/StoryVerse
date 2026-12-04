
package com.example.storyverse.debug;

import android.util.Log;

import com.example.storyverse.BuildConfig;
import com.example.storyverse.data.remote.firebase.StoryVerseMockDataSeeder;

public final class StoryVerseSeederDebug {

    private static final String TAG = "StoryVerseSeederDebug";

    private StoryVerseSeederDebug() {
    }

    public interface ResultCallback {
        void onResult(boolean success, String message);
    }

    public static void run(ResultCallback callback) {

        if (!BuildConfig.DEBUG) {
            if (callback != null) {
                callback.onResult(false, "Seeder chỉ được phép chạy ở bản debug.");
            }
            return;
        }

        StoryVerseMockDataSeeder.seed360((success, message) -> {

            if (success) {
                Log.d(TAG, message);
            } else {
                Log.e(TAG, message);
            }

            if (callback != null) {
                callback.onResult(success, message);
            }
        });
    }
}
