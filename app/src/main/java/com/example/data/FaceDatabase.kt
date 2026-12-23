package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow
import java.nio.ByteBuffer
import java.nio.ByteOrder

@Immutable
@Entity(tableName = "faces")
data class FaceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val label: String = "",
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val embedding: FloatArray,
    val embeddingDimension: Int = embedding.size,
    val createdAt: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FaceEntity) return false
        return id == other.id &&
            name == other.name &&
            label == other.label &&
            embeddingDimension == other.embeddingDimension &&
            createdAt == other.createdAt &&
            embedding.contentEquals(other.embedding)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + label.hashCode()
        result = 31 * result + embedding.contentHashCode()
        result = 31 * result + embeddingDimension
        result = 31 * result + createdAt.hashCode()
        return result
    }
}

class FloatArrayConverter {
    @TypeConverter
    fun fromFloatArray(values: FloatArray?): ByteArray? {
        if (values == null) return null
        val buffer = ByteBuffer.allocate(values.size * Float.SIZE_BYTES)
            .order(ByteOrder.LITTLE_ENDIAN)
        for (value in values) {
            buffer.putFloat(value)
        }
        return buffer.array()
    }

    @TypeConverter
    fun toFloatArray(bytes: ByteArray?): FloatArray? {
        if (bytes == null || bytes.isEmpty()) return FloatArray(0)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val count = bytes.size / Float.SIZE_BYTES
        return FloatArray(count) { buffer.getFloat() }
    }
}

@Dao
interface FaceDao {
    @Query("SELECT * FROM faces ORDER BY createdAt DESC")
    fun observeAllFaces(): Flow<List<FaceEntity>>

    @Query("SELECT * FROM faces ORDER BY createdAt DESC")
    suspend fun getAllFacesSnapshot(): List<FaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFace(face: FaceEntity): Long

    @Query("UPDATE faces SET name = :name, label = :label WHERE id = :id")
    suspend fun updateFaceProfile(id: Long, name: String, label: String)

    @Query("DELETE FROM faces WHERE id = :id")
    suspend fun deleteFaceById(id: Long)

    @Query("DELETE FROM faces")
    suspend fun deleteAllFaces()
}

@Database(
    entities = [FaceEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(FloatArrayConverter::class)
abstract class FaceDatabase : RoomDatabase() {
    abstract fun faceDao(): FaceDao

    companion object {
        private const val DATABASE_NAME = "veroface_local.db"

        @Volatile
        private var instance: FaceDatabase? = null

        fun getInstance(context: Context): FaceDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FaceDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
