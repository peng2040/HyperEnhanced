package com.hyper.enhanced.hookkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class DexKitAsyncScannerTest {

    @Test
    fun cacheHitTakesFastPathWithoutSchedulingBackgroundScan() {
        val scanner = DexKitAsyncScanner()
        val scanCalled = AtomicBoolean(false)

        val outcome = scanner.resolveOrScanAsync(
            bucketKey = DexKitCacheBucket.bucketId("com.example.app", "1.0", 10L),
            fastCacheLookup = { "cached_descriptor" },
            scanAction = {
                scanCalled.set(true)
                "scanned_descriptor"
            }
        )

        assertTrue(outcome is DexKitScanOutcome.CacheHit)
        assertEquals("cached_descriptor", (outcome as DexKitScanOutcome.CacheHit).value)
        assertTrue(!scanCalled.get())
    }

    @Test
    fun asyncScanRunsOnLowPriorityDaemonThreadAndResetsBackoffOnSuccess() {
        val clock = AtomicLong(1_000L)
        val scanner = DexKitAsyncScanner(
            config = DexKitScanConfig(
                timeoutMs = 1_000L,
                initialBackoffMs = 5_000L,
                maxBackoffMs = 30_000L
            ),
            clockMs = { clock.get() }
        )
        val bucket = DexKitCacheBucket.bucketId("com.example.host", "3.1", 310L)

        // First scan fails -> records backoff.
        val failLatch = CountDownLatch(1)
        val failOutcome = AtomicReference<DexKitScanOutcome<String>>()
        val firstDispatch = scanner.submitAsyncScan<String>(
            bucketKey = bucket,
            scanAction = { throw IllegalStateException("dex parse error") },
            onComplete = {
                failOutcome.set(it)
                failLatch.countDown()
            }
        )
        assertTrue(firstDispatch is DexKitScanOutcome.Scheduled)
        assertTrue(failLatch.await(2, TimeUnit.SECONDS))
        assertTrue(scanner.awaitAll(2_000L))
        assertTrue(failOutcome.get() is DexKitScanOutcome.Failed)
        assertEquals(1, (failOutcome.get() as DexKitScanOutcome.Failed).consecutiveFailures)

        // Retry immediately during backoff -> rejected synchronously as BackedOff.
        clock.set(3_000L)
        val backedOff = scanner.submitAsyncScan(
            bucketKey = bucket,
            scanAction = { "should_not_run" },
            onComplete = {}
        )
        assertTrue(backedOff is DexKitScanOutcome.BackedOff)
        assertEquals(3_000L, (backedOff as DexKitScanOutcome.BackedOff).retryAfterMs)

        // Advance clock past backoff window -> scan executes on low-priority daemon thread and succeeds.
        clock.set(7_000L)
        val okLatch = CountDownLatch(1)
        val okOutcome = AtomicReference<DexKitScanOutcome<String>>()
        val workerIsDaemon = AtomicBoolean(false)
        val workerPriority = AtomicInteger(0)
        val callerName = Thread.currentThread().name
        val workerName = AtomicReference<String>()

        scanner.submitAsyncScan(
            bucketKey = bucket,
            scanAction = {
                val t = Thread.currentThread()
                workerName.set(t.name)
                workerIsDaemon.set(t.isDaemon)
                workerPriority.set(t.priority)
                "resolved_method"
            },
            onComplete = {
                okOutcome.set(it)
                okLatch.countDown()
            }
        )
        assertTrue(okLatch.await(2, TimeUnit.SECONDS))
        assertTrue(scanner.awaitAll(2_000L))
        assertTrue(okOutcome.get() is DexKitScanOutcome.Scanned)
        assertEquals("resolved_method", (okOutcome.get() as DexKitScanOutcome.Scanned).value)
        assertTrue(workerName.get() != callerName)
        assertTrue(workerIsDaemon.get())
        assertEquals(Thread.MIN_PRIORITY, workerPriority.get())
        assertNull(scanner.getBackoffState(bucket))
    }

    @Test
    fun timeoutCancelsTokenTriggersExponentialBackoffAndDeduplicatesInFlightBucket() {
        val clock = AtomicLong(10_000L)
        val scanner = DexKitAsyncScanner(
            config = DexKitScanConfig(
                timeoutMs = 80L,
                initialBackoffMs = 2_000L,
                maxBackoffMs = 10_000L,
                backoffMultiplier = 2.0
            ),
            clockMs = { clock.get() }
        )
        val bucket = DexKitCacheBucket.bucketId("com.example.slow", "9.0", 900L)
        val startedLatch = CountDownLatch(1)
        val cancelCallbackFired = AtomicBoolean(false)
        val outcomeLatch = CountDownLatch(1)
        val outcomeRef = AtomicReference<DexKitScanOutcome<String>>()

        val scheduled = scanner.submitAsyncScan(
            bucketKey = bucket,
            timeoutMs = 300L,
            scanAction = { token ->
                token.onCancel { cancelCallbackFired.set(true) }
                startedLatch.countDown()
                try {
                    Thread.sleep(5_000L)
                } catch (_: InterruptedException) {
                    // Expected on timeout cancellation.
                }
                "late_result"
            },
            onComplete = {
                outcomeRef.set(it)
                outcomeLatch.countDown()
            }
        )
        assertTrue(scheduled is DexKitScanOutcome.Scheduled)
        assertTrue(startedLatch.await(2, TimeUnit.SECONDS))

        // Concurrent request for the exact same bucket is deduplicated as InFlight.
        val dup = scanner.submitAsyncScan(
            bucketKey = bucket,
            scanAction = { "dup" },
            onComplete = {}
        )
        assertTrue(dup is DexKitScanOutcome.InFlight)

        assertTrue(outcomeLatch.await(2, TimeUnit.SECONDS))
        assertTrue(scanner.awaitAll(2_000L))
        assertTrue(cancelCallbackFired.get())
        val timedOut = outcomeRef.get()
        assertTrue(timedOut is DexKitScanOutcome.TimedOut)
        assertEquals(1, (timedOut as DexKitScanOutcome.TimedOut).consecutiveFailures)
        assertEquals(2_000L, timedOut.nextRetryDelayMs)

        // Advance clock past 1st backoff (2s) and fail a 2nd time -> exponential backoff doubles to 4s.
        clock.set(13_000L)
        val secondLatch = CountDownLatch(1)
        val secondOutcome = AtomicReference<DexKitScanOutcome<String>>()
        scanner.submitAsyncScan<String>(
            bucketKey = bucket,
            timeoutMs = 5_000L,
            scanAction = { throw RuntimeException("second failure") },
            onComplete = {
                secondOutcome.set(it)
                secondLatch.countDown()
            }
        )
        assertTrue(secondLatch.await(2, TimeUnit.SECONDS))
        assertTrue(scanner.awaitAll(2_000L))
        val failed2 = secondOutcome.get() as DexKitScanOutcome.Failed
        assertEquals(2, failed2.consecutiveFailures)
        assertEquals(4_000L, failed2.nextRetryDelayMs)
        assertNotNull(scanner.getBackoffState(bucket))

        // Manual resetBackoff clears cooldown immediately.
        scanner.resetBackoff(bucket)
        assertNull(scanner.getBackoffState(bucket))
    }
}
