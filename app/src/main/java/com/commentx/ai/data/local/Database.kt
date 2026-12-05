package com.commentx.ai.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val author: String,
    val postText: String,
    val source: String,
    val createdAt: Long,
)

@Entity(
    tableName = "comments",
    foreignKeys = [
        ForeignKey(
            entity = HistoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["historyId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("historyId"), Index("createdAt"), Index("copiedAt")],
)
data class CommentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val historyId: Long,
    val style: String,
    val text: String,
    val createdAt: Long,
    val copiedAt: Long? = null,
)

data class HistoryWithComments(
    @Embedded val history: HistoryEntity,
    @Relation(parentColumn = "id", entityColumn = "historyId") val comments: List<CommentEntity>,
)

@Dao
interface HistoryDao {
    @androidx.room.Transaction
    @Query(
        """
        SELECT * FROM history
        WHERE (:query = '' OR postText LIKE '%' || :query || '%' OR author LIKE '%' || :query || '%'
               OR id IN (SELECT historyId FROM comments WHERE text LIKE '%' || :query || '%'))
          AND (:style = '' OR id IN (SELECT historyId FROM comments WHERE style = :style))
        ORDER BY createdAt DESC
        """
    )
    fun observe(query: String, style: String): Flow<List<HistoryWithComments>>

    @androidx.room.Transaction
    @Query("SELECT * FROM history ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<HistoryWithComments>>

    @Insert
    suspend fun insertHistory(entity: HistoryEntity): Long

    @Insert
    suspend fun insertComments(entities: List<CommentEntity>): List<Long>

    @Query("UPDATE comments SET text = :text, copiedAt = NULL WHERE id = :id")
    suspend fun updateText(id: Long, text: String)

    @Query("UPDATE comments SET copiedAt = :at WHERE id = :id")
    suspend fun markCopied(id: Long, at: Long)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM history")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM history WHERE createdAt >= :since")
    fun countPosts(since: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM comments WHERE createdAt >= :since")
    fun countComments(since: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM comments WHERE copiedAt IS NOT NULL AND copiedAt >= :since")
    fun countCopied(since: Long): Flow<Int>
}

@Database(entities = [HistoryEntity::class, CommentEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
}
