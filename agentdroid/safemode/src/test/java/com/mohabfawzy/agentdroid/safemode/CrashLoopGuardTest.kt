package com.mohabfawzy.agentdroid.safemode

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CrashLoopGuardTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var clock = 0L
    private lateinit var file: File

    private fun guard(): CrashLoopGuard {
        if (!::file.isInitialized) file = File(tmp.root, "crash_guard")
        return CrashLoopGuard(file) { clock }
    }

    private fun crashAt(vararg times: Long) {
        val guard = guard()
        for (t in times) {
            clock = t
            guard.recordCrash()
        }
    }

    @Test
    fun threeCrashesWithinSixtySecondsEntersSafeMode() {
        crashAt(0, 20_000, 59_000)
        assertTrue(guard().isInSafeMode())
    }

    @Test
    fun threeCrashesSpanningSixtyOneSecondsDoesNot() {
        crashAt(0, 30_000, 61_000)
        assertFalse(guard().isInSafeMode())
    }

    @Test
    fun twoCrashesDoNot() {
        crashAt(0, 1_000)
        assertFalse(guard().isInSafeMode())
    }

    @Test
    fun outOfOrderTimestampsStillCount() {
        crashAt(50_000, 10_000, 40_000)
        assertTrue(guard().isInSafeMode())
    }

    @Test
    fun safeModeIsStickyUntilCleared() {
        crashAt(0, 20_000, 59_000)
        clock += 3_600_000
        val guard = guard()
        assertTrue(guard.isInSafeMode())
        guard.clear()
        assertFalse(guard.isInSafeMode())
    }

    @Test
    fun laterCrashDoesNotLeaveSafeMode() {
        // Safe mode is sticky: a crash an hour later must not push the
        // window past 60 s and silently switch safe mode off.
        crashAt(0, 20_000, 59_000, 3_600_000)
        assertTrue(guard().isInSafeMode())
    }

    @Test
    fun corruptFileIsTreatedAsEmpty() {
        file = File(tmp.root, "crash_guard")
        file.writeText("garbage")
        val guard = guard()
        assertFalse(guard.isInSafeMode())
        guard.recordCrash()
        assertFalse(guard.isInSafeMode())
    }

    @Test
    fun clearWithoutFileDoesNotThrow() {
        val guard = guard()
        guard.clear()
        assertFalse(guard.isInSafeMode())
    }

    @Test
    fun unexpectedExceptionWhileReadingIsTreatedAsEmpty() {
        // Not an IOException: e.g. a SecurityException from the file system.
        val hostile = object : File(tmp.root, "crash_guard") {
            override fun isFile(): Boolean = throw SecurityException("denied")
        }
        val guard = CrashLoopGuard(hostile) { clock }
        assertFalse(guard.isInSafeMode())
    }

    @Test
    fun guardFileThatIsADirectoryIsTreatedAsEmpty() {
        file = File(tmp.root, "crash_guard").also { it.mkdir() }
        assertFalse(guard().isInSafeMode())
    }
}
