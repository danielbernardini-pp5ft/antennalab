package br.org.antennalab.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {

    @Test
    fun privacyFilterRemovesTokensEmailsAndUserPaths() {
        val raw = "token=abc123 Bearer eyJhbGciOi ghp_abcdefghijklmnopqrstuvwxyz012345 " +
            "usuario@exemplo.com C:\\Users\\Daniel\\Documents\\arquivo.txt /home/daniel/x /data/user/0/app/x"
        val clean = PrivacyFilter.sanitize(raw)
        assertFalse(clean.contains("abc123"))
        assertFalse(clean.contains("eyJhbGciOi"))
        assertFalse(clean.contains("ghp_abcdefghijklmnopqrstuvwxyz012345"))
        assertFalse(clean.contains("usuario@exemplo.com"))
        assertFalse(clean.contains("Daniel"))
        assertFalse(clean.contains("/home/daniel"))
        assertTrue(clean.contains("<token>"))
        assertTrue(clean.contains("<email>"))
    }

    @Test
    fun privacyFilterTruncatesLongText() {
        val clean = PrivacyFilter.sanitize("x".repeat(10_000), maxLength = 100)
        assertTrue(clean.length <= 120)
        assertTrue(clean.endsWith("[truncado]"))
    }

    @Test
    fun privacyFilterKeepsNormalText() {
        val text = "Falha ao abrir a porta serial USB. Pontos recebidos: 12 de 20."
        assertEquals(text, PrivacyFilter.sanitize(text))
    }

    @Test
    fun fingerprintIsStableAndNormalized() {
        val a = Fingerprint.compute("scan_error", "device.sark100", "Tempo esgotado 3 pontos", "")
        val b = Fingerprint.compute("scan_error", "device.sark100", "Tempo esgotado 7 pontos", "")
        assertEquals(a, b)
        val c = Fingerprint.compute("usb_connect", "device.sark100", "Tempo esgotado 3 pontos", "")
        assertNotEquals(a, c)
        assertEquals(64, a.length)
    }

    @Test
    fun retryPolicyBacksOff() {
        assertEquals(0L, RetryPolicy.delayMs(0))
        assertEquals(60_000L, RetryPolicy.delayMs(1))
        assertEquals(120_000L, RetryPolicy.delayMs(2))
        assertEquals(240_000L, RetryPolicy.delayMs(3))
        assertTrue(RetryPolicy.delayMs(20) <= 12 * 60 * 60 * 1000L)
        assertTrue(RetryPolicy.shouldRetry(0))
        assertTrue(RetryPolicy.shouldRetry(11))
        assertFalse(RetryPolicy.shouldRetry(12))
    }

    @Test
    fun retryPolicyDueTime() {
        val pending = ReportUploadState("r1")
        assertTrue(RetryPolicy.isDue(pending, 1_000))
        val attempted = ReportUploadState("r1", attempts = 1, lastAttemptMs = 100_000)
        assertFalse(RetryPolicy.isDue(attempted, 130_000))
        assertTrue(RetryPolicy.isDue(attempted, 200_000))
        val sent = ReportUploadState("r1", status = ReportStatus.SENT)
        assertFalse(RetryPolicy.isDue(sent, 1_000_000))
    }

    @Test
    fun statusTextIsReadable() {
        assertTrue(ReportFormat.statusText(ReportUploadState("r1")).contains("Aguardando envio"))
        assertEquals(
            "Enviado — problema número 42 no GitHub",
            ReportFormat.statusText(ReportUploadState("r1", status = ReportStatus.SENT, issueNumber = 42)),
        )
        assertTrue(ReportFormat.statusText(ReportUploadState("r1", status = ReportStatus.FAILED, lastError = "HTTP 500"))
            .contains("HTTP 500"))
    }

    @Test
    fun sanitizesStepsKeepingLastOnes() {
        val steps = (1..100).map {
            DiagnosticEvent(it.toLong(), "event", "mod", "token=segredo$it caminho C:\\Users\\Daniel\\x")
        }
        val clean = PrivacyFilter.sanitizeSteps(steps, keep = 10)
        assertEquals(10, clean.size)
        assertTrue(clean.all { !it.message.contains("segredo") })
        assertTrue(clean.all { !it.message.contains("Daniel") })
    }
}
