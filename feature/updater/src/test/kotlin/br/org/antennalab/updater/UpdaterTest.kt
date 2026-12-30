package br.org.antennalab.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {

    private val sha = "a".repeat(64)

    private fun manifest(versionCode: Int = 2) = UpdateManifest(
        versionCode = versionCode,
        versionName = "0.2.0",
        apkUrl = "https://github.com/danielbernardini-pp5ft/antennalab/releases/download/v0.2.0/antennalab-0.2.0.apk",
        sha256 = sha,
        sizeBytes = 1_000_000,
        releaseNotes = "Melhorias.",
    )

    private val parser = object : UpdateManifestParser {
        override fun parse(json: String): UpdateManifest = ManifestValidator.validate(manifest())
    }

    @Test
    fun notConfiguredWhenUrlBlank() {
        val checker = UpdateChecker("", 1, { "" }, parser)
        assertEquals(UpdateCheckResult.NotConfigured, checker.check())
    }

    @Test
    fun availableWhenManifestVersionIsHigher() {
        val checker = UpdateChecker("https://exemplo/update.json", 1, { "{}" }, parser)
        val result = checker.check()
        assertTrue(result is UpdateCheckResult.Available)
        assertEquals(2, (result as UpdateCheckResult.Available).manifest.versionCode)
    }

    @Test
    fun upToDateWhenSameOrLower() {
        val checker = UpdateChecker("https://exemplo/update.json", 2, { "{}" }, parser)
        assertTrue(checker.check() is UpdateCheckResult.UpToDate)
        val checker2 = UpdateChecker("https://exemplo/update.json", 3, { "{}" }, parser)
        assertTrue(checker2.check() is UpdateCheckResult.UpToDate)
    }

    @Test
    fun rejectsInsecureManifestUrl() {
        val checker = UpdateChecker("http://exemplo/update.json", 1, { "{}" }, parser)
        assertTrue(checker.check() is UpdateCheckResult.Error)
    }

    @Test
    fun rejectsInsecureApkUrl() {
        val insecure = object : UpdateManifestParser {
            override fun parse(json: String): UpdateManifest =
                ManifestValidator.validate(manifest().copy(apkUrl = "http://exemplo/app.apk"))
        }
        // ManifestValidator aceita http, mas UpdateChecker exige https.
        val checker = UpdateChecker("https://exemplo/update.json", 1, { "{}" }, insecure)
        assertTrue(checker.check() is UpdateCheckResult.Error)
    }

    @Test
    fun networkErrorIsReported() {
        val checker = UpdateChecker("https://exemplo/update.json", 1, { throw IllegalStateException("HTTP 500") }, parser)
        val result = checker.check()
        assertTrue(result is UpdateCheckResult.Error)
        assertTrue((result as UpdateCheckResult.Error).message.contains("HTTP 500"))
    }

    @Test
    fun dnsAndTimeoutErrorsAreExplainedToTheUser() {
        val dns = UpdateChecker(
            "https://exemplo/update.json",
            1,
            { throw java.net.UnknownHostException("Unable to resolve host \"github.com\": No address associated with hostname") },
            parser,
        )
        val dnsResult = dns.check()
        assertTrue(dnsResult is UpdateCheckResult.Error)
        val dnsMessage = (dnsResult as UpdateCheckResult.Error).message
        assertTrue(dnsMessage, dnsMessage.contains("sem conexão com a internet"))
        assertTrue(dnsMessage, dnsMessage.contains("Unable to resolve host"))

        val timeout = UpdateChecker(
            "https://exemplo/update.json",
            1,
            { throw java.net.SocketTimeoutException("Read timed out") },
            parser,
        )
        val timeoutResult = timeout.check()
        assertTrue(timeoutResult is UpdateCheckResult.Error)
        val timeoutMessage = (timeoutResult as UpdateCheckResult.Error).message
        assertTrue(timeoutMessage, timeoutMessage.contains("tempo esgotado ao acessar o servidor de atualizações"))
    }

    @Test
    fun invalidManifestIsReported() {
        val badParser = object : UpdateManifestParser {
            override fun parse(json: String): UpdateManifest = ManifestValidator.validate(manifest().copy(sha256 = "xyz"))
        }
        val checker = UpdateChecker("https://exemplo/update.json", 1, { "{}" }, badParser)
        assertTrue(checker.check() is UpdateCheckResult.Error)
    }

    @Test
    fun validatorChecksFields() {
        val ok = ManifestValidator.validate(manifest())
        assertEquals(sha, ok.sha256)
        val cases = listOf(
            manifest(versionCode = 0),
            manifest().copy(versionName = " "),
            manifest().copy(apkUrl = "ftp://x"),
            manifest().copy(sha256 = "abc"),
            manifest().copy(sizeBytes = 0),
            manifest().copy(sizeBytes = ManifestValidator.MAX_APK_BYTES + 1),
        )
        for (case in cases) {
            try {
                ManifestValidator.validate(case)
                throw AssertionError("Deveria rejeitar: $case")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun sha256Verify() {
        val bytes = "conteudo".toByteArray()
        val hex = Sha256.hex(bytes)
        assertTrue(Sha256.verify(bytes, hex))
        assertTrue(Sha256.verify(bytes, hex, bytes.size.toLong()))
        assertFalse(Sha256.verify(bytes, hex, bytes.size.toLong() + 1))
        assertFalse(Sha256.verify(bytes, "b".repeat(64)))
        assertFalse(Sha256.verify(bytes, "invalido"))
        assertTrue(Sha256.verify(bytes, hex.uppercase()))
    }
}
