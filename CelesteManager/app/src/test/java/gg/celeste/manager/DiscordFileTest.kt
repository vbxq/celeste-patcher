package gg.celeste.manager

import gg.celeste.manager.installer.util.DiscordFile
import gg.celeste.manager.installer.util.ModuleFile
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile

/** On Discord's own file: DISCORD_BASE_APK, as in [PhoneNoticesTest], and DISCORD_VERSION, its version code. */
class DiscordFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var apk: File
    private lateinit var version: String

    @Before
    fun find() {
        assumeTrue("DISCORD_BASE_APK or DISCORD_VERSION is not set", System.getenv("DISCORD_BASE_APK") != null && System.getenv("DISCORD_VERSION") != null)
        apk = File(System.getenv("DISCORD_BASE_APK")!!)
        version = System.getenv("DISCORD_VERSION")!!
    }

    @Test
    fun discordsOwnFileIsTaken() = DiscordFile.check(apk, version)

    @Test
    fun anotherVersionIsRefusedThoughDiscordSignedIt() {
        assertThrows(IllegalStateException::class.java) { DiscordFile.check(apk, "354012") }
    }

    @Test
    fun oneByteChangedOnTheWayIsRefused() {
        val touched = apk.copyTo(folder.newFile("touched.apk"), overwrite = true)
        RandomAccessFile(touched, "rw").use {
            it.seek(it.length() / 2)
            val was = it.read()
            it.seek(it.length() / 2)
            it.write(was xor 1)
        }
        assertThrows(IllegalStateException::class.java) { DiscordFile.check(touched, version) }
    }

    @Test
    fun aFileSignedBySomebodyElseIsRefused() {
        val other = System.getenv("OTHER_APK")
        assumeTrue("OTHER_APK is not set", other != null)
        val refusal = assertThrows(IllegalStateException::class.java) { DiscordFile.check(File(other!!), version) }
        assertTrue(refusal.message, "not signed by Discord" in refusal.message!!)
    }

    @Test
    fun aModuleFromBeforeThisInstallerIsRefusedAndOneOfSomebodyElseToo() {
        val old = System.getenv("OTHER_APK")
        assumeTrue("OTHER_APK is not set", old != null)
        val refusal = assertThrows(IllegalStateException::class.java) { ModuleFile.check(File(old!!), File(old)) }
        assertTrue(refusal.message, "this installer needs" in refusal.message!!)
        val foreign = assertThrows(IllegalStateException::class.java) { ModuleFile.check(apk, File(old!!)) }
        assertTrue(foreign.message, "not signed as the installer" in foreign.message!!)
    }

    @Test
    fun theModuleOfTheReleaseBeforeIsRefused() {
        val last = System.getenv("LAST_MODULE")
        assumeTrue("LAST_MODULE is not set", last != null)
        val refusal = assertThrows(IllegalStateException::class.java) { ModuleFile.check(File(last!!), File(last)) }
        assertTrue(refusal.message, "this installer needs" in refusal.message!!)
    }
}
