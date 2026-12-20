package com.torch.launcher.input.store

import android.content.Context
import com.tencent.mmkv.MMKV
import com.torch.launcher.input.model.Layout
import java.io.File

class LayoutRepository(private val context: Context) {

    private val dir: File by lazy {
        File(context.filesDir, DIR).apply { mkdirs() }
    }

    private val mm: MMKV by lazy { MMKV.mmkvWithID(PREFS) }

    fun list(): List<String> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) }
            ?.map { it.nameWithoutExtension }
            ?.sorted()
            ?: emptyList()

    fun load(name: String): Layout? {
        val f = File(dir, "$name$EXT")
        if (!f.isFile) return null
        return runCatching { LayoutCodec.decode(f.readText()) }.getOrNull()
    }

    fun save(name: String, layout: Layout): Boolean = runCatching {
        File(dir, "$name$EXT").writeText(LayoutCodec.encode(layout))
        activeName = name
        true
    }.getOrDefault(false)

    fun delete(name: String): Boolean {
        val ok = File(dir, "$name$EXT").delete()
        if (activeName == name) activeName = DEFAULT_NAME
        return ok
    }

    fun exists(name: String): Boolean = File(dir, "$name$EXT").isFile

    var activeName: String
        get() = mm.decodeString(KEY_ACTIVE, DEFAULT_NAME) ?: DEFAULT_NAME
        set(value) {
            mm.encode(KEY_ACTIVE, value)
        }

    fun current(): Layout {
        val name = activeName
        load(name)?.let { return it }
        val broken = File(dir, "$name$EXT")
        if (broken.isFile) {
            runCatching { broken.renameTo(File(dir, "$name$EXT.broken")) }
        }
        val preset = PresetLayouts.standard()
        save(name, preset)
        return preset
    }

    fun layoutForInstance(instanceId: String): Layout =
        load(instanceLayoutName(instanceId)) ?: current()

    fun setInstanceLayout(instanceId: String, layoutName: String) {
        mm.encode(instanceKey(instanceId), layoutName)
    }

    private fun instanceLayoutName(instanceId: String): String =
        mm.decodeString(instanceKey(instanceId), "")?.takeIf { it.isNotBlank() } ?: activeName

    private fun instanceKey(id: String) = "layout_$id"

    companion object {
        private const val DIR = "layouts"
        private const val EXT = ".torchlayout"
        private const val PREFS = "torch_layouts"
        private const val KEY_ACTIVE = "active"
        const val DEFAULT_NAME = "默认"
    }
}
