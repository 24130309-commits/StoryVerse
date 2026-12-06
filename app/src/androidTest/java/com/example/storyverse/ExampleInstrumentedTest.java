package com.example.storyverse;

import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.room.Room;

import com.example.storyverse.data.local.database.StoryVerseDatabase;
import com.example.storyverse.data.local.entity.ChapterEntity;
import com.example.storyverse.data.local.entity.StoryEntity;
import com.example.storyverse.data.local.database.SearchHistoryDatabaseHelper;

import java.util.Arrays;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/**
 * Instrumented test, which will execute on an Android device.
 *
 * @see <a href="http://d.android.com/tools/testing">Testing documentation</a>
 */
@RunWith(AndroidJUnit4.class)
public class ExampleInstrumentedTest {
    @Test
    public void useAppContext() {
        // Context of the app under test.
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.example.storyverse", appContext.getPackageName());
    }

    @Test
    public void debugVariantAllowsLocalEmulatorBackendTraffic() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        int flags = context.getApplicationInfo().flags;
        assertTrue((flags & android.content.pm.ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0);
    }

    @Test
    public void searchHistoryUpgradePreservesExistingRows() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SearchHistoryDatabaseHelper helper = new SearchHistoryDatabaseHelper(context);
        SQLiteDatabase inMemoryDb = SQLiteDatabase.create(null);
        try {
            helper.onCreate(inMemoryDb);
            ContentValues values = new ContentValues();
            values.put(SearchHistoryDatabaseHelper.COLUMN_KEYWORD, "migration-check");
            values.put(SearchHistoryDatabaseHelper.COLUMN_SEARCHED_AT, 1L);
            assertTrue(inMemoryDb.insert(
                    SearchHistoryDatabaseHelper.TABLE_SEARCH_HISTORY,
                    null,
                    values
            ) >= 0);

            helper.onUpgrade(inMemoryDb, 1, 2);

            try (Cursor cursor = inMemoryDb.query(
                    SearchHistoryDatabaseHelper.TABLE_SEARCH_HISTORY,
                    new String[]{SearchHistoryDatabaseHelper.COLUMN_KEYWORD},
                    null,
                    null,
                    null,
                    null,
                    null
            )) {
                assertTrue(cursor.moveToFirst());
                assertEquals("migration-check", cursor.getString(0));
            }
        } finally {
            inMemoryDb.close();
            helper.close();
        }
    }

    @Test
    public void roomStoresStoryAndReturnsChaptersInReadingOrder() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        StoryVerseDatabase database = Room.inMemoryDatabaseBuilder(
                context,
                StoryVerseDatabase.class
        ).allowMainThreadQueries().build();
        try {
            StoryEntity story = new StoryEntity();
            story.setStoryId("room-test-story");
            story.setTitle("Room persistence check");
            story.setStatus("published");
            database.storyDao().insertStory(story);

            ChapterEntity second = new ChapterEntity();
            second.setChapterId("room-test-chapter-2");
            second.setStoryId(story.getStoryId());
            second.setChapterNumber(2);
            second.setTitle("Chương 2");

            ChapterEntity first = new ChapterEntity();
            first.setChapterId("room-test-chapter-1");
            first.setStoryId(story.getStoryId());
            first.setChapterNumber(1);
            first.setTitle("Chương 1");
            database.chapterDao().insertChapters(Arrays.asList(second, first));

            assertEquals("Room persistence check",
                    database.storyDao().getStoryById(story.getStoryId()).getTitle());
            assertEquals(2, database.chapterDao().getChapterCountByStoryId(story.getStoryId()));
            assertEquals("room-test-chapter-1",
                    database.chapterDao().getChaptersByStoryId(story.getStoryId())
                            .get(0).getChapterId());
        } finally {
            database.close();
        }
    }
}
