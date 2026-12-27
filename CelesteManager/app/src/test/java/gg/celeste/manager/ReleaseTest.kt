package gg.celeste.manager

import gg.celeste.manager.network.dto.Release
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun release(assets: String) =
        json.decodeFromString<Release>("""{"tag_name":"v1.0.15","name":"v1.0.15","id":1,"assets":[$assets]}""")

    private val published = """{"name":"celeste.js","digest":"sha256:0f"},{"name":"CelesteManager.apk","size":3,"digest":"sha256:ab12"}"""

    @Test
    fun anotherManagerIsAnUpdate() = assertTrue(release(published).hasOtherManager("cd34"))

    @Test
    fun aReleaseWithTheInstalledManagerIsNone() = assertFalse(release(published).hasOtherManager("ab12"))

    @Test
    fun aReleaseThatDoesNotSayIsNone() {
        assertFalse(release("""{"name":"CelesteManager.apk","digest":null}""").hasOtherManager("ab12"))
        assertFalse(release("").hasOtherManager("ab12"))
    }
}
