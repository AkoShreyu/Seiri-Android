/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "bridge_pc")
data class PairedPcEntity(
    @PrimaryKey @ColumnInfo(name = "bridge_id") val bridgeId: String,
    val name: String,
    @ColumnInfo(name = "spki_sha256") val spkiSha256: String,
    @ColumnInfo(name = "last_host") val lastHost: String,
    @ColumnInfo(name = "last_port") val lastPort: Int,
    @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "encrypted_token") val encryptedToken: String,
    @ColumnInfo(name = "token_iv") val tokenIv: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "last_seen_at") val lastSeenAt: Long,
    val revoked: Boolean = false,
    @ColumnInfo(name = "model_sig") val modelSig: String? = null,
    /** Last host whose TLS certificate matched [spkiSha256]. Discovery must not overwrite this. */
    @ColumnInfo(name = "pinned_host") val pinnedHost: String = "",
    @ColumnInfo(name = "pinned_port") val pinnedPort: Int = 0,
)

@Entity(tableName = "bridge_job")
data class BridgeJobEntity(
    @PrimaryKey @ColumnInfo(name = "local_job_id") val localJobId: String,
    @ColumnInfo(name = "pc_id") val pcId: String,
    @ColumnInfo(name = "pc_name") val pcName: String,
    @ColumnInfo(name = "album_path") val albumPath: String,
    @ColumnInfo(name = "album_name") val albumName: String,
    val policy: String,
    @ColumnInfo(name = "wifi_only") val wifiOnly: Boolean,
    @ColumnInfo(name = "charging_only") val chargingOnly: Boolean,
    val state: String,
    @ColumnInfo(name = "total_items") val totalItems: Int,
    @ColumnInfo(name = "skipped_videos") val skippedVideos: Int,
    @ColumnInfo(name = "already_tagged_count") val alreadyTaggedCount: Int,
    @ColumnInfo(name = "prepared_count") val preparedCount: Int = 0,
    @ColumnInfo(name = "uploaded_count") val uploadedCount: Int = 0,
    @ColumnInfo(name = "tagged_count") val taggedCount: Int = 0,
    @ColumnInfo(name = "failed_count") val failedCount: Int = 0,
    @ColumnInfo(name = "skipped_count") val skippedCount: Int = 0,
    @ColumnInfo(name = "waiting_for") val waitingFor: String? = null,
    @ColumnInfo(name = "model_sig") val modelSig: String? = null,
    @ColumnInfo(name = "error_message") val errorMessage: String? = null,
    @ColumnInfo(name = "worker_restarts") val workerRestarts: Int = 0,
    @ColumnInfo(name = "backup_enabled") val backupEnabled: Boolean = false,
    @ColumnInfo(name = "backed_up_count") val backedUpCount: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "bridge_job_chunk",
    indices = [Index(value = ["local_job_id", "chunk_index"], unique = true)],
)
data class BridgeJobChunkEntity(
    @PrimaryKey @ColumnInfo(name = "chunk_id") val chunkId: String,
    @ColumnInfo(name = "local_job_id") val localJobId: String,
    @ColumnInfo(name = "chunk_index") val chunkIndex: Int,
    @ColumnInfo(name = "client_job_id") val clientJobId: String,
    @ColumnInfo(name = "server_job_id") val serverJobId: String? = null,
    val state: String,
    @ColumnInfo(name = "upload_chunk_bytes") val uploadChunkBytes: Int = 1_048_576,
    @ColumnInfo(name = "last_seq") val lastSeq: Int = 0,
    @ColumnInfo(name = "acked_seq") val ackedSeq: Int = 0,
    @ColumnInfo(name = "waiting_for") val waitingFor: String? = null,
    @ColumnInfo(name = "model_sig") val modelSig: String? = null,
    val message: String? = null,
)

@Entity(
    tableName = "bridge_job_item",
    indices = [
        Index(value = ["local_job_id"]),
        Index(value = ["local_job_id", "chunk_index"]),
        Index(value = ["local_job_id", "item_key"]),
    ],
)
data class BridgeJobItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "local_job_id") val localJobId: String,
    @ColumnInfo(name = "chunk_index") val chunkIndex: Int,
    @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "media_path") val mediaPath: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "orig_bytes") val origBytes: Long,
    @ColumnInfo(name = "orig_modified_millis") val origModifiedMillis: Long,
    val width: Int = 0,
    val height: Int = 0,
    @ColumnInfo(name = "item_key") val itemKey: String? = null,
    @ColumnInfo(name = "proxy_path") val proxyPath: String? = null,
    @ColumnInfo(name = "proxy_bytes") val proxyBytes: Long = 0L,
    val state: String,
    val error: String? = null,
    @ColumnInfo(name = "error_message") val errorMessage: String? = null,
    val retryable: Boolean = false,
    @ColumnInfo(name = "sidecar_existed") val sidecarExisted: Boolean,
    @ColumnInfo(name = "sidecar_mtime") val sidecarMtime: Long,
    @ColumnInfo(name = "sidecar_size") val sidecarSize: Long,
    @ColumnInfo(name = "result_sidecar") val resultSidecar: String? = null,
    @ColumnInfo(name = "result_tag_count") val resultTagCount: Int = 0,
    @ColumnInfo(name = "result_rating") val resultRating: String? = null,
    @ColumnInfo(name = "result_model_sig") val resultModelSig: String? = null,
    val seq: Int = 0,
    @ColumnInfo(name = "backup_state") val backupState: String = "none",
    @ColumnInfo(name = "backup_error") val backupError: String? = null,
    @ColumnInfo(name = "orig_sha256") val origSha256: String? = null,
)

@Dao
interface BridgeDao {
    @Query("SELECT * FROM bridge_pc ORDER BY is_default DESC, last_seen_at DESC, name ASC")
    fun observePcs(): Flow<List<PairedPcEntity>>

    @Query("SELECT * FROM bridge_pc ORDER BY is_default DESC, last_seen_at DESC, name ASC")
    suspend fun listPcs(): List<PairedPcEntity>

    @Query("SELECT * FROM bridge_pc WHERE bridge_id = :bridgeId LIMIT 1")
    suspend fun getPc(bridgeId: String): PairedPcEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPc(pc: PairedPcEntity)

    @Query("UPDATE bridge_pc SET is_default = CASE WHEN bridge_id = :bridgeId THEN 1 ELSE 0 END")
    suspend fun setDefaultPc(bridgeId: String)

    @Query(
        """
        UPDATE bridge_pc SET
            last_host = :host,
            last_port = :port,
            pinned_host = :host,
            pinned_port = :port,
            last_seen_at = :seenAt,
            revoked = 0
        WHERE bridge_id = :bridgeId
        """,
    )
    suspend fun updatePcSeen(bridgeId: String, host: String, port: Int, seenAt: Long)

    @Query("UPDATE bridge_pc SET last_host = :host, last_port = :port WHERE bridge_id = :bridgeId")
    suspend fun updatePcEndpoint(bridgeId: String, host: String, port: Int)

    @Query("UPDATE bridge_pc SET model_sig = :modelSig, last_seen_at = :seenAt, revoked = 0 WHERE bridge_id = :bridgeId")
    suspend fun updatePcModelSig(bridgeId: String, modelSig: String?, seenAt: Long)

    @Query("UPDATE bridge_pc SET revoked = 1 WHERE bridge_id = :bridgeId")
    suspend fun markPcRevoked(bridgeId: String)

    @Query("DELETE FROM bridge_pc WHERE bridge_id = :bridgeId")
    suspend fun deletePc(bridgeId: String)

    @Query("SELECT * FROM bridge_job ORDER BY created_at DESC")
    fun observeJobs(): Flow<List<BridgeJobEntity>>

    @Query("SELECT * FROM bridge_job ORDER BY created_at DESC")
    suspend fun listJobs(): List<BridgeJobEntity>

    @Query("SELECT * FROM bridge_job WHERE local_job_id = :localJobId LIMIT 1")
    fun observeJob(localJobId: String): Flow<BridgeJobEntity?>

    @Query("SELECT * FROM bridge_job WHERE local_job_id = :localJobId LIMIT 1")
    suspend fun getJob(localJobId: String): BridgeJobEntity?

    @Query("SELECT * FROM bridge_job WHERE state IN (:states) ORDER BY created_at DESC LIMIT 1")
    suspend fun findLatestJobInStates(states: List<String>): BridgeJobEntity?

    @Query("SELECT model_sig FROM bridge_job WHERE album_path = :albumPath AND state IN ('completed', 'completed_with_errors') AND model_sig IS NOT NULL AND model_sig != '' ORDER BY updated_at DESC LIMIT 1")
    suspend fun lastCompletedModelSigForAlbum(albumPath: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: BridgeJobEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<BridgeJobChunkEntity>)

    @Insert
    suspend fun insertItems(items: List<BridgeJobItemEntity>)

    @Transaction
    suspend fun insertFullJob(
        job: BridgeJobEntity,
        chunks: List<BridgeJobChunkEntity>,
        items: List<BridgeJobItemEntity>,
    ) {
        upsertJob(job)
        insertChunks(chunks)
        insertItems(items)
    }

    @Query("SELECT * FROM bridge_job_chunk WHERE local_job_id = :localJobId ORDER BY chunk_index ASC")
    suspend fun chunksForJob(localJobId: String): List<BridgeJobChunkEntity>

    @Query("SELECT * FROM bridge_job_chunk WHERE local_job_id = :localJobId AND chunk_index = :chunkIndex LIMIT 1")
    suspend fun getChunk(localJobId: String, chunkIndex: Int): BridgeJobChunkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChunk(chunk: BridgeJobChunkEntity)

    @Query("SELECT * FROM bridge_job_item WHERE local_job_id = :localJobId ORDER BY id ASC")
    suspend fun itemsForJob(localJobId: String): List<BridgeJobItemEntity>

    @Query("SELECT * FROM bridge_job_item WHERE local_job_id = :localJobId ORDER BY id ASC")
    fun observeItemsForJob(localJobId: String): Flow<List<BridgeJobItemEntity>>

    @Query("SELECT * FROM bridge_job_item WHERE local_job_id = :localJobId AND chunk_index = :chunkIndex ORDER BY id ASC")
    suspend fun itemsForChunk(localJobId: String, chunkIndex: Int): List<BridgeJobItemEntity>

    @Query("SELECT * FROM bridge_job_item WHERE local_job_id = :localJobId AND chunk_index = :chunkIndex AND state = :state ORDER BY id ASC")
    suspend fun itemsForChunkInState(localJobId: String, chunkIndex: Int, state: String): List<BridgeJobItemEntity>

    @Query("SELECT * FROM bridge_job_item WHERE local_job_id = :localJobId AND chunk_index = :chunkIndex AND item_key = :itemKey")
    suspend fun itemsByKey(localJobId: String, chunkIndex: Int, itemKey: String): List<BridgeJobItemEntity>

    @Query(
        """
        UPDATE bridge_job_item SET
            item_key = :itemKey,
            proxy_path = :proxyPath,
            proxy_bytes = :proxyBytes,
            width = :width,
            height = :height,
            state = :state,
            error = :error,
            error_message = :errorMessage,
            retryable = :retryable
        WHERE id = :id
        """,
    )
    suspend fun updateItemPrepared(
        id: Long,
        itemKey: String?,
        proxyPath: String?,
        proxyBytes: Long,
        width: Int,
        height: Int,
        state: String,
        error: String?,
        errorMessage: String?,
        retryable: Boolean,
    )

    @Query(
        """
        UPDATE bridge_job_item SET
            state = :state,
            error = :error,
            error_message = :errorMessage,
            retryable = :retryable
        WHERE id = :id
        """,
    )
    suspend fun updateItemState(
        id: Long,
        state: String,
        error: String? = null,
        errorMessage: String? = null,
        retryable: Boolean = false,
    )

    @Query("SELECT * FROM bridge_job_item WHERE local_job_id = :localJobId ORDER BY id ASC LIMIT :limit")
    fun observePreviewItems(localJobId: String, limit: Int = 4): Flow<List<BridgeJobItemEntity>>

    @Query(
        """
        UPDATE bridge_job_item SET
            state = :state,
            proxy_path = NULL
        WHERE id = :id
        """,
    )
    suspend fun markItemUploaded(id: Long, state: String)

    @Query(
        """
        UPDATE bridge_job_item SET
            state = :state,
            error = :error,
            error_message = :errorMessage,
            retryable = :retryable,
            result_sidecar = :sidecar,
            result_tag_count = :tagCount,
            result_rating = :rating,
            result_model_sig = :modelSig,
            seq = :seq
        WHERE id = :id
        """,
    )
    suspend fun updateItemResult(
        id: Long,
        state: String,
        error: String?,
        errorMessage: String?,
        retryable: Boolean,
        sidecar: String?,
        tagCount: Int,
        rating: String?,
        modelSig: String?,
        seq: Int,
    )

    @Query(
        """
        UPDATE bridge_job SET
            state = :state,
            waiting_for = :waitingFor,
            error_message = :errorMessage,
            updated_at = :updatedAt
        WHERE local_job_id = :localJobId
        """,
    )
    suspend fun updateJobState(
        localJobId: String,
        state: String,
        waitingFor: String?,
        errorMessage: String?,
        updatedAt: Long,
    )

    @Query(
        """
        UPDATE bridge_job SET
            state = :state,
            waiting_for = :waitingFor,
            error_message = :errorMessage,
            updated_at = :updatedAt
        WHERE local_job_id = :localJobId
          AND state != 'cancelled'
          AND NOT (state = 'paused' AND waiting_for IS NULL)
        """,
    )
    suspend fun updateJobPhaseIfNotStopped(
        localJobId: String,
        state: String,
        waitingFor: String?,
        errorMessage: String?,
        updatedAt: Long,
    )

    @Query(
        """
        UPDATE bridge_job SET
            prepared_count = (SELECT COUNT(*) FROM bridge_job_item WHERE local_job_id = :localJobId AND item_key IS NOT NULL),
            uploaded_count = (SELECT COUNT(*) FROM bridge_job_item WHERE local_job_id = :localJobId AND state IN ('uploaded','queued','tagging','result_ready','tagged','failed')),
            tagged_count = (SELECT COUNT(*) FROM bridge_job_item WHERE local_job_id = :localJobId AND state = 'tagged'),
            failed_count = (SELECT COUNT(*) FROM bridge_job_item WHERE local_job_id = :localJobId AND state = 'failed'),
            skipped_count = (SELECT COUNT(*) FROM bridge_job_item WHERE local_job_id = :localJobId AND state = 'skipped'),
            backed_up_count = (SELECT COUNT(*) FROM bridge_job_item WHERE local_job_id = :localJobId AND backup_state = 'backed_up'),
            updated_at = :updatedAt
        WHERE local_job_id = :localJobId
        """,
    )
    suspend fun refreshJobCounts(localJobId: String, updatedAt: Long)

    @Query("SELECT * FROM bridge_job_item WHERE local_job_id = :localJobId AND chunk_index = :chunkIndex AND state = 'tagged' AND backup_state = 'pending' ORDER BY id ASC")
    suspend fun taggedItemsNeedingBackup(localJobId: String, chunkIndex: Int): List<BridgeJobItemEntity>

    @Query("UPDATE bridge_job_item SET orig_sha256 = :sha256 WHERE id = :id")
    suspend fun updateItemOrigSha(id: Long, sha256: String)

    @Query("UPDATE bridge_job_item SET backup_state = :backupState, backup_error = :backupError WHERE id = :id")
    suspend fun updateItemBackupState(id: Long, backupState: String, backupError: String?)

    @Query("UPDATE bridge_job SET model_sig = :modelSig, updated_at = :updatedAt WHERE local_job_id = :localJobId")
    suspend fun updateJobModelSig(localJobId: String, modelSig: String, updatedAt: Long)

    @Query("UPDATE bridge_job SET worker_restarts = worker_restarts + 1, updated_at = :updatedAt WHERE local_job_id = :localJobId")
    suspend fun incrementWorkerRestarts(localJobId: String, updatedAt: Long)

    @Query("SELECT * FROM bridge_job_item WHERE local_job_id = :localJobId AND state IN ('failed', 'skipped') AND error NOT IN ('stem_collision') ORDER BY id ASC")
    suspend fun retryableItems(localJobId: String): List<BridgeJobItemEntity>

    @Query("DELETE FROM bridge_job_item WHERE local_job_id IN (SELECT local_job_id FROM bridge_job WHERE state IN (:terminalStates))")
    suspend fun deleteItemsForTerminalJobs(terminalStates: List<String>)

    @Query("DELETE FROM bridge_job_chunk WHERE local_job_id IN (SELECT local_job_id FROM bridge_job WHERE state IN (:terminalStates))")
    suspend fun deleteChunksForTerminalJobs(terminalStates: List<String>)

    @Query("DELETE FROM bridge_job WHERE state IN (:terminalStates)")
    suspend fun deleteTerminalJobs(terminalStates: List<String>)

    @Transaction
    suspend fun clearFinishedJobs(terminalStates: List<String>) {
        deleteItemsForTerminalJobs(terminalStates)
        deleteChunksForTerminalJobs(terminalStates)
        deleteTerminalJobs(terminalStates)
    }
}

@Database(
    entities = [
        PairedPcEntity::class,
        BridgeJobEntity::class,
        BridgeJobChunkEntity::class,
        BridgeJobItemEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class BridgeDatabase : RoomDatabase() {
    abstract fun bridge(): BridgeDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bridge_job ADD COLUMN backup_enabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bridge_job ADD COLUMN backed_up_count INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bridge_job_item ADD COLUMN backup_state TEXT NOT NULL DEFAULT 'none'")
                db.execSQL("ALTER TABLE bridge_job_item ADD COLUMN backup_error TEXT")
                db.execSQL("ALTER TABLE bridge_job_item ADD COLUMN orig_sha256 TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bridge_pc ADD COLUMN pinned_host TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE bridge_pc ADD COLUMN pinned_port INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE bridge_pc SET pinned_host = last_host, pinned_port = last_port")
            }
        }

        fun create(context: Context): BridgeDatabase =
            Room.databaseBuilder(context.applicationContext, BridgeDatabase::class.java, "seiri-bridge.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
