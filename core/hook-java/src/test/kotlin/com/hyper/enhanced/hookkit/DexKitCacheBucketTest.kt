package com.hyper.enhanced.hookkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DexKitCacheBucketTest {

    @Test
    fun isolatesKeysByPackageAndVersionBucket() {
        val p1 = DexKitCacheBucket.keyPrefix("com.example.app", "1.0.0")
        val p2 = DexKitCacheBucket.keyPrefix("com.example.app", "2.0.0")

        val k1 = DexKitCacheBucket.scopeKey("com.example.app", "1.0.0", "method_a")
        val k2 = DexKitCacheBucket.scopeKey("com.example.app", "2.0.0", "method_a")

        assertTrue(k1 != k2)
        assertEquals("method_a", DexKitCacheBucket.unscopeKey(p1, k1))
        assertNull(DexKitCacheBucket.unscopeKey(p2, k1))
    }

    @Test
    fun sanitizesDbFileName() {
        val fileName = DexKitCacheBucket.dbFileName("com.example/app", "1.2..3 (beta)", "passkey")
        assertTrue(fileName.startsWith("passkey_"))
        assertTrue(fileName.endsWith(".db"))
        assertTrue(!fileName.contains("/"))
        assertTrue(!fileName.contains(".."))
        assertTrue(!fileName.contains(" "))
    }
}
