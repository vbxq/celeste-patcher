package gg.celeste.manager

import gg.celeste.manager.installer.util.ManifestPatcher
import gg.celeste.manager.ui.activity.LinkActivity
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

    @Test
    fun placesOfTheAppGoToItAndPagesToTheBrowser() {
        for (path in listOf("fun", "invite/fun", "channels/1/2", "template/abc", "events/1/2")) assertEquals(path, true, LinkActivity.isForApp(path.split("/")))
        for (path in listOf("terms", "download", "api/v9/gateway", "some/page", "Terms")) assertEquals(path, false, LinkActivity.isForApp(path.split("/")))
        assertEquals(false, LinkActivity.isForApp(emptyList()))
    }
}
