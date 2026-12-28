package gg.celeste.manager

import gg.celeste.manager.installer.util.HermesText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/** On Discord's own file where one is needed: DISCORD_BASE_APK, as in [PhoneNoticesTest]. */
class HermesTextTest {
    @Test
    fun onlyWhatAPersonReadsIsASentence() {
        for (read in listOf("Try Discord, free", "Discordにようこそ", "Open Discord!", "You left Discord.")) {
            assertTrue(read, HermesText.isSentence(read))
        }
        for (kept in listOf(
            "Discord", "DiscordNative", "X-Discord-Locale", "Discord Android", "https://discord.com/Discord", "modules/Discord Main.tsx",
            "assets/a Discord.png", "Discord-Android/359024;RNA", "function Discord() { return 1 }", "[Discord] no such thing",
            "Discord must be there", "(Discord| )$",
        )) assertFalse(kept, HermesText.isSentence(kept))
    }

    @Test
    fun theNameChangesInTheSentencesOfTheAppAndNowhereElse() {
        val before = HermesText(bundle())
        val after = HermesText(bundle())
        val spots = after.sentences("Discord")
        assertTrue("${spots.size} places", spots.size > 60)
        System.getenv("SPOTS_OUT")?.let { out -> File(out).writeText(spots.joinToString(",", "[", "]") { "[${it.at},${it.step}]" }) }
        after.write(spots, "Celeste")
        for (i in 0 until before.count) {
            val was = before.text(i)
            val now = after.text(i)
            if (was == now) continue
            assertFalse(was, before.isIdentifier(i))
            assertTrue(was, HermesText.isSentence(was))
            assertEquals(was.replace("Discord", "Celeste"), now)
        }
    }

    @Test
    fun aNameThatSharesItsLettersWithAnInvitationKeepsARightHash() {
        val text = HermesText(bundle())
        text.assertHashes()
        assertTrue(text.replaceEverywhere("discord.gg/", "celeste.gg/").isNotEmpty())
        assertTrue(text.replaceEverywhere("hTKzmak", "vJApcb3").isNotEmpty())
        text.assertHashes()
    }

    private fun HermesText.assertHashes() {
        var nth = 0
        for (i in 0 until count) if (isIdentifier(i)) assertEquals(text(i), hash(i), keptHash(nth++))
    }

    private fun bundle(): ByteArray {
        val apk = System.getenv("DISCORD_BASE_APK")
        assumeTrue("DISCORD_BASE_APK is not set", apk != null)
        return ZipFile(File(apk!!)).use { it.getInputStream(it.getEntry("assets/index.android.bundle")).readBytes() }
    }
}
