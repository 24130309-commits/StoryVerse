package com.example.storyverse.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import com.example.storyverse.data.local.entity.ReadingProgressEntity;

@Dao
public interface ReadingProgressDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveProgress(ReadingProgressEntity progress);

    @Query("SELECT * FROM reading_progress WHERE userId = :userId AND storyId = :storyId LIMIT 1")
    ReadingProgressEntity getProgress(String userId, String storyId);

    @Query("SELECT * FROM reading_progress WHERE userId = :userId ORDER BY lastReadAt DESC")
    java.util.List<ReadingProgressEntity> getProgressByUserId(String userId);

    @Query("DELETE FROM reading_progress WHERE userId = :userId AND storyId = :storyId")
    void deleteProgress(String userId, String storyId);

    @Query("DELETE FROM reading_progress WHERE userId = :userId")
    void deleteAllProgressByUserId(String userId);

    @Query("DELETE FROM reading_progress WHERE userId = :oldUserId AND EXISTS (SELECT 1 FROM reading_progress AS newer WHERE newer.userId = :newUserId AND newer.storyId = reading_progress.storyId)")
    void deleteDuplicateGuestProgress(String oldUserId, String newUserId);

    @Query("UPDATE reading_progress SET userId = :newUserId WHERE userId = :oldUserId")
    void updateGuestProgressUserId(String oldUserId, String newUserId);

    @Transaction
    default void migrateGuestProgress(String oldUserId, String newUserId) {
        deleteDuplicateGuestProgress(oldUserId, newUserId);
        updateGuestProgressUserId(oldUserId, newUserId);
    }
}
