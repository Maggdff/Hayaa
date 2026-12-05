package com.inspector.pro.data

import android.content.Context
import android.graphics.Bitmap
import androidx.room.*
import com.inspector.pro.model.Capture
import com.inspector.pro.model.UiNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

@Entity(tableName = "captures")
data class CaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val timestamp: Long,
    val screenshotFile: String?,
    val screenshotNote: String?,
    val treeFile: String,
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    val nodeCount: Int,
    val flags: String
)

data class CaptureSummary(
    val id: Long,
    val packageName: String,
    val appLabel: String,
    val timestamp: Long,
    val nodeCount: Int,
    val flags: String,
    val screenshotFile: String?
)

@Dao
interface CaptureDao {
    @Insert
    suspend fun insert(e: CaptureEntity): Long

    @Query("SELECT id, packageName, appLabel, timestamp, nodeCount, flags, screenshotFile FROM captures ORDER BY timestamp DESC")
    fun observeSummaries(): Flow<List<CaptureSummary>>

    @Query("SELECT * FROM captures WHERE id = :id")
    suspend fun get(id: Long): CaptureEntity?

    @Query("DELETE FROM captures WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [CaptureEntity::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): CaptureDao
}

/** Metadata lives in Room; the (large) element tree and the screenshot live in files. */
class CaptureRepository(private val ctx: Context, private val dao: CaptureDao) {
    private val dir: File get() = File(ctx.filesDir, "captures").also { it.mkdirs() }
    val summaries: Flow<List<CaptureSummary>> = dao.observeSummaries()

    suspend fun save(c: Capture, bmp: Bitmap?): Long = withContext(Dispatchers.IO) {
        val key = "cap_${c.timestamp}"
        val treeName = "$key.json"
        val arr = JSONArray()
        c.nodes.forEach { arr.put(it.toJson()) }
        File(dir, treeName).writeText(arr.toString())
        var shot: String? = null
        if (bmp != null) {
            shot = "$key.png"
            File(dir, shot).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        dao.insert(
            CaptureEntity(
                packageName = c.packageName, appLabel = c.appLabel, timestamp = c.timestamp,
                screenshotFile = shot, screenshotNote = c.screenshotNote, treeFile = treeName,
                widthPx = c.widthPx, heightPx = c.heightPx, density = c.density,
                nodeCount = c.nodes.size, flags = c.flags.joinToString(",")
            )
        )
    }

    suspend fun load(id: Long): Capture? = withContext(Dispatchers.IO) {
        try {
            val e = dao.get(id) ?: return@withContext null
            val arr = JSONArray(File(dir, e.treeFile).readText())
            val nodes = List(arr.length()) { UiNode.fromJson(arr.getJSONObject(it)) }
            Capture(
                id = e.id, packageName = e.packageName, appLabel = e.appLabel, timestamp = e.timestamp,
                screenshotPath = e.screenshotFile?.let { File(dir, it).takeIf { f -> f.exists() }?.absolutePath },
                screenshotNote = e.screenshotNote, widthPx = e.widthPx, heightPx = e.heightPx,
                density = e.density, flags = e.flags.split(',').filter { it.isNotBlank() }, nodes = nodes
            )
        } catch (ex: Exception) {
            null
        }
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        val e = dao.get(id)
        if (e != null) {
            File(dir, e.treeFile).delete()
            e.screenshotFile?.let { File(dir, it).delete() }
        }
        dao.delete(id)
    }
}
