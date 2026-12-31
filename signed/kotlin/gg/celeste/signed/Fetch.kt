package gg.celeste.signed

import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import java.io.IOException

/** no more is read than [limit]: an answer without an end would fill the memory */
suspend fun HttpClient.bytes(url: String, limit: Long): ByteArray = prepareGet(url).execute { response ->
    if (response.status != HttpStatusCode.OK) throw IOException("$url answered ${response.status}")
    response.bodyAsChannel().readRemaining(limit + 1).readByteArray().also { if (it.size > limit) throw NotOurs("$url is longer than it should be") }
}

suspend fun HttpClient.newestList(): ByteArray = bytes(SignedList.NEWEST + SignedList.LIST, SignedList.LONGEST)

suspend fun HttpClient.opened(list: ByteArray, product: String, keys: List<String>): SignedList =
    SignedList.open(list, String(bytes(SignedList.NEWEST + SignedList.SIGNATURE, SignedList.LONGEST)), product, keys)
