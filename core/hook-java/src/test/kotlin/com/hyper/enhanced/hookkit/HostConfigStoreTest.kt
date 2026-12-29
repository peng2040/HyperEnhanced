package com.hyper.enhanced.hookkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HostConfigStoreTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun cachesUntilMtimeOrLengthChangesAndSupportsDeFallback() {
        val sysFile = tempDir.newFile("system_hook_config.json")
        sysFile.writeText("""{"globalEnabled":true}""", Charsets.UTF_8)

        val ceRoot = tempDir.newFolder("ce")
        val deRoot = tempDir.newFolder("de")
        val store = HostConfigStore(
            systemConfigPath = sysFile.path,
            cePathProvider = { pkg -> File(ceRoot, "$pkg/hyper_enhanced_hook_config.json").path },
            dePathProvider = { pkg -> File(deRoot, "$pkg/hyper_enhanced_hook_config.json").path }
        )

        val ceFile = File(ceRoot, "com.example.host/hyper_enhanced_hook_config.json").apply {
            parentFile?.mkdirs()
            writeText("""{"globalEnabled":true,"feature":true}""", Charsets.UTF_8)
        }
        ceFile.setLastModified(1_700_000_000_000L)

        val first = store.loadHostConfig("com.example.host")
        val second = store.loadHostConfig("com.example.host")
        assertSame(first, second)
        assertTrue(first.getBoolean("feature"))

        // Update file with changed content length and mtime -> cache invalidates automatically.
        ceFile.writeText("""{"globalEnabled":true,"feature":false,"extra":1}""", Charsets.UTF_8)
        ceFile.setLastModified(1_700_000_005_000L)

        val reloaded = store.loadHostConfig("com.example.host")
        assertFalse(reloaded.getBoolean("feature"))
        assertEquals(1, reloaded.getInt("extra"))

        // DE fallback when CE does not exist.
        File(deRoot, "com.example.dehost/hyper_enhanced_hook_config.json").apply {
            parentFile?.mkdirs()
            writeText("""{"globalEnabled":true,"deOnly":true}""", Charsets.UTF_8)
        }
        assertFalse(store.loadHostConfig("com.example.dehost", includeDeviceProtected = false).has("deOnly"))
        assertTrue(store.loadHostConfig("com.example.dehost", includeDeviceProtected = true).getBoolean("deOnly"))

        // System config loading + explicit invalidation.
        val sysFirst = store.loadSystemConfig()
        assertTrue(sysFirst.getBoolean("globalEnabled"))
        store.invalidateSystemConfig()
        sysFile.writeText("""{"globalEnabled":false}""", Charsets.UTF_8)
        sysFile.setLastModified(1_700_000_010_000L)
        assertFalse(store.loadSystemConfig().getBoolean("globalEnabled"))
    }

    @Test
    fun returnsEmptyJsonForCorruptedOrMissingFiles() {
        val store = HostConfigStore(
            systemConfigPath = File(tempDir.root, "missing_sys.json").path,
            cePathProvider = { pkg -> File(tempDir.root, "missing/$pkg.json").path },
            dePathProvider = { pkg -> File(tempDir.root, "missing_de/$pkg.json").path }
        )

        assertEquals(0, store.loadHostConfig("com.example.missing").length())

        val broken = tempDir.newFile("broken.json")
        broken.writeText("{not-json", Charsets.UTF_8)
        assertEquals(0, store.loadFile(broken).length())
    }
}
