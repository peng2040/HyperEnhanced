package com.hyper.enhanced.hook

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactsBusinessHallAdBlockConfigTest {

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
}
