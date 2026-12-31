package br.org.antennalab

import br.org.antennalab.assistant.CalibrationAssistant
import br.org.antennalab.assistant.CalibrationStep
import br.org.antennalab.assistant.ConnectionAssistant
import br.org.antennalab.assistant.ConnectionStep
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.domain.SweepPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantUnitTest {

    private fun point(swr: Double, r: Int, x: Int = 0, z: Int = r) =
        SweepPoint(0, 7_100_000, swr, r, x, z)

    @Test
    fun connectionStepsAdvanceAndGoBack() {
        assertEquals(5, ConnectionStep.TOTAL)
        assertEquals(ConnectionStep.CONECTAR_CABO, ConnectionAssistant.next(ConnectionStep.PREPARAR_APARELHO))
        assertEquals(ConnectionStep.SELECIONAR_DISPOSITIVO, ConnectionAssistant.next(ConnectionStep.CONECTAR_CABO))
        assertEquals(ConnectionStep.CONFERIR_CONEXAO, ConnectionAssistant.next(ConnectionStep.SELECIONAR_DISPOSITIVO))
        assertEquals(ConnectionStep.CONCLUIDO, ConnectionAssistant.next(ConnectionStep.CONFERIR_CONEXAO))
        assertEquals(ConnectionStep.CONCLUIDO, ConnectionAssistant.next(ConnectionStep.CONCLUIDO))

        assertNull(ConnectionAssistant.previous(ConnectionStep.PREPARAR_APARELHO))
        assertEquals(ConnectionStep.PREPARAR_APARELHO, ConnectionAssistant.previous(ConnectionStep.CONECTAR_CABO))
        assertEquals(ConnectionStep.SELECIONAR_DISPOSITIVO, ConnectionAssistant.previous(ConnectionStep.CONFERIR_CONEXAO))
        assertEquals(ConnectionStep.SELECIONAR_DISPOSITIVO, ConnectionStep.fromNumber(3))
    }

    @Test
    fun connectionTipsCoverKnownFailures() {
        val permission = ConnectionAssistant.tipFor(DiagnosticsCategory.USB_PERMISSION, "negada")
        assertTrue(permission.contains("Permitir", ignoreCase = true))

        val serial = ConnectionAssistant.tipFor(DiagnosticsCategory.SERIAL_ERROR, "porta serial")
        assertTrue(serial.contains("adaptador", ignoreCase = true))

        val timeout = ConnectionAssistant.tipFor(DiagnosticsCategory.PROTOCOL_TIMEOUT, "Tempo esgotado")
        assertTrue(timeout.contains("Waiting Link"))

        val notRecognized = ConnectionAssistant.tipFor(
            DiagnosticsCategory.DEVICE_NOT_RECOGNIZED,
            "O equipamento não respondeu ao teste de protocolo",
        )
        assertTrue(notRecognized.contains("Waiting Link"))

        val response = ConnectionAssistant.tipFor(DiagnosticsCategory.PROTOCOL_RESPONSE, "Resposta inesperada")
        assertTrue(response.contains("diagnóstico", ignoreCase = true))

        val btPermission = ConnectionAssistant.tipFor(
            DiagnosticsCategory.BLUETOOTH_PERMISSION,
            "Permissão Bluetooth negada.",
        )
        assertTrue(btPermission.contains("dispositivos próximos", ignoreCase = true))
        val bluetooth = ConnectionAssistant.tipFor(
            DiagnosticsCategory.BLUETOOTH_CONNECT,
            "Falha ao conectar pelo Bluetooth.",
        )
        assertTrue(bluetooth.contains("Bluetooth do MINI60S"))
        assertTrue(bluetooth.contains("PIN"))
        assertTrue(bluetooth.contains("pareado", ignoreCase = true))

        val other = ConnectionAssistant.tipFor("usb_connect", "falha qualquer")
        assertTrue(other.contains("OTG"))
        assertTrue(ConnectionAssistant.title(ConnectionStep.CONCLUIDO).contains("Conexão concluída"))
    }

    @Test
    fun calibrationStepsAdvanceAndGoBack() {
        assertEquals(7, CalibrationStep.TOTAL)
        assertEquals(CalibrationStep.CARGAS, CalibrationAssistant.next(CalibrationStep.QUANDO_CALIBRAR))
        assertEquals(CalibrationStep.ENTRAR_NO_MENU, CalibrationAssistant.next(CalibrationStep.CARGAS))
        assertEquals(CalibrationStep.FAZER_PASSOS, CalibrationAssistant.next(CalibrationStep.ENTRAR_NO_MENU))
        assertEquals(CalibrationStep.SAIR_E_CONFERIR, CalibrationAssistant.next(CalibrationStep.FAZER_PASSOS))
        assertEquals(CalibrationStep.CONFERENCIA, CalibrationAssistant.next(CalibrationStep.SAIR_E_CONFERIR))
        assertEquals(CalibrationStep.CONCLUIDO, CalibrationAssistant.next(CalibrationStep.CONFERENCIA))
        assertEquals(CalibrationStep.CONCLUIDO, CalibrationAssistant.next(CalibrationStep.CONCLUIDO))

        assertNull(CalibrationAssistant.previous(CalibrationStep.QUANDO_CALIBRAR))
        assertEquals(CalibrationStep.CARGAS, CalibrationAssistant.previous(CalibrationStep.ENTRAR_NO_MENU))
        assertEquals(CalibrationStep.QUANDO_CALIBRAR, CalibrationStep.fromNumber(1))
        assertTrue(CalibrationAssistant.title(CalibrationStep.CONFERENCIA).contains("50 Ω"))
    }

    @Test
    fun calibrationCheckAcceptsGood50OhmLoad() {
        val good = CalibrationAssistant.evaluate50OhmLoad(point(1.00, 50))
        assertTrue(good.withinExpectedRange)
        assertTrue(good.verdict.contains("Dentro do esperado"))
        assertTrue(CalibrationAssistant.describe(good.point).contains("ROE 1.00:1"))

        val edge = CalibrationAssistant.evaluate50OhmLoad(point(1.20, 45))
        assertTrue("Limites inclusivos devem ser aceitos", edge.withinExpectedRange)
    }

    @Test
    fun calibrationCheckRejectsBadLoads() {
        val highSwr = CalibrationAssistant.evaluate50OhmLoad(point(1.50, 50))
        assertFalse(highSwr.withinExpectedRange)
        assertTrue(highSwr.verdict.contains("Fora do esperado"))
        assertTrue(highSwr.verdict.contains("ROE acima de 1.20"))

        val wrongResistance = CalibrationAssistant.evaluate50OhmLoad(point(1.05, 62))
        assertFalse(wrongResistance.withinExpectedRange)
        assertTrue(wrongResistance.verdict.contains("resistência fora"))

        val justOver = CalibrationAssistant.evaluate50OhmLoad(point(1.21, 50))
        assertFalse(justOver.withinExpectedRange)
    }
}
