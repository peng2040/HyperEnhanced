package com.hyper.enhanced.systemtweaks.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactsBusinessHallAdBlockConfigTest {

    // Mirrors RecyclerView.Adapter + obfuscated ContainerAdapter (t4.b)
    abstract class FakeRecyclerViewAdapter {
        abstract fun o(): Int
    }

    class FakeCommonProduct
    class FakeContactNoCard

    @Suppress("unused")
    class FakeContainerAdapter : FakeRecyclerViewAdapter() {
        private val product: FakeCommonProduct? = null
        private val noCard: FakeContactNoCard? = null

        @Suppress("FunctionName")
        fun R(): Int = 99

        override fun o(): Int = 3
    }

    @Suppress("unused")
    class FakeOtherAdapter : FakeRecyclerViewAdapter() {
        private val product: FakeCommonProduct? = null

        override fun o(): Int = 1
    }

    // Mirrors DialogFragment (androidx.fragment.app.j) obfuscated dismissInternal
    open class FakeDialogFragment {
        var lastArgs: Triple<Boolean, Boolean, Boolean>? = null

        @Suppress("FunctionName", "unused")
        private fun X1(allowStateLoss: Boolean, fromOnDismiss: Boolean, immediate: Boolean) {
            lastArgs = Triple(allowStateLoss, fromOnDismiss, immediate)
        }
    }

    class FakeRecommendDialog : FakeDialogFragment()

    @Test
    fun defaultsToEnabledWhenConfigMissingOrMalformed() {
        assertTrue(ContactsBusinessHallConfig.parseFromJson(null).isEffective)
        assertTrue(ContactsBusinessHallConfig.parseFromJson("").isEffective)
        assertTrue(ContactsBusinessHallConfig.parseFromJson("{}").isEffective)
        assertTrue(ContactsBusinessHallConfig.parseFromJson("not-json").isEffective)
    }

    @Test
    fun respectsThreeLayerGating() {
        assertTrue(
            ContactsBusinessHallConfig.parseFromJson(
                """{"globalEnabled":true,"contactsMasterEnabled":true,"contactsBlockBusinessHallAds":true}"""
            ).isEffective
        )
        assertFalse(
            ContactsBusinessHallConfig.parseFromJson(
                """{"globalEnabled":false,"contactsMasterEnabled":true,"contactsBlockBusinessHallAds":true}"""
            ).isEffective
        )
        assertFalse(
            ContactsBusinessHallConfig.parseFromJson(
                """{"globalEnabled":true,"contactsMasterEnabled":false,"contactsBlockBusinessHallAds":true}"""
            ).isEffective
        )
        assertFalse(
            ContactsBusinessHallConfig.parseFromJson(
                """{"globalEnabled":true,"contactsMasterEnabled":true,"contactsBlockBusinessHallAds":false}"""
            ).isEffective
        )
    }

    @Test
    fun offlineBypassRespectsIndependentThreeLayerGating() {
        assertTrue(ContactsBusinessHallConfig.parseFromJson(null).isOfflineBypassEffective)
        assertTrue(
            ContactsBusinessHallConfig.parseFromJson(
                """{"globalEnabled":true,"contactsMasterEnabled":true,"contactsBlockBusinessHallAds":false,"contactsDisableOfflineConfig":true}"""
            ).isOfflineBypassEffective
        )
        assertFalse(
            ContactsBusinessHallConfig.parseFromJson(
                """{"globalEnabled":false,"contactsMasterEnabled":true,"contactsDisableOfflineConfig":true}"""
            ).isOfflineBypassEffective
        )
        assertFalse(
            ContactsBusinessHallConfig.parseFromJson(
                """{"globalEnabled":true,"contactsMasterEnabled":false,"contactsDisableOfflineConfig":true}"""
            ).isOfflineBypassEffective
        )
        assertFalse(
            ContactsBusinessHallConfig.parseFromJson(
                """{"globalEnabled":true,"contactsMasterEnabled":true,"contactsDisableOfflineConfig":false}"""
            ).isOfflineBypassEffective
        )
    }

    @Test
    fun findsObfuscatedAbstractItemCountAndIgnoresOtherIntGetters() {
        val baseMethod = ContactsBusinessHallAdBlockHook.findAbstractZeroArgIntMethod(
            FakeRecyclerViewAdapter::class.java
        )
        assertNotNull(baseMethod)
        assertEquals("o", baseMethod!!.name)

        val resolvedOnAdapter = FakeContainerAdapter::class.java.getDeclaredMethod(baseMethod.name)
        assertEquals("o", resolvedOnAdapter.name)
        assertEquals(3, resolvedOnAdapter.invoke(FakeContainerAdapter()))
    }

    @Test
    fun fingerprintsContainerAdapterByFieldTypes() {
        assertTrue(
            ContactsBusinessHallAdBlockHook.isBusinessHallContainerAdapter(
                adapterClass = FakeContainerAdapter::class.java,
                baseAdapterClass = FakeRecyclerViewAdapter::class.java,
                commonProductClass = FakeCommonProduct::class.java,
                contactNoCardClass = FakeContactNoCard::class.java,
                packageDataListenerClass = null
            )
        )
        assertFalse(
            ContactsBusinessHallAdBlockHook.isBusinessHallContainerAdapter(
                adapterClass = FakeOtherAdapter::class.java,
                baseAdapterClass = FakeRecyclerViewAdapter::class.java,
                commonProductClass = FakeCommonProduct::class.java,
                contactNoCardClass = FakeContactNoCard::class.java,
                packageDataListenerClass = null
            )
        )
    }

    @Test
    fun findsAndInvokesObfuscatedDismissInternalWithAllowStateLoss() {
        val dialog = FakeRecommendDialog()
        val method = ContactsBusinessHallAdBlockHook.findDismissInternalMethod(dialog.javaClass)
        assertNotNull(method)
        assertEquals("X1", method!!.name)

        method.isAccessible = true
        method.invoke(dialog, true, false, false)
        assertEquals(Triple(true, false, false), dialog.lastArgs)
    }

    @Test
    fun filtersOnlyBlockedViewTypesAndPreservesKeptTypes() {
        val items = ArrayList(listOf(10, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9))
        assertTrue(ContactsBusinessHallAdBlockHook.filterBlockedViewTypes(items))
        assertEquals(listOf(10, 0, 1, 5, 8, 9), items)
        assertFalse(ContactsBusinessHallAdBlockHook.filterBlockedViewTypes(items))
    }
}
