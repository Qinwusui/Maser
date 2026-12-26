package xyz.liusui.maser.n2n.data

import androidx.room3.*
import kotlinx.coroutines.flow.Flow

@Entity data class DynamicConfigEntity(@PrimaryKey val id: Int = 0, val configVersion: Long, val json: String)
@Entity(primaryKeys = ["userId", "roomCode"]) data class RoomEntity(val userId: String, val roomCode: String, val sortIndex: Int, val json: String)
@Entity data class UpdateArtifactEntity(@PrimaryKey val id: String, val tier: String, val metadata: String,
    val status: String, val localPath: String?, val localApkSha256: String? = null, val progress: Int = 0, val changedAt: Long = System.currentTimeMillis())
@Entity data class TelemetryEventEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val json: String)

@Dao abstract class CacheDao {
    @Query("SELECT * FROM DynamicConfigEntity LIMIT 1") abstract fun config(): Flow<DynamicConfigEntity?>
    @Query("SELECT * FROM DynamicConfigEntity LIMIT 1") abstract suspend fun currentConfig(): DynamicConfigEntity?
    @Query("INSERT INTO DynamicConfigEntity (id, configVersion, json) VALUES (:id, :version, :json) ON CONFLICT(id) DO UPDATE SET configVersion=excluded.configVersion, json=excluded.json WHERE excluded.configVersion >= DynamicConfigEntity.configVersion")
    abstract suspend fun saveConfig(id: Int, version: Long, json: String)

    @Query("SELECT * FROM RoomEntity WHERE userId = :userId ORDER BY sortIndex ASC")
    abstract fun rooms(userId: String): Flow<List<RoomEntity>>
    @Query("DELETE FROM RoomEntity WHERE userId = :userId") abstract suspend fun clearRooms(userId: String)
    @Insert abstract suspend fun insertRooms(entries: List<RoomEntity>)
    @Transaction open suspend fun replaceRooms(userId: String, entries: List<RoomEntity>) {
        clearRooms(userId)
        if (entries.isNotEmpty()) insertRooms(entries)
    }

    @Upsert abstract suspend fun saveUpdate(entry: UpdateArtifactEntity)
    @Query("SELECT * FROM UpdateArtifactEntity ORDER BY changedAt DESC LIMIT 1") abstract fun latestUpdate(): Flow<UpdateArtifactEntity?>
    @Query("SELECT * FROM UpdateArtifactEntity WHERE status = 'READY' ORDER BY changedAt DESC") abstract suspend fun readyUpdates(): List<UpdateArtifactEntity>
    @Query("SELECT * FROM UpdateArtifactEntity WHERE id = :id") abstract suspend fun update(id: String): UpdateArtifactEntity?
    @Insert abstract suspend fun queue(event: TelemetryEventEntity)
    @Query("SELECT * FROM TelemetryEventEntity ORDER BY id LIMIT 50") abstract suspend fun pending(): List<TelemetryEventEntity>
    @Query("DELETE FROM TelemetryEventEntity WHERE id = :id") abstract suspend fun removeEvent(id: Long)
}

@Database(
    entities = [DynamicConfigEntity::class, RoomEntity::class, UpdateArtifactEntity::class, TelemetryEventEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class MaserDatabase : RoomDatabase() { abstract fun cache(): CacheDao }
