package app.daystride.update

import app.daystride.data.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** The publishing workflow accepts the same ordered subset of SemVer. */
data class Version(
    val major: Int, val minor: Int, val patch: Int, val stage: Int, val revision: Int,
) : Comparable<Version> {
    override fun compareTo(other: Version) = compareValuesBy(
        this, other, Version::major, Version::minor, Version::patch, Version::stage, Version::revision,
    )
    val preview get() = stage < 3

    companion object {
        private const val N = "(0|[1-9][0-9]{0,8})"
        private val pattern = Regex("""$N\.$N\.$N(?:-(alpha|beta|rc)\.$N)?""")
        fun parse(name: String): Version? {
            val (a, b, c, type, number) = pattern.matchEntire(name)?.destructured ?: return null
            return Version(
                a.toInt(), b.toInt(), c.toInt(), listOf("alpha", "beta", "rc", "").indexOf(type),
                number.toIntOrNull() ?: 0,
            )
        }
    }
}

internal fun apkName(version: String) = "Avocado-$version.apk"
private fun apkUrl(version: String) = "$REPOSITORY/releases/download/v$version/${apkName(version)}"

@Serializable
data class Release(
    val name: String,
    val notes: String,
    val size: Long,
    val sha256: String,
) {
    val version get() = requireNotNull(Version.parse(name))
    init {
        require(Version.parse(name) != null && notes.length <= 3000 && size in 1..150_000_000)
        require(sha256.matches(Regex("[0-9a-f]{64}")))
    }
    val url get() = apkUrl(name)
    val page get() = "$REPOSITORY/releases/tag/v$name"
}

object Releases {
    private const val API = "https://api.github.com/repos/$REPO/releases"
    private val sha = Regex("sha256:[0-9a-f]{64}")

    fun cached(data: String?, installed: String, previews: Boolean): Release? {
        if (data == null) return null
        val current = Version.parse(installed) ?: return null
        return runCatching { Json.decodeFromString<Release>(data) }.getOrNull()
            ?.takeIf { it.version > current && (previews || !it.version.preview) }
    }

    fun fetch(current: String, previews: Boolean): Release? {
        // GitHub's /latest endpoint omits alpha, beta, and RC builds.
        val body = getJson("$API?per_page=100", 8_000_000)
        val releases = Json.parseToJsonElement(body).jsonArray
        return select(releases, current, previews) ?: if (!previews && releases.size == 100) {
            try {
                select(JsonArray(listOf(Json.parseToJsonElement(getJson("$API/latest")))), current, false)
            } catch (e: HttpFailure) {
                if (e.status == 404) null else throw e
            }
        } else null
    }

    fun select(releases: JsonArray, current: String, previews: Boolean): Release? {
        val installed = requireNotNull(Version.parse(current))
        return releases.mapNotNull { element ->
            val row = element as? JsonObject ?: return@mapNotNull null
            if ((row["draft"] as? JsonPrimitive)?.booleanOrNull != false) return@mapNotNull null
            val tag = row.string("tag_name")
            if (!tag.startsWith('v')) return@mapNotNull null
            val name = tag.drop(1)
            val version = Version.parse(name) ?: return@mapNotNull null
            if (version <= installed || (!previews && version.preview)) return@mapNotNull null
            if ((row["prerelease"] as? JsonPrimitive)?.booleanOrNull != version.preview) return@mapNotNull null
            val file = apkName(name)
            val asset = (row["assets"] as? JsonArray)?.filterIsInstance<JsonObject>()?.singleOrNull {
                it.string("name") == file && it.string("state") == "uploaded" &&
                    it.string("browser_download_url") == apkUrl(name)
            } ?: return@mapNotNull null
            val digest = asset.string("digest")
            val bytes = (asset["size"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
            if (!sha.matches(digest) || bytes !in 1..150_000_000) return@mapNotNull null
            val notes = row.string("body").substringBefore("<!-- install -->")
                .lineSequence().filterNot { it.startsWith("#") || it.startsWith("![") }
                .map { it.removePrefix("- ").replace("**", "").trim() }
                .filter { it.isNotEmpty() }.joinToString("\n\n").take(3000).trim()
            Release(name, notes, bytes, digest.substringAfter(':'))
        }.maxByOrNull { it.version }
    }

    private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
}
