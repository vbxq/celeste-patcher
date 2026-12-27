package gg.celeste.manager

import com.google.devrel.gmscore.tools.apk.arsc.BinaryResourceFile
import gg.celeste.manager.installer.util.ArscUtil.strings
import gg.celeste.manager.installer.util.ArscUtil.withStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/**
 * On Discord's own file: DISCORD_BASE_APK is the path of a base.apk (tracker.vendetta.rocks/tracker/download/<version>/base).
 */
class PhoneNoticesTest {
    private val words = mapOf(
        "project_id" to "our-project",
        "gcm_defaultSenderId" to "123",
        "google_app_id" to "1:123:android:abc",
        "google_api_key" to "our-key",
        "google_storage_bucket" to "our-project.firebasestorage.app",
        "firebase_database_url" to "",
    )
    private lateinit var before: ByteArray

    @Before
    fun read() {
        val apk = System.getenv("DISCORD_BASE_APK")
        assumeTrue("DISCORD_BASE_APK is not set", apk != null)
        before = ZipFile(File(apk!!)).use { it.getInputStream(it.getEntry("resources.arsc")).readBytes() }
    }

    @Test
    fun theSixWordsBecomeOursAndNoOtherStringMoves() {
        val old = BinaryResourceFile(before).all()
        val new = BinaryResourceFile(BinaryResourceFile(before).withStrings(words)).all()
        assertEquals(words.mapValues { setOf(it.value) }, new.filterKeys { it in words })
        assertEquals(old.filterKeys { it !in words }, new.filterKeys { it !in words })
    }

    @Test
    fun aVersionWithoutOneOfTheWordsIsRefused() {
        assertThrows(IllegalStateException::class.java) {
            BinaryResourceFile(before).withStrings(words + ("not_in_the_app" to "x"))
        }
    }

    private fun BinaryResourceFile.all() = strings(AnyName)

    private object AnyName : AbstractSet<String>() {
        override val size = Int.MAX_VALUE
        override fun iterator() = emptyList<String>().iterator()
        override fun contains(element: String) = true
    }
}
