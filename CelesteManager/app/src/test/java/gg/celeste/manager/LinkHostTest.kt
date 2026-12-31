package gg.celeste.manager

import gg.celeste.links.Links.Place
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

    private fun place(path: String) = LinkActivity.LINKS.place(path.split("/"))

    @Test
    fun aPageOfTheSiteOpensInTheBrowser() {
        for (page in BuildConfig.LINK_PAGES) for (path in listOf(page, page.uppercase(), "$page/", "$page/some/thing")) assertEquals(path, Place.BROWSER, place(path))
        for (path in listOf("authorize-ip", "verify", "reset", "wasntme/some-word", "account-revert", "forgot", "help", "help/12-an-article", "blog", "fr/blog", "download", "terms", "fr", "login", "register", "servers/123", "connections/github/authorize", "oauth2/authorize", "settings/premium", "gifts/abc"))
            assertEquals(path, Place.BROWSER, place(path))
    }

    @Test
    fun aPlaceOfTheAppOpensInIt() {
        for (path in listOf("invite/fun", "Invite/Fun", "channels/1/2", "channels/@me/2/3", "users/1", "template/abc", "events/1/2", "ra/abc", "shop", "quests/1", "app")) assertEquals(path, Place.APP, place(path))
    }

    @Test
    fun anInvitationIsKnownByItsCodeAndAServersOwnAddressIsAskedOf() {
        for (code in listOf("Zf3kQm9P", "abcdefg2", "aBcdefgh")) assertEquals(code, Place.APP, place(code))
        for (word in listOf("fun", "my-server", "newest-page", "download2", "abcdefgh")) assertEquals(word, Place.MAYBE_A_SERVER, place(word))
    }

    @Test
    fun whatNobodyKnowsGoesToTheBrowser() {
        for (path in listOf("", "some/page", "a.page", "x", "a_word", "a-word-longer-than-any-server-may-take", "invite", "channels", "%20")) assertEquals(path, Place.BROWSER, place(path))
        assertEquals(Place.BROWSER, LinkActivity.LINKS.place(emptyList()))
    }

    @Test
    fun aQuestionThatIsNotAnsweredInTimeOrFailsIsNoClearNo() {
        assertEquals(true, LinkActivity.trueWithin(5000) { true })
        assertEquals(false, LinkActivity.trueWithin(5000) { false })
        assertEquals(false, LinkActivity.trueWithin(5000) { throw SecurityException("no network allowed") })
        val since = System.nanoTime()
        assertEquals(false, LinkActivity.trueWithin(200) { Thread.sleep(6000); true })
        assertEquals("one limit for the whole question", true, System.nanoTime() - since < 3_000_000_000)
    }

    @Test
    fun onlyOurOwnAddressesAreTaken() {
        for ((scheme, host) in listOf("https" to "celeste.gg", "HTTPS" to "Celeste.gg", "https" to "alpha.celeste.gg")) assertEquals(true, LinkActivity.ours(scheme, host))
        for ((scheme, host) in listOf("file" to "celeste.gg", "http" to "celeste.gg", "https" to "celeste.gg.example.com", "https" to "example.com", "https" to null, null to "celeste.gg")) assertEquals(false, LinkActivity.ours(scheme, host))
    }
}
