package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    fun observeProjectById(projectId: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(project: ProjectEntity)

    @Update
    suspend fun update(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteById(projectId: String)
}

@Dao
interface ExecutionHistoryDao {
    @Query("SELECT * FROM execution_history ORDER BY startedAt DESC")
    fun observeAllHistory(): Flow<List<ExecutionHistoryEntity>>

    @Query("SELECT * FROM execution_history WHERE projectId = :projectId ORDER BY startedAt DESC")
    fun observeHistoryForProject(projectId: String): Flow<List<ExecutionHistoryEntity>>

    @Query("SELECT * FROM execution_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ExecutionHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ExecutionHistoryEntity): Long

    @Update
    suspend fun update(entry: ExecutionHistoryEntity)

    @Query("DELETE FROM execution_history WHERE projectId = :projectId")
    suspend fun deleteForProject(projectId: String)

    @Query("DELETE FROM execution_history")
    suspend fun clearAll()
}
