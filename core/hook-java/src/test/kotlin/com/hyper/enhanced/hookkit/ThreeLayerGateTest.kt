package com.hyper.enhanced.hookkit

import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreeLayerGateTest {

    @Test
    fun enablesOnlyWhenAllThreeLayersAreTrue() {
        val allTrue = JSONObject(
            """{"globalEnabled":true,"master":true,"sub":true}"""
        )
        assertTrue(ThreeLayerGate.isEnabled(allTrue, "master", "sub"))

        val globalOff = JSONObject(
            """{"globalEnabled":false,"master":true,"sub":true}"""
        )
        assertFalse(ThreeLayerGate.isEnabled(globalOff, "master", "sub"))

        val masterOff = JSONObject(
            """{"globalEnabled":true,"master":false,"sub":true}"""
        )
        assertFalse(ThreeLayerGate.isEnabled(masterOff, "master", "sub"))

        val subOff = JSONObject(
            """{"globalEnabled":true,"master":true,"sub":false}"""
        )
        assertFalse(ThreeLayerGate.isEnabled(subOff, "master", "sub"))
    }

    @Test
    fun respectsDefaultsWhenKeysAreMissing() {
        val empty = JSONObject()
        assertTrue(ThreeLayerGate.isEnabled(empty, "master", "sub"))
        assertFalse(ThreeLayerGate.isEnabled(empty, "master", "sub", defaultSub = false))
        assertTrue(ThreeLayerGate.isGlobalAndMasterEnabled(empty, "master"))
        assertFalse(
            ThreeLayerGate.isGlobalAndMasterEnabled(
                JSONObject("""{"master":false}"""),
                "master"
            )
        )
    }
}
