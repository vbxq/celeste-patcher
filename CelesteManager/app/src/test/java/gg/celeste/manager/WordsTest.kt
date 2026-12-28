package gg.celeste.manager

import gg.celeste.manager.installer.step.patching.PatchInviteLinksStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WordsTest {
    @Test
    fun theNameIsWrittenInBothWidthsAndNothingElseMoves() {
        val narrow = "Try Discord, free".toByteArray(Charsets.ISO_8859_1)
        val wide = "\u8bd5\u8bd5 Discord \u5417".toByteArray(Charsets.UTF_16LE)
        val bundle = narrow + wide
        val changed = PatchInviteLinksStep.rename(bundle, listOf(listOf(4, 1), listOf(narrow.size + 6, 2)))
        assertEquals("Try Celeste, free", String(bundle, 0, narrow.size, Charsets.ISO_8859_1))
        assertEquals("\u8bd5\u8bd5 Celeste \u5417", String(bundle, narrow.size, wide.size, Charsets.UTF_16LE))
        assertEquals(listOf(4 to 7, narrow.size + 6 to 14), changed.map { it[0] to it[1] })
    }

    @Test
    fun aPlaceWithoutTheNameStopsTheInstallation() {
        assertThrows(IllegalArgumentException::class.java) { PatchInviteLinksStep.rename("Try Matrix, free".toByteArray(), listOf(listOf(4, 1))) }
    }
}
