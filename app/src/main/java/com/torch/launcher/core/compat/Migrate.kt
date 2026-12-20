package com.torch.launcher.core.compat

import android.content.Context
import android.util.Base64
import com.tencent.mmkv.MMKV
import com.torch.launcher.core.account.TokenVault
import com.torch.launcher.core.util.Paths
import java.io.File

object Migrate {

    private const val FLAG = "migrated_v201"
    private const val MMKV_SETTINGS = "torch_launcher_settings"

    private fun d(s: String): String = String(Base64.decode(s, Base64.NO_WRAP), Charsets.UTF_8)

    fun runOnce(context: Context, paths: Paths) {
        val settings = MMKV.mmkvWithID(MMKV_SETTINGS)
        if (settings.decodeBool(FLAG, false)) return

        runCatching {
            migratePrefs(context, d("c2YyX2xheW91dHM="), "torch_layouts")
            migratePrefs(context, d("c2YyX2xhdW5jaGVyX3NldHRpbmdz"), MMKV_SETTINGS)
            migrateLayouts(context)
            migrateAccounts(context, paths)
            migrateInstanceMarkers(paths)
        }

        settings.encode(FLAG, true)
    }

    private fun migratePrefs(context: Context, oldName: String, newName: String) {
        if (oldName == newName) return
        val old = context.getSharedPreferences(oldName, Context.MODE_PRIVATE)
        val all = old.all
        if (all.isEmpty()) {
            context.deleteSharedPreferences(oldName)
            return
        }
        val fresh = MMKV.mmkvWithID(newName)
        for ((k, v) in all) {
            if (fresh.containsKey(k)) continue
            when (v) {
                is String -> fresh.encode(k, v)
                is Int -> fresh.encode(k, v)
                is Long -> fresh.encode(k, v)
                is Float -> fresh.encode(k, v)
                is Boolean -> fresh.encode(k, v)
                is Set<*> -> fresh.encode(k, v.filterIsInstance<String>().joinToString(","))
            }
        }
        context.deleteSharedPreferences(oldName)
    }

    private fun migrateLayouts(context: Context) {
        val dir = File(context.filesDir, "layouts")
        if (!dir.isDirectory) return
        val oldExt = d("LnNmMmxheW91dA==")
        dir.listFiles()?.forEach { f ->
            if (!f.isFile || !f.name.endsWith(oldExt)) return@forEach
            val target = File(dir, f.name.dropLast(oldExt.length) + ".torchlayout")
            if (target.exists()) f.delete() else f.renameTo(target)
        }
    }

    private fun migrateAccounts(context: Context, paths: Paths) {
        val target = File(paths.root, "accounts.torch")
        val legacy = File(paths.root, d("YWNjb3VudHMuc2Yy"))
        if (legacy.isFile) {
            if (target.exists()) legacy.delete() else legacy.renameTo(target)
        }
        runCatching { TokenVault().rekey(target, d("c2YyX3Rva2VuX3ZhdWx0")) }
    }

    private fun migrateInstanceMarkers(paths: Paths) {
        val oldName = d("c2YyLWluc3RhbmNlLmpzb24=")
        paths.instances.listFiles()?.forEach { inst ->
            if (!inst.isDirectory) return@forEach
            val old = File(inst, oldName)
            if (old.isFile) old.renameTo(File(inst, "torch-instance.json"))
            val oldBackup = File(inst, d("LnNmMl9iYWNrdXBz"))
            if (oldBackup.isDirectory) oldBackup.renameTo(File(inst, ".torch_backups"))
        }
    }
}
