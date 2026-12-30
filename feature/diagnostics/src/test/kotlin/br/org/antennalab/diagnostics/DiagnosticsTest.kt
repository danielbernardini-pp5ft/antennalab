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
    fun classifiesConnectionErrorsByMessage() {
        assertEquals(DiagnosticsCategory.USB_PERMISSION, DiagnosticsCategory.classifyConnectError("Permissão de acesso ao USB negada."))
        assertEquals(DiagnosticsCategory.PROTOCOL_TIMEOUT, DiagnosticsCategory.classifyConnectError("Tempo esgotado esperando o prompt."))
        assertEquals(DiagnosticsCategory.PROTOCOL_RESPONSE, DiagnosticsCategory.classifyConnectError("Resposta inesperada do aparelho: xyz"))
        assertEquals(DiagnosticsCategory.SERIAL_ERROR, DiagnosticsCategory.classifyConnectError("Falha ao abrir a porta serial USB: erro"))
        assertEquals(DiagnosticsCategory.SERIAL_ERROR, DiagnosticsCategory.classifyConnectError("Dispositivo USB não tem driver serial compatível"))
        assertEquals(DiagnosticsCategory.DEVICE_NOT_RECOGNIZED, DiagnosticsCategory.classifyConnectError("O equipamento não respondeu ao teste de protocolo do MINI60S/SARK100."))
        assertEquals(DiagnosticsCategory.USB_CONNECT, DiagnosticsCategory.classifyConnectError("Não foi possível abrir o dispositivo USB."))
    }

    @Test
    fun classifiesBluetoothErrorsAndRedactsMacAddress() {
        assertEquals(
            DiagnosticsCategory.BLUETOOTH_PERMISSION,
            DiagnosticsCategory.classifyConnectError("Permissão Bluetooth negada. Permita o acesso a dispositivos próximos."),
        )
        assertEquals(
            DiagnosticsCategory.BLUETOOTH_PERMISSION,
            DiagnosticsCategory.classifyConnectError(
                "Não foi possível conectar pelo Bluetooth: UID 10037 / PID 1 lacks permission android.permission.BLUETOOTH.",
            ),
        )
        assertEquals(
            DiagnosticsCategory.BLUETOOTH_PERMISSION,
            DiagnosticsCategory.classifyConnectError(
                "Não foi possível conectar pelo Bluetooth: o Android bloqueou o Bluetooth (detalhe: UID 10037 / PID 1 lacks permission android.permission.BLUETOOTH).",
            ),
        )
        assertEquals(
            DiagnosticsCategory.BLUETOOTH_CONNECT,
            DiagnosticsCategory.classifyConnectError("Não foi possível conectar pelo Bluetooth: recusado"),
        )
        assertEquals(
            DiagnosticsCategory.BLUETOOTH_CONNECT,
            DiagnosticsCategory.classifyConnectError("Tempo esgotado ao conectar o Bluetooth (8000 ms)."),
        )
        assertEquals(
            DiagnosticsCategory.DEVICE_NOT_RECOGNIZED,
            DiagnosticsCategory.classifyConnectError("O equipamento não respondeu ao teste de protocolo do MINI60S/SARK100."),
        )
        assertEquals(
            DiagnosticsCategory.SERIAL_ERROR,
            DiagnosticsCategory.classifyScanError("Falha ao ler do Bluetooth: erro"),
        )
        val clean = PrivacyFilter.sanitize("Módulo AA:BB:CC:DD:EE:FF sem resposta")
        assertFalse(clean.contains("AA:BB:CC"))
        assertTrue(clean.contains("<mac>"))
    }

    @Test
    fun previewUsesBluetoothLabelForBluetoothTransport() {
        val base = DiagnosticReport(
            id = "r-2",
            createdAtMs = 1_700_000_000_000,
            category = "bluetooth_connect",
            module = "transport.bluetooth",
            description = "Teste Bluetooth.",
            simulated = false,
            appVersionName = "0.3.4",
            appVersionCode = 7,
            buildDate = "2026-12-29T00:00:00Z",
            androidVersion = "Android 12 (API 31)",
            deviceModel = "Xiaomi lmi",
            usb = mapOf("transporte" to "Bluetooth (SPP/RFCOMM)", "perfil_spp" to "00001101-0000-1000-8000-00805F9B34FB"),
            protocol = emptyList(),
            steps = emptyList(),
            stackTrace = "",
            fingerprint = "b".repeat(64),
        )
        val text = ReportFormat.preview(base)
        assertTrue(text.contains("Bluetooth: transporte=Bluetooth (SPP/RFCOMM)"))
        assertFalse(text.contains("USB: "))
        val usbText = ReportFormat.preview(base.copy(usb = mapOf("vid" to "0403", "pid" to "6001")))
        assertTrue(usbText.contains("USB: vid=0403; pid=6001"))
    }

    @Test
    fun classifiesScanErrorsByMessage() {
        assertEquals(DiagnosticsCategory.PROTOCOL_TIMEOUT, DiagnosticsCategory.classifyScanError("Tempo esgotado esperando dados da varredura."))
        assertEquals(DiagnosticsCategory.PROTOCOL_RESPONSE, DiagnosticsCategory.classifyScanError("Resposta inesperada do aparelho: linha"))
        assertEquals(DiagnosticsCategory.SERIAL_ERROR, DiagnosticsCategory.classifyScanError("Cabo desconectado no meio da varredura (simulado)."))
        assertEquals(DiagnosticsCategory.SERIAL_ERROR, DiagnosticsCategory.classifyScanError("Falha ao ler da porta serial USB: erro"))
        assertEquals(DiagnosticsCategory.SCAN_ERROR, DiagnosticsCategory.classifyScanError("O aparelho respondeu com erro: expected step val"))
    }

    @Test
    fun previewShowsDeviceUsbProtocolAndSimulationFlag() {
        val report = DiagnosticReport(
            id = "r-1",
            createdAtMs = 1_700_000_000_000,
            category = "manual_report",
            module = "feature.diagnostics",
            description = "Relatório manual.",
            simulated = true,
            appVersionName = "0.2.0",
            appVersionCode = 2,
            buildDate = "2026-12-28T00:00:00Z",
            androidVersion = "Android 13 (API 33)",
            deviceModel = "Samsung SM-T500",
            usb = mapOf("vid" to "0403", "pid" to "6001", "chip_serial" to "Ftdi"),
            protocol = listOf(ProtocolExchange("scan 7000000 7200000 25000", "Start", 12, "simulado")),
            steps = listOf(DiagnosticEvent(1_700_000_000_000, "app_state", "app", "Iniciado")),
            stackTrace = "java.lang.Exception: falha",
            fingerprint = "a".repeat(64),
            deviceManufacturer = "Samsung",
            androidRelease = "13",
            sdkInt = 33,
            abis = "arm64-v8a",
            usbHostSupported = "sim",
        )
        val text = ReportFormat.preview(report, ReportUploadState("r-1"))
        assertTrue(text.contains("Samsung SM-T500"))
        assertTrue(text.contains("Android 13 (API 33)"))
        assertTrue(text.contains("arm64-v8a"))
        assertTrue(text.contains("USB Host (OTG): sim"))
        assertTrue(text.contains("chip_serial=Ftdi"))
        assertTrue(text.contains("SIMULAÇÃO"))
        assertTrue(text.contains("scan 7000000 7200000 25000"))
        assertTrue(text.contains("Aguardando envio"))
        assertTrue(text.contains("Pilha de erro"))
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
