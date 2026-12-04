package com.mohabfawzy.agentdroid.safemode

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CrashRecorderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var original: Thread.UncaughtExceptionHandler? = null

    @Before
    fun saveHandler() {
        original = Thread.getDefaultUncaughtExceptionHandler()
    }

    @After
    fun restoreHandler() {
        Thread.setDefaultUncaughtExceptionHandler(original)
    }

    @Test
    fun recordsCrashBeforeDelegating() {
        val file = File(tmp.root, "crash_guard")
        var linesSeenByPrevious = -1
        var delegated: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            // The process dies right after the platform handler runs, so the
            // crash must already be on disk when we get here.
            linesSeenByPrevious = file.readLines().count { it.isNotBlank() }
            delegated = e
        }

        CrashRecorder.install(CrashLoopGuard(file) { 1_000L })
        val boom = IllegalStateException("boom")
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), boom)

        assertEquals(1, linesSeenByPrevious)
        assertSame(boom, delegated)
    }

    @Test
    fun delegatesEvenWhenRecordingFails() {
        // A directory where the file should be makes the write fail.
        val dir = File(tmp.root, "crash_guard").apply { mkdirs() }
        var delegated = false
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> delegated = true }

        CrashRecorder.install(CrashLoopGuard(dir) { 1_000L })
        Thread.getDefaultUncaughtExceptionHandler()!!
            .uncaughtException(Thread.currentThread(), RuntimeException())

        assertTrue(delegated)
    }
}
