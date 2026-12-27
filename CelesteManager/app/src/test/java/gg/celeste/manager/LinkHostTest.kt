package gg.celeste.manager

import gg.celeste.manager.installer.util.ManifestPatcher
import org.junit.Assert.assertEquals
import org.junit.Test

class LinkHostTest {
    @Test
    fun linksOfDiscordBecomeOurs() {
        for (host in listOf("discord.com", "discord.gg", "discord.gift", "discord.new")) assertEquals("celeste.gg", ManifestPatcher.linkHost(host))
        assertEquals("alpha.celeste.gg", ManifestPatcher.linkHost("*.discord.com"))
    }

    @Test
    fun otherHostsStay() {
        for (host in listOf("app", "action", "sdk")) assertEquals(host, ManifestPatcher.linkHost(host))
    }
}
