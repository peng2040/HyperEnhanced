package com.hyper.enhanced

import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.superlyric.SuperLyricConstants
import org.junit.Assert.assertEquals
import org.junit.Test

class SuperLyricIntegrationConsistencyTest {

    @Test
    fun coreRootAndSuperLyricConstantsStayInSync() {
        assertEquals(14, SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES.size)
        assertEquals(
            SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES,
            HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES.toSet()
        )
        assertEquals(
            SuperLyricConstants.SYSTEM_HEALTH_KEY,
            HyperOsEnvironment.KEY_SUPERLYRIC_SYSTEM_HEALTH
        )
        assertEquals(
            SuperLyricConstants.PKG_STANDALONE,
            HyperOsEnvironment.PKG_SUPERLYRIC_STANDALONE
        )
        assertEquals(
            SuperLyricConstants.KEY_GROUP,
            HyperOsEnvironment.KEY_SUPERLYRIC_GROUP
        )
    }
}
