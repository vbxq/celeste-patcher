package gg.celeste.manager

import gg.celeste.signed.Ed25519
import gg.celeste.signed.Kept
import gg.celeste.signed.SignedList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** signed/cases.json, that every reader of a signed list judges the same */
class SignedListTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val all = Json.parseToJsonElement(File("../../signed/cases.json").readText()).jsonObject
    private val keys = (all["keys"] as JsonArray).map { it.text() }
    private val product = all["product"].text()
    private val file = all["file"].text()
    private val cases = all["cases"]!!.jsonArray.map { it.jsonObject }

    private fun JsonElement?.text() = this!!.jsonPrimitive.content
    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun kept(name: String) = Kept(File(folder.root, name), file, product, keys)
    private fun case(name: String) = cases.single { it["name"].text() == name }
    private fun JsonObject.opened() = SignedList.open(this["list"].text().toByteArray(), this["signature"].text(), product, this@SignedListTest.keys)

    /** a phone that holds nothing, or a release above or below, is offered this one */
    private fun taken(case: JsonObject, kept: Kept): Boolean = runCatching {
        val list = case.opened()
        val body = case["body"].text().toByteArray()
        val before = case["held"]
        if (before != null && before !is JsonNull) {
            val (number, rank) = before.jsonObject["number"]!!.jsonPrimitive.long to before.jsonObject["rank"]!!.jsonPrimitive.long
            if (list.rank < rank || list.rank.toLong() == rank && list.file(file).number <= number) return false
        }
        kept.keep(kept.offer(list, null)!!, body, null)
    }.isSuccess

    @Test
    fun everyCaseIsJudgedAsItSays() {
        for ((n, case) in cases.withIndex()) {
            val kept = kept("$n")
            assertEquals(case["name"].text(), case["take"]!!.jsonPrimitive.boolean, taken(case, kept))
            assertEquals("${case["name"].text()}: what is kept", case["take"]!!.jsonPrimitive.boolean, kept.now() != null)
        }
    }

    @Test
    fun theSignaturesOfTheStandard() {
        for (vector in all["rfc8032"]!!.jsonArray.map { it.jsonObject }) {
            val (key, message, signature) = listOf("key", "message", "signature").map { bytes(vector[it].text()) }
            assertEquals(true, Ed25519.signed(key, message, signature))
            assertEquals(false, Ed25519.signed(key, message + 1, signature))
        }
    }

    @Test
    fun onlyWhatIsAboveIsOffered() {
        val kept = kept("above")
        val first = case("the first one").opened()
        val body = case("the first one")["body"].text().toByteArray()
        kept.keep(kept.offer(first, null)!!, body, null)
        assertNull("the same again", kept.offer(first, kept.now()))
        assertNull("under the floor", kept.offer(first, null, floor = 13))
        val spare = case("signed by the spare key").opened()
        kept.keep(kept.offer(spare, kept.now())!!, body, kept.now())
        assertNull("the first key after the spare one", kept.offer(first, kept.now()))
        assertEquals(1, kept.now()!!.list.rank)
    }

    @Test
    fun whatIsKeptIsLookedAtAgainAndSurvivesARefusal() {
        val kept = kept("again")
        val good = case("the first one")
        val body = good["body"].text().toByteArray()
        kept.keep(kept.offer(good.opened(), null)!!, body, null)
        val spare = kept.offer(case("signed by the spare key").opened(), kept.now())!!
        assertEquals(true, runCatching { kept.keep(spare, body.copyOf(10), kept.now()) }.isFailure)
        assertEquals("what was there is still whole", 0, kept.now()!!.list.rank)
        val file = kept.now()!!.file
        file.appendText("x")
        assertNull("changed since", kept.now())
        file.writeBytes(body)
        assertEquals(true, kept.now() != null)
        File(file.parentFile, "${this.file}.signed").writeText("cut")
        assertNull("its list cut", kept.now())
    }

    @Test
    fun aReleaseIsAboveByItsKeyThenByItsVersion() {
        val (first, ten, spare) = listOf("the first one", "ten is more than nine", "signed by the spare key").map { case(it).opened() }
        assertEquals(listOf(true, false, false, true, false), listOf(ten.isAbove(first), first.isAbove(ten), first.isAbove(first), spare.isAbove(ten), ten.isAbove(spare)))
    }
}
