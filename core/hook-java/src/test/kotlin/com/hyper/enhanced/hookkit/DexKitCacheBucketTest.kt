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
    fun supportsVersionNameAndVersionCodeBucketing() {
        assertEquals("2.4.1-20401", DexKitCacheBucket.versionTag("2.4.1", 20401L))
        assertEquals(
            "com.example.app:2.4.1-20401",
            DexKitCacheBucket.bucketId("com.example.app", "2.4.1", 20401L)
        )
        val scoped = DexKitCacheBucket.scopeKey("com.example.app", "2.4.1", 20401L, "cls_ad")
        assertEquals("com.example.app:2.4.1-20401/cls_ad", scoped)

        val dbName = DexKitCacheBucket.dbFileName("com.example.app", "2.4.1", 20401L, "xiaoai")
        assertEquals("xiaoai_com.example.app_2.4.1-20401.db", dbName)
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
