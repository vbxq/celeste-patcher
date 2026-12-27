package gg.celeste.manager.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Release(
    @SerialName("tag_name") val tagName: String,
    @SerialName("name") val versionName: String,
    val assets: List<Asset> = emptyList()
) {
    @Serializable
    data class Asset(
        val name: String,
        val digest: String? = null
    )

    /**
     * Whether this release's CelesteManager is another file than the one with [ownSha256].
     * Tags do not follow the manager's own version, and a release may only change the bundle.
     */
    fun hasOtherManager(ownSha256: String): Boolean {
        val digest = assets.firstOrNull { it.name == "CelesteManager.apk" }?.digest ?: return false
        return digest.startsWith("sha256:") && !digest.removePrefix("sha256:").equals(ownSha256, ignoreCase = true)
    }
}
