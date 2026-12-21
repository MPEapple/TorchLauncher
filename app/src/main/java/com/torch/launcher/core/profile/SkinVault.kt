package com.torch.launcher.core.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.tencent.mmkv.MMKV
import com.torch.launcher.core.AppJson
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SkinVault(private val context: Context) {

    private val mm: MMKV = MMKV.mmkvWithID(FILE)
    private val json = AppJson
    private val dir: File get() = File(context.filesDir, "skins").also { it.mkdirs() }

    private val _selection = MutableStateFlow(loadSelection())

    val selection: StateFlow<SkinSelection> = _selection

    fun resolvedPath(): String? {
        val sel = _selection.value
        if (sel.importedId.isNullOrBlank()) return null
        val entry = list().firstOrNull { it.id == sel.importedId } ?: return null
        return entry.path.takeIf { File(it).isFile }
    }

    fun list(): List<SkinEntry> {
        val raw = mm.decodeString(KEY_LIST, "") ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SkinEntry>>(raw).sortedByDescending { it.importedAt }
        }.getOrDefault(emptyList())
    }

    fun exists(entry: SkinEntry): Boolean = File(entry.path).isFile

    fun import(uri: Uri, displayName: String): SkinEntry? {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return null
        return importBytes(bytes, displayName)
    }

    fun importBytes(bytes: ByteArray, displayName: String): SkinEntry? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val normalized = normalizeSkin(decoded)
        val id = "skin_${System.currentTimeMillis()}_${(Math.random() * 1000).toInt()}"
        val out = File(dir, "$id.png")
        if (!runCatching {
                out.outputStream().use { os -> normalized.compress(Bitmap.CompressFormat.PNG, 100, os) }
            }.isSuccess) return null
        val cleanName = displayName.substringBeforeLast('.').take(24).ifBlank { "导入皮肤" }
        val entry = SkinEntry(
            id = id,
            name = cleanName,
            path = out.absolutePath,
            importedAt = System.currentTimeMillis(),
        )
        save(list() + entry)
        return entry
    }

    fun remove(id: String) {
        val target = list().firstOrNull { it.id == id } ?: return
        runCatching { File(target.path).delete() }
        save(list().filterNot { it.id == id })
    }

    fun rename(id: String, newName: String) {
        save(list().map { if (it.id == id) it.copy(name = newName.take(24)) else it })
    }

    fun selectImported(id: String) {
        mm.encode(KEY_SELECTED, id)
        mm.encode(KEY_SELECTED_RES, 0)
        _selection.value = SkinSelection(importedId = id, builtinRes = 0)
    }

    fun selectBuiltin(resId: Int) {
        mm.encode(KEY_SELECTED, "")
        mm.encode(KEY_SELECTED_RES, resId)
        _selection.value = SkinSelection(importedId = null, builtinRes = resId)
    }

    private fun loadSelection(): SkinSelection {
        val imported = mm.decodeString(KEY_SELECTED, "").orEmpty()
        val res = mm.decodeInt(KEY_SELECTED_RES, 0)
        return if (imported.isNotBlank()) SkinSelection(importedId = imported, builtinRes = 0)
        else SkinSelection(importedId = null, builtinRes = res)
    }

    private fun save(entries: List<SkinEntry>) {
        mm.encode(KEY_LIST, json.encodeToString(entries))
    }

    private fun normalizeSkin(src: Bitmap): Bitmap {
        val size = maxOf(src.width, src.height).coerceAtLeast(64)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val paint = android.graphics.Paint().apply { isFilterBitmap = false }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    companion object {
        const val FILE = "torch.skin.vault"
        private const val KEY_LIST = "list"
        private const val KEY_SELECTED = "selected"
        private const val KEY_SELECTED_RES = "selected_res"
        private const val MAX_BYTES = 4 * 1024 * 1024
    }
}

@Serializable
data class SkinEntry(
    val id: String,
    val name: String,
    val path: String,
    val importedAt: Long,
)

data class SkinSelection(
    val importedId: String?,
    val builtinRes: Int,
)
