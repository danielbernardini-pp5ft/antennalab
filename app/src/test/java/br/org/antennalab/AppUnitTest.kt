package br.org.antennalab

import br.org.antennalab.data.MeasurementCodec
import br.org.antennalab.diagnostics.DiagnosticsManager
import br.org.antennalab.diagnostics.DiagnosticsUploader
import br.org.antennalab.diagnostics.UploadOutcome
import br.org.antennalab.domain.DataError
import br.org.antennalab.domain.DeviceInfo
import br.org.antennalab.domain.Marker
import br.org.antennalab.domain.Measurement
import br.org.antennalab.domain.SweepPoint
import br.org.antennalab.domain.SweepRequest
import br.org.antennalab.ui.parseDecimal
import br.org.antennalab.ui.parseKhzToHz
import br.org.antennalab.ui.parseMhzToHz
import br.org.antennalab.updater.JsonUpdateManifestParser
import br.org.antennalab.updater.Sha256
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUnitTest {

    private fun sampleMeasurement(
        id: String = "m_1",
        timestamp: Long = 1_700_000_000_000,
        simulated: Boolean = false,
    ): Measurement = Measurement(
        id = id,
        timestampEpochMs = timestamp,
        device = DeviceInfo(model = "MINI60S/SARK100 (PC Link)", banner = "SARK SWR Analyzer V05", firmware = "não informado pelo protocolo", usbVid = 0x0403, usbPid = 0x6001, usbChip = "Ftdi", identified = true),
        request = SweepRequest(7_000_000, 7_200_000, 25_000),
        points = listOf(
            SweepPoint(0, 7_000_000, 1.43, 65, 16, 67),
            SweepPoint(1, 7_025_000, 1.32, 62, 0, 63),
            SweepPoint(2, 7_050_000, 1.12, 52, 4, 52),
        ),
        markers = listOf(Marker("mk_1", "M1", 7_050_000, "teste")),
        notes = "observação",
        simulated = simulated,
        completed = true,
    )

    @Test
    fun measurementJsonRoundTrip() {
        val original = sampleMeasurement()
        val json = MeasurementCodec.toJson(original)
        val parsed = MeasurementCodec.fromJson(json)
        assertEquals(original.id, parsed.id)
        assertEquals(original.timestampEpochMs, parsed.timestampEpochMs)
        assertEquals(original.device.model, parsed.device.model)
        assertEquals(0x0403, parsed.device.usbVid)
        assertEquals(original.request, parsed.request)
        assertEquals(original.points, parsed.points)
        assertEquals(original.markers, parsed.markers)
        assertEquals(original.notes, parsed.notes)
        assertFalse(parsed.simulated)
        assertTrue(MeasurementCodec.fromJson(MeasurementCodec.toJson(sampleMeasurement(simulated = true))).simulated)
    }

    @Test(expected = DataError::class)
    fun rejectsFutureSchema() {
        val json = JSONObject(MeasurementCodec.toJson(sampleMeasurement())).put("schema_version", 99).toString()
        MeasurementCodec.fromJson(json)
    }

    @Test(expected = DataError::class)
    fun rejectsInvalidJson() {
        MeasurementCodec.fromJson("{ não é json")
    }

    @Test(expected = DataError::class)
    fun rejectsMeasurementWithInvalidRange() {
        val root = JSONObject(MeasurementCodec.toJson(sampleMeasurement()))
        root.getJSONObject("request").put("start_hz", 7_200_000L)
        MeasurementCodec.fromJson(root.toString())
    }

    @Test
    fun csvExportHasHeaderAndRows() {
        val csv = MeasurementCodec.toCsv(sampleMeasurement())
        val lines = csv.trim().split("\n")
        assertEquals("Frequencia_Hz;ROE;Resistencia_ohm;Reatancia_modulo_ohm;Impedancia_modulo_ohm;Perda_retorno_dB", lines[0])
        assertEquals(4, lines.size)
        assertTrue(lines[1].startsWith("7000000;1.43;65;16;67;"))
    }

    @Test
    fun txtExportMentionsOriginAndLimits() {
        val txt = MeasurementCodec.toTxt(sampleMeasurement(simulated = true))
        assertTrue(txt.contains("SIMULAÇÃO"))
        assertTrue(txt.contains("Pontos: 3"))
        assertTrue(txt.contains("Marcadores"))
        assertTrue(txt.contains("Ressonância"))
    }

    @Test
    fun jsonManifestParserValidates() {
        val json = """
            {
              "versionCode": 5,
              "versionName": "0.2.0",
              "apkUrl": "https://github.com/danielbernardini-pp5ft/antennalab/releases/download/v0.2.0/antennalab-0.2.0.apk",
              "sha256": "${"a".repeat(64)}",
              "sizeBytes": 123456,
              "releaseNotes": "Teste",
              "publishedAt": "2026-12-28"
            }
        """.trimIndent()
        val manifest = JsonUpdateManifestParser.parse(json)
        assertEquals(5, manifest.versionCode)
        assertEquals("0.2.0", manifest.versionName)
        assertEquals(123456L, manifest.sizeBytes)
        try {
            JsonUpdateManifestParser.parse("{}")
            throw AssertionError("Deveria falhar.")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun inputParsingHelpers() {
        assertEquals(7_050_000L, parseMhzToHz("7,05", "frequência"))
        assertEquals(7_000_000L, parseMhzToHz("7", "frequência"))
        assertEquals(25_000L, parseKhzToHz("25", "passo"))
        assertEquals(-10.5, parseDecimal("-10,5", "x", allowZero = true, allowNegative = true), 1e-9)
        try {
            parseMhzToHz("abc", "frequência")
            throw AssertionError("Deveria falhar.")
        } catch (_: IllegalArgumentException) {
        }
        try {
            parseDecimal("-1", "valor")
            throw AssertionError("Deveria falhar.")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun uploaderSendsPayloadAndReadsIssue() {
        val server = TinyHttpServer { request ->
            TinyResponse(200, """{"status":"received","issue_number":42,"issue_url":"https://github.com/danielbernardini-pp5ft/antennalab/issues/42"}""")
        }
        try {
            val endpoint = "http://127.0.0.1:${server.port}/v1/reports"
            val uploader = DiagnosticsUploader(endpoint, appVersionName = "0.1.0", allowInsecureHttp = true)
            assertTrue(uploader.isConfigured)
            val report = sampleReport()
            val outcome = uploader.upload(report, "instalacao-teste")
            assertTrue(outcome is UploadOutcome.Success)
            assertEquals(42, (outcome as UploadOutcome.Success).issueNumber)
            val request = server.requests.single()
            assertTrue(request.requestLine.startsWith("POST /v1/reports HTTP/1.1"))
            assertTrue(request.headers.containsKey("content-type"))
            val payload = JSONObject(request.body)
            assertEquals(report.id, payload.getString("report_id"))
            assertEquals("instalacao-teste", payload.getString("install_id"))
            assertEquals("scan_error", payload.getString("category"))
            assertEquals("0.1.0", payload.getJSONObject("app").getString("version_name"))
            assertTrue(payload.has("steps"))
            assertTrue(payload.has("protocol"))
        } finally {
            server.close()
        }
    }

    @Test
    fun uploaderMapsServerErrors() {
        val server = TinyHttpServer { request ->
            when {
                request.requestLine.contains("/500") -> TinyResponse(500, "erro interno")
                request.requestLine.contains("/429") -> TinyResponse(429, """{"error":"rate_limited"}""")
                request.requestLine.contains("/408") -> TinyResponse(408, """{"error":"timeout"}""")
                else -> TinyResponse(400, """{"error":"campo inválido"}""")
            }
        }
        try {
            val base = "http://127.0.0.1:${server.port}"
            val report = sampleReport()
            val retry = DiagnosticsUploader("$base/500", allowInsecureHttp = true).upload(report, "id")
            assertTrue(retry is UploadOutcome.Retryable)
            assertTrue(DiagnosticsUploader("$base/429", allowInsecureHttp = true).upload(report, "id") is UploadOutcome.Retryable)
            assertTrue(DiagnosticsUploader("$base/408", allowInsecureHttp = true).upload(report, "id") is UploadOutcome.Retryable)
            val permanent = DiagnosticsUploader("$base/400", allowInsecureHttp = true).upload(report, "id")
            assertTrue(permanent is UploadOutcome.Permanent)
            assertTrue((permanent as UploadOutcome.Permanent).message.contains("400"))
        } finally {
            server.close()
        }
    }

    @Test
    fun uploaderNotConfiguredAndPayloadTrim() {
        val uploader = DiagnosticsUploader("", allowInsecureHttp = true)
        assertFalse(uploader.isConfigured)
        val outcome = uploader.upload(sampleReport(), "id")
        assertTrue(outcome is UploadOutcome.Permanent)

        val big = sampleReport().copy(stackTrace = "x".repeat(100_000))
        val payload = uploader.buildPayload(big, "id")
        assertEquals("antennalab.diagnostic_report", payload.getString("schema"))
        assertEquals(1, payload.getInt("schema_version"))
        assertEquals("id", payload.getString("install_id"))
    }

    @Test
    fun sha256Utility() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256.hex(ByteArray(0)),
        )
    }

    @Test
    fun uploaderPayloadIncludesSimulatedFlag() {
        val uploader = DiagnosticsUploader("", allowInsecureHttp = true)
        val payload = DiagnosticsManager.reportToJson(sampleReport().copy(simulated = true))
        assertTrue(payload.getBoolean("simulated"))
        val json = uploader.buildPayload(sampleReport().copy(simulated = true), "id")
        assertTrue(json.getBoolean("simulated"))
    }

    @Test
    fun reportJsonRoundTripKeepsAndroidDeviceAndUsbHost() {
        val report = sampleReport().copy(
            deviceManufacturer = "Samsung",
            androidRelease = "13",
            sdkInt = 33,
            abis = "arm64-v8a, armeabi-v7a",
            usbHostSupported = "sim",
        )
        val json = DiagnosticsManager.reportToJson(report)
        val device = json.getJSONObject("device")
        assertEquals("Samsung", device.getString("manufacturer"))
        assertEquals("13", device.getString("android_release"))
        assertEquals(33, device.getInt("sdk_int"))
        assertEquals("arm64-v8a, armeabi-v7a", device.getString("abis"))
        assertEquals("sim", device.getString("usb_host"))
        val parsed = DiagnosticsManager.reportFromJson(json)
        assertEquals("Samsung", parsed.deviceManufacturer)
        assertEquals("13", parsed.androidRelease)
        assertEquals(33, parsed.sdkInt)
        assertEquals("arm64-v8a, armeabi-v7a", parsed.abis)
        assertEquals("sim", parsed.usbHostSupported)
    }

    private fun sampleReport() = br.org.antennalab.diagnostics.DiagnosticReport(
        id = "r-1",
        createdAtMs = 1_700_000_000_000,
        category = "scan_error",
        module = "device.sark100",
        description = "Tempo esgotado na varredura.",
        simulated = false,
        appVersionName = "0.1.0",
        appVersionCode = 1,
        buildDate = "2026-12-28T00:00:00Z",
        androidVersion = "Android 12 (API 31)",
        deviceModel = "Xiaomi lmi",
        usb = mapOf("vid" to "0403", "pid" to "6001"),
        protocol = listOf(br.org.antennalab.diagnostics.ProtocolExchange("scan 7000000 7200000 25000", "Start", 12)),
        steps = listOf(br.org.antennalab.diagnostics.DiagnosticEvent(1_700_000_000_000, "app_start", "app", "Iniciado")),
        stackTrace = "java.lang.Exception: falha",
        fingerprint = "a".repeat(64),
    )
}
