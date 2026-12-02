package com.example.pulsecheck

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VideoCleanupTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun preservesOriginalWhenReplacementIsEmptyOrMissing() {
        val original = folder.newFile("clip.mp4").apply { writeText("evidence") }
        val replacement = folder.newFile("compiled.mp4")
        assertFalse(VideoCompilationService.deleteCompiledSegment(original, replacement))
        replacement.delete()
        assertFalse(VideoCompilationService.deleteCompiledSegment(original, replacement))
        assertTrue(original.exists())
    }

    @Test fun neverDeletesReplacementItself() {
        val file = folder.newFile("compiled.mp4").apply { writeText("evidence") }
        assertFalse(VideoCompilationService.deleteCompiledSegment(file, file))
        assertTrue(file.exists())
    }

    @Test fun removesOriginalOnlyWithNonemptyReplacement() {
        val original = folder.newFile("clip.mp4").apply { writeText("evidence") }
        val replacement = folder.newFile("compiled.mp4").apply { writeText("compiled evidence") }
        assertTrue(VideoCompilationService.deleteCompiledSegment(original, replacement))
        assertFalse(original.exists())
        assertTrue(replacement.exists())
    }
}
