package app.daystride

import app.daystride.update.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
    private val current = "0.1.0-alpha.1"
    private val newest = "0.2.0-alpha.10"
    private val repository = "https://github.com/Robertg761/Avocado"
    private fun row(name: String, draft: Boolean = false, preview: Boolean = '-' in name) = """
        {"tag_name":"v$name","prerelease":$preview,"draft":$draft,"body":"## Release\n- Better imports",
        "assets":[{"state":"uploaded","name":"Avocado-$name.apk","size":1234567,
        "browser_download_url":"$repository/releases/download/v$name/Avocado-$name.apk",
        "digest":"sha256:${"ab".repeat(32)}"}]}
    """.trimIndent()

    private fun select(vararg rows: String, previews: Boolean = true) =
        Releases.select(Json.parseToJsonElement(rows.joinToString(",", "[", "]")).jsonArray, current, previews)

    @Test fun numericOrderingAndStablePromotion() {
        val names = listOf("0.1.0-alpha.1", "0.1.0-alpha.9", "0.1.0-alpha.10", "0.1.0-beta.1",
            "0.1.0-rc.5", "0.1.0", "0.1.1-alpha.1", "0.10.0", "1.0.0")
        val parsed = names.map { Version.parse(it)!! }
        assertEquals(parsed, parsed.reversed().sorted())
        assertEquals("0.1.0", select(row("0.1.0"), row("0.1.0-rc.3"))?.name)
    }

    @Test fun strictVersionInput() {
        listOf("01.2.3", "1.0", "1.2.3.4", "1.2.3-beta", "1.2.3-rc.01", "v1.0.0", "2.1.1+build",
            "0.1.0-alpha.0/../", "0.2.0-alpha.9999999999").forEach { assertNull(it, Version.parse(it)) }
    }

    @Test fun neverOfferDowngradesDraftsOrSameBuild() {
        assertNull(select(row("0.0.9"), row(current), row(newest, draft = true)))
        assertNull(select(row("0.1.0-beta.1", preview = false)))
        assertNull(select(row("0.2.0", preview = true)))
    }

    @Test fun channelIsRespectedRegardlessOfPublicationOrder() {
        val rows = arrayOf(row("0.2.0-alpha.2"), row("0.1.0"), row(newest), row("0.1.5"))
        val picked = select(*rows)!!
        assertEquals(newest, picked.name)
        assertEquals("$repository/releases/download/v$newest/Avocado-$newest.apk", picked.url)
        assertEquals("$repository/releases/tag/v$newest", picked.page)
        assertEquals("0.1.5", select(*rows, previews = false)?.name)
        assertEquals("Better imports", picked.notes)
        assertEquals("ab".repeat(32), picked.sha256)
        assertEquals(1234567L, picked.size)
    }

    @Test fun ignoreUnknownAssetsAndWrongOrigins() {
        val valid = row(newest)
        listOf(
            valid.replace("Avocado-", "Daystride-"),
            valid.replace("Robertg761/Avocado", "Robertg761/Daystride"),
            valid.replace("-$newest.apk", "-debug-$newest.apk"),
            valid.replace("github.com", "example.org"),
            valid.replace("Robertg761", "SomeoneElse"),
            valid.replace("sha256:", "md5:"),
            valid.replace("uploaded", "pending"),
            valid.replace("1234567", "0"),
            valid.replace("1234567", "800000000"),
            valid.replace(".apk", ".apk?token=abc"),
        ).forEach { assertNull(select(it)) }
    }

    @Test fun cachedOfferIsRevalidatedOnColdStart() {
        val release = select(row(newest))!!
        val encoded = Json.encodeToString(release)
        assertEquals(release, Releases.cached(encoded, current, true))
        assertNull(Releases.cached(encoded, newest, true))
        assertNull(Releases.cached(encoded, current, false))
        assertNull(Releases.cached(encoded.replace(newest, "../bad"), current, true))
        assertNull(Releases.cached(encoded.replace("1234567", "0"), current, true))
        assertNull(Releases.cached(encoded.replace("abab", "xxxx"), current, true))
        assertNull(Releases.cached("not JSON", current, true))
    }

    @Test fun skipMalformedRowsAndHideInstallerInstructions() {
        val valid = row(newest).replace("Better imports", "Better imports\\n<!-- install -->\\nDownload APK")
        val malformed = row("1.0.0").replace("1234567", "[]")
        val release = select(malformed, valid)!!
        assertEquals(newest, release.name)
        assertEquals("Better imports", release.notes)
    }
}
