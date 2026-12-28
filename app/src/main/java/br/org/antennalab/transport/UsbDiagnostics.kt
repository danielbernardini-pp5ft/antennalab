package br.org.antennalab.transport

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager

/**
 * Coleta informações técnicas do dispositivo USB para o relatório de diagnóstico.
 * Não inclui número de série do aparelho nem dados pessoais.
 */
object UsbDiagnostics {

    fun describe(device: UsbDevice, permissionGranted: Boolean?, chipName: String? = null): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        map["vid"] = UsbSerialTransport.hex(device.vendorId)
        map["pid"] = UsbSerialTransport.hex(device.productId)
        map["fabricante_usb"] = safe { device.manufacturerName }.orEmpty().ifBlank { "não informado" }
        map["produto_usb"] = safe { device.productName }.orEmpty().ifBlank { "não informado" }
        map["permissao"] = when (permissionGranted) {
            true -> "concedida"
            false -> "negada ou ainda não solicitada"
            null -> "não verificada"
        }
        map["chip_serial"] = (chipName ?: UsbSerialTransport.chipName(device) ?: "desconhecido")
        map["driver_serial"] = UsbSerialTransport.driverName(device) ?: "nenhum driver compatível"
        map["interfaces"] = describeInterfaces(device)
        map["endpoints"] = countEndpoints(device).toString()
        map["baud"] = "57600"
        map["formato"] = "8N1 (8 bits, sem paridade, 1 stop bit)"
        map["timeouts_ms"] = "identificação 1500, comando 3000, ponto 4000, leitura USB 4000"
        return map
    }

    fun describeInterfaces(device: UsbDevice): String {
        val parts = ArrayList<String>()
        try {
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i) ?: continue
                val endpoints = ArrayList<String>()
                for (j in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(j) ?: continue
                    endpoints.add(describeEndpoint(ep))
                }
                val text = buildString {
                    append("interface $i: classe 0x%02x subclasse 0x%02x protocolo 0x%02x, %d endpoint(s)".format(
                        intf.interfaceClass, intf.interfaceSubclass, intf.interfaceProtocol, intf.endpointCount,
                    ))
                    if (endpoints.isNotEmpty()) append(" [").append(endpoints.joinToString("; ")).append("]")
                }
                parts.add(text)
            }
        } catch (exc: Exception) {
            parts.add("falha ao ler interfaces: ${exc.javaClass.simpleName}")
        }
        return if (parts.isEmpty()) "nenhuma interface informada" else parts.joinToString(" | ")
    }

    private fun describeEndpoint(ep: UsbEndpoint): String {
        val direction = when (ep.direction) {
            UsbConstants.USB_DIR_IN -> "in"
            UsbConstants.USB_DIR_OUT -> "out"
            else -> "dir${ep.direction}"
        }
        val type = when (ep.type) {
            UsbConstants.USB_ENDPOINT_XFER_CONTROL -> "control"
            UsbConstants.USB_ENDPOINT_XFER_ISOC -> "iso"
            UsbConstants.USB_ENDPOINT_XFER_BULK -> "bulk"
            UsbConstants.USB_ENDPOINT_XFER_INT -> "interrupt"
            else -> "tipo${ep.type}"
        }
        return "0x%02x %s %s %d bytes".format(ep.address, direction, type, ep.maxPacketSize)
    }

    private fun countEndpoints(device: UsbDevice): Int {
        var total = 0
        try {
            for (i in 0 until device.interfaceCount) {
                total += device.getInterface(i)?.endpointCount ?: 0
            }
        } catch (_: Exception) {
        }
        return total
    }

    fun permissionText(manager: UsbManager?, device: UsbDevice): Boolean? {
        val m = manager ?: return null
        return try {
            m.hasPermission(device)
        } catch (_: Exception) {
            null
        }
    }

    private inline fun <T> safe(block: () -> T): T? = try {
        block()
    } catch (_: Exception) {
        null
    }
}
