package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgramDao {
    @Query("SELECT * FROM saved_programs ORDER BY updatedAtMillis DESC")
    fun observeAllPrograms(): Flow<List<SavedProgramEntity>>

    @Query("SELECT * FROM saved_programs WHERE id = :id LIMIT 1")
    suspend fun getProgramById(id: Long): SavedProgramEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgram(program: SavedProgramEntity): Long

    @Query("DELETE FROM saved_programs WHERE id = :id")
    suspend fun deleteProgramById(id: Long)
}
