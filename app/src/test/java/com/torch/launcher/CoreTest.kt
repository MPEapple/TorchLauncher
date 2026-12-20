package com.torch.launcher

import com.torch.launcher.core.account.OfflineUuid
import com.torch.launcher.core.mod.ModParser
import com.torch.launcher.core.mod.VersionRange
import com.torch.launcher.core.protocol.Nbt
import com.torch.launcher.core.protocol.VarInt
import com.torch.launcher.core.save.LevelData
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.store.FclLayout
import com.torch.launcher.input.store.LayoutCodec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CoreTest {

    @Test
    fun varInt_negativeUsesFiveBytes() {
        val out = ByteArrayOutputStream()
        VarInt.write(out, -1)
        assertEquals(5, out.size())

        val input = out.toByteArray().inputStream()
        assertEquals(-1, VarInt.read(input))
    }

    @Test
    fun varInt_roundTrip() {
        val samples = intArrayOf(0, 1, 127, 128, 255, 2097151, Int.MAX_VALUE, Int.MIN_VALUE)
        for (v in samples) {
            val out = ByteArrayOutputStream()
            VarInt.write(out, v)
            assertEquals(v, VarInt.read(out.toByteArray().inputStream()))
        }
    }

    @Test
    fun offlineUuid_matchesJavaAlgorithm() {
        assertEquals("b50ad385-829d-3141-a216-7e7d7539ba7f", OfflineUuid.of("Notch"))
        assertEquals("a762f560-4fce-3236-812a-b80efff0b62b", OfflineUuid.of("jeb_"))
    }

    @Test
    fun versionRange_fabricStyle() {
        assertTrue(VersionRange.matches("1.20.1", ">=1.19 <1.21"))
        assertFalse(VersionRange.matches("1.21", ">=1.19 <1.21"))
        assertTrue(VersionRange.matches("2.0.0", "^2.0.0"))
        assertFalse(VersionRange.matches("3.0.0", "^2.0.0"))
    }

    @Test
    fun versionRange_forgeStyle() {
        assertTrue(VersionRange.matches("1.20.1", "[1.20,1.21)"))
        assertFalse(VersionRange.matches("1.21", "[1.20,1.21)"))
        assertTrue(VersionRange.matches("1.16.5", "*"))
    }

    @Test
    fun nbt_readsGzippedLevelDat() {
        val nbt = buildLevelDat()
        val file = File.createTempFile("level", ".dat")
        GZIPOutputStream(file.outputStream()).use { it.write(nbt) }

        val (name, root) = Nbt.readRoot(file)
        assertEquals("", name)
        assertNotNull(root.entries["Data"])
        file.delete()
    }

    @Test
    fun levelData_extractsSeedAndMode() {
        val dir = File.createTempFile("world", "").let { f ->
            f.delete()
            f.mkdirs()
            f
        }
        GZIPOutputStream(File(dir, "level.dat").outputStream()).use { it.write(buildLevelDat()) }

        val info = LevelData.read(dir)
        assertNotNull(info)
        assertEquals("测试世界", info!!.levelName)
        assertEquals(1234L, info.seed)
        assertEquals("创造", info.gameModeText)
        assertEquals("1.20.1", info.versionName)
        dir.deleteRecursively()
    }

    @Test
    fun modParser_readsFabricJson() {
        val jar = File.createTempFile("mod", ".jar")
        ZipOutputStream(jar.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("fabric.mod.json"))
            zip.write(
                """
                {"id":"examplemod","name":"Example","version":"1.2.3",
                 "description":"测试模组","authors":["a","b"],
                 "depends":{"fabricloader":">=0.15.0","minecraft":"1.20.x"}}
                """.trimIndent().toByteArray()
            )
            zip.closeEntry()
        }

        val meta = ModParser.parse(jar)
        assertNotNull(meta)
        assertEquals("examplemod", meta!!.id)
        assertEquals("Example", meta.name)
        assertEquals("1.2.3", meta.version)
        assertEquals(2, meta.authors.size)
        assertTrue(meta.depends.containsKey("fabricloader"))
        jar.delete()
    }

    @Test
    fun layoutCodec_roundTrip() {
        val original = Layout(name = "测试布局")
        val text = LayoutCodec.encode(original)
        val back = LayoutCodec.decode(text)
        assertEquals(original.name, back.name)
        assertEquals(original.groups.size, back.groups.size)
    }

    @Test
    fun fclLayout_readsControllerJson() {
        val root = Json.parseToJsonElement(FCL_SAMPLE).jsonObject
        assertTrue(FclLayout.looksLikeFcl(root))

        val layout = FclLayout.read("导入的", root)
        assertEquals(1, layout.groups.size)
        val widgets = layout.groups.first().widgets
        assertEquals(2, widgets.size)
    }

    private fun buildLevelDat(): ByteArray {
        val out = ByteArrayOutputStream()

        out.write(10)
        out.writeNbtString("")

        out.write(10)
        out.writeNbtString("Data")

        out.write(8)
        out.writeNbtString("LevelName")
        out.writeNbtString("测试世界")

        out.write(3)
        out.writeNbtString("GameType")
        out.write(byteArrayOf(0, 0, 0, 1))

        out.write(4)
        out.writeNbtString("RandomSeed")
        out.write(byteArrayOf(0, 0, 0, 0, 0, 0, 4, 210.toByte()))

        out.write(1)
        out.writeNbtString("hardcore")
        out.write(0)

        out.write(10)
        out.writeNbtString("Version")
        out.write(8)
        out.writeNbtString("Name")
        out.writeNbtString("1.20.1")
        out.write(0)

        out.write(0)
        out.write(0)
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.writeNbtString(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        write(bytes.size shr 8)
        write(bytes.size and 0xFF)
        write(bytes)
    }

    companion object {
        private const val FCL_SAMPLE = """
        {
          "id":"sample","name":"Sample","version":"1.0","versionCode":1,
          "author":"tester","description":"d","controllerVersion":1,
          "buttonStyles":[{"name":"default","textColor":-1,"textSize":12,
            "strokeColor":-1,"strokeWidth":1,"cornerRadius":10,"fillColor":872415231}],
          "directionStyles":[{"name":"dir","textColor":-1,"textSize":12,
            "strokeColor":-1,"strokeWidth":1,"cornerRadius":10,"fillColor":872415231}],
          "viewGroups":[{
            "id":"g1","name":"默认","visibility":"VISIBLE",
            "viewData":{"x":0,"y":0,"width":1000,"height":1000},
            "buttonList":[{
              "id":"b1","text":"跳跃","style":"default",
              "baseInfo":{"visibilityType":"ALWAYS","xPosition":700,"yPosition":600,
                "sizeType":"PERCENTAGE","absoluteWidth":120,"absoluteHeight":120},
              "event":{"pressEvent":{"autoKeep":true,"outputKeycodes":[32]}}
            }],
            "directionList":[{
              "id":"d1","style":"dir",
              "baseInfo":{"visibilityType":"ALWAYS","xPosition":100,"yPosition":700,
                "sizeType":"PERCENTAGE","absoluteWidth":150,"absoluteHeight":150},
              "event":{"pressEvent":{"outputKeycodes":[87,83,65,68]}}
            }]
          }]
        }
        """
    }
}
