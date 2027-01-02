package com.hyper.enhanced.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PifConfigCodecTest {

    @Test
    fun parseAndEncodePropRoundTripPreservesExtraFields() {
        val raw = """
            # comment line
            FINGERPRINT=google/stallion_beta/stallion:CANARY/ZP11.260918.007/16484274:user/release-keys
            MANUFACTURER=Google
            MODEL=Pixel 10a
            SECURITY_PATCH=2026-10-05
            DEVICE_INITIAL_SDK_INT=35
            CUSTOM_EXTRA=keep_me
            spoofBuild=true
            spoofProps=true
            spoofProvider=false
            spoofSignature=false
            spoofVendingBuild=true
            spoofVendingSdk=true
            DEBUG=false
        """.trimIndent()

        val (fmt, model) = PifConfigCodec.parseAuto(raw).getOrThrow()
        assertEquals(PifFormat.PROP, fmt)
        assertEquals("Pixel 10a", model.model)
        assertEquals("2026-10-05", model.securityPatch)
        assertEquals("35", model.deviceInitialSdkInt)
        assertTrue(model.spoofBuild)
        assertFalse(model.spoofProvider)
        assertEquals("keep_me", model.extraFields["CUSTOM_EXTRA"])

        val encoded = PifConfigCodec.encode(model, PifFormat.PROP)
        assertTrue(encoded.contains("CUSTOM_EXTRA=keep_me"))
        assertTrue(encoded.contains("spoofVendingSdk=true"))
        assertTrue(encoded.contains("DEBUG=false"))
    }

    @Test
    fun parseAndEncodeJsonRoundTrip() {
        val raw = """
            {
              "FINGERPRINT": "google/komodo_beta/komodo:16/BP22.250103.008/12938471:user/release-keys",
              "MANUFACTURER": "Google",
              "MODEL": "Pixel 9 Pro XL",
              "SECURITY_PATCH": "2026-02-05",
              "FIRST_API_LEVEL": "34",
              "spoofBuild": true,
              "spoofProps": false,
              "BRAND": "google"
            }
        """.trimIndent()

        val (fmt, model) = PifConfigCodec.parseAuto(raw).getOrThrow()
        assertEquals(PifFormat.JSON, fmt)
        assertEquals("34", model.deviceInitialSdkInt)
        assertFalse(model.spoofProps)
        assertEquals("google", model.extraFields["BRAND"])

        val encodedJson = PifConfigCodec.encode(model, PifFormat.JSON)
        val (reFmt, reModel) = PifConfigCodec.parseAuto(encodedJson).getOrThrow()
        assertEquals(PifFormat.JSON, reFmt)
        assertEquals("Pixel 9 Pro XL", reModel.model)
        assertEquals("google", reModel.extraFields["BRAND"])
    }

    @Test
    fun applyCandidateKeepsExistingSpoofSwitches() {
        val current = PifConfigModel(
            fingerprint = "old",
            model = "Old",
            securityPatch = "2025-01-01",
            spoofBuild = false,
            spoofProvider = true,
            debug = true
        )
        val candidate = PixelBetaCandidate(
            model = "Pixel 10a",
            device = "stallion",
            product = "stallion_beta",
            buildId = "ZP11.260918.007",
            fingerprint = "google/stallion_beta/stallion:CANARY/ZP11.260918.007/16484274:user/release-keys",
            securityPatch = "2026-10-05",
            channelLabel = "Android 17 Canary"
        )
        val updated = PifConfigCodec.applyFingerprintCandidate(current, candidate)
        assertEquals(candidate.fingerprint, updated.fingerprint)
        assertEquals("Pixel 10a", updated.model)
        assertEquals("2026-10-05", updated.securityPatch)
        assertFalse(updated.spoofBuild)
        assertTrue(updated.spoofProvider)
        assertTrue(updated.debug)
    }

    @Test
    fun parseGoogleBetaOtaHtmlExtractsCandidates() {
        val versionsHtml = """
            <a href="/about/versions/16/download-ota">Android 16</a>
            <a href="/about/versions/17/download-ota">Android 17</a>
        """.trimIndent()
        assertEquals("/about/versions/17/download-ota", PifConfigCodec.extractLatestBetaOtaPagePath(versionsHtml))

        val otaHtml = """
            <h2>Android 17 Canary</h2>
            <p>Security patch level: 2026-10-05</p>
            <table>
              <tr>
                <td>Pixel 10a</td>
                <td><a href="https://dl.google.com/developers/android/canary/images/ota/stallion_beta-ota-ZP11.260918.007-16484274.zip">Download</a></td>
              </tr>
            </table>
        """.trimIndent()
        val list = PifConfigCodec.parseGoogleBetaOtaHtml(otaHtml)
        assertEquals(1, list.size)
        assertEquals("Pixel 10a", list[0].model)
        assertEquals("2026-10-05", list[0].securityPatch)
        assertTrue(list[0].fingerprint.startsWith("google/stallion_beta/stallion:CANARY/ZP11.260918.007/"))
    }

    @Test
    fun parsePropRejectsGarbageAndEncodeStripsNewlines() {
        assertTrue(PifConfigCodec.parseAuto("<html>404 Not Found</html>").isFailure)
        assertTrue(PifConfigCodec.parseAuto("# only comments").isFailure)
        val encoded = PifConfigCodec.encode(
            PifConfigModel(
                fingerprint = "fp\r\nEVIL=1",
                model = "Pixel\n9",
                securityPatch = "2026-10-05\r\n",
                extraFields = mapOf("CUSTOM" to "val\nue")
            ),
            PifFormat.PROP
        )
        assertFalse(encoded.lineSequence().any { it.startsWith("EVIL=") })
        assertTrue(encoded.contains("FINGERPRINT=fpEVIL=1"))
        assertTrue(encoded.contains("MODEL=Pixel9"))
        assertTrue(encoded.contains("CUSTOM=value"))
    }

    @Test
    fun parseGoogleBetaOtaHtmlHandlesInlineTagsAndAbsoluteLinks() {
        val versionsHtml = """<a href='https://developer.android.com/about/versions/17/download-ota'>Android 17</a>"""
        assertEquals(
            "https://developer.android.com/about/versions/17/download-ota",
            PifConfigCodec.extractLatestBetaOtaPagePath(versionsHtml)
        )
        val otaHtml = """
            <h2>Android 17 Beta 1</h2>
            <p>Security patch level: 2026-10-05</p>
            <table>
              <tr>
                <td><span>Pixel 9 Pro</span></td>
                <td><a href='https://dl.google.com/caiman_beta-ota-BP22.250103.008-12938471.zip'>OTA</a></td>
              </tr>
            </table>
        """.trimIndent()
        val list = PifConfigCodec.parseGoogleBetaOtaHtml(otaHtml)
        assertEquals(1, list.size)
        assertEquals("Pixel 9 Pro", list[0].model)
        assertEquals("caiman", list[0].device)
    }
}
