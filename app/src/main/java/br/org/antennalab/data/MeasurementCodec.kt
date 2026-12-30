package br.org.antennalab.data

import br.org.antennalab.domain.Analyzer
import br.org.antennalab.domain.DataError
import br.org.antennalab.domain.DeviceInfo
import br.org.antennalab.domain.Marker
import br.org.antennalab.domain.Measurement
import br.org.antennalab.domain.RfMath
import br.org.antennalab.domain.SweepPoint
import br.org.antennalab.domain.SweepRequest
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

/** Serialização e exportação de medições do AntennaLab. */
object MeasurementCodec {
    const val SCHEMA_NAME = "antennalab.measurement"
    const val SCHEMA_VERSION = 1
    private const val MAX_POINTS = 100_000

    fun toJson(measurement: Measurement): String {
        val root = JSONObject()
        root.put("schema", SCHEMA_NAME)
        root.put("schema_version", SCHEMA_VERSION)
        root.put("id", measurement.id)
        root.put("timestamp_ms", measurement.timestampEpochMs)
        root.put("simulated", measurement.simulated)
        root.put("completed", measurement.completed)
        root.put("notes", measurement.notes)
        root.put(
            "device",
            JSONObject()
                .put("model", measurement.device.model)
                .put("banner", measurement.device.banner)
                .put("firmware", measurement.device.firmware)
                .put("usb_vid", measurement.device.usbVid ?: JSONObject.NULL)
                .put("usb_pid", measurement.device.usbPid ?: JSONObject.NULL)
                .put("usb_chip", measurement.device.usbChip ?: JSONObject.NULL)
                .put("bluetooth_name", measurement.device.bluetoothName ?: JSONObject.NULL)
                .put("identified", measurement.device.identified)
                .put("simulated", measurement.simulated),
        )
        root.put(
            "request",
            JSONObject()
                .put("start_hz", measurement.request.startHz)
                .put("end_hz", measurement.request.endHz)
                .put("step_hz", measurement.request.stepHz),
        )
        val points = JSONArray()
        for (p in measurement.points) {
            points.put(
                JSONObject()
                    .put("index", p.index)
                    .put("frequency_hz", p.frequencyHz)
                    .put("swr", p.swr)
                    .put("r_ohm", p.resistanceOhm)
                    .put("x_magnitude_ohm", p.reactanceMagnitudeOhm)
                    .put("z_ohm", p.impedanceMagnitudeOhm),
            )
        }
        root.put("points", points)
        val markers = JSONArray()
        for (m in measurement.markers) {
            markers.put(
                JSONObject()
                    .put("id", m.id)
                    .put("name", m.name)
                    .put("frequency_hz", m.frequencyHz)
                    .put("note", m.note),
            )
        }
        root.put("markers", markers)
        return root.toString(2)
    }

    fun fromJson(text: String): Measurement {
        val root = try {
            JSONObject(text)
        } catch (exc: JSONException) {
            throw DataError("Arquivo JSON inválido: ${exc.message}")
        }
        val schemaVersion = root.optInt("schema_version", 0)
        if (schemaVersion > SCHEMA_VERSION) {
            throw DataError("O arquivo foi criado por uma versão mais nova do aplicativo.")
        }
        try {
            val deviceJson = root.getJSONObject("device")
            val device = DeviceInfo(
                model = deviceJson.optString("model", "não informado"),
                banner = deviceJson.optString("banner", ""),
                firmware = deviceJson.optString("firmware", "não informado"),
                usbVid = deviceJson.optInt("usb_vid", -1).takeIf { it >= 0 },
                usbPid = deviceJson.optInt("usb_pid", -1).takeIf { it >= 0 },
                usbChip = deviceJson.optString("usb_chip", "").takeIf { it.isNotBlank() },
                bluetoothName = deviceJson.optString("bluetooth_name", "").takeIf { it.isNotBlank() },
                identified = deviceJson.optBoolean("identified", false),
                simulated = deviceJson.optBoolean("simulated", false),
            )
            val requestJson = root.getJSONObject("request")
            val request = SweepRequest(
                startHz = requestJson.getLong("start_hz"),
                endHz = requestJson.getLong("end_hz"),
                stepHz = requestJson.getLong("step_hz"),
            )
            request.validate()
            val pointsJson = root.getJSONArray("points")
            if (pointsJson.length() > MAX_POINTS) {
                throw DataError("O arquivo contém pontos demais.")
            }
            val points = ArrayList<SweepPoint>(pointsJson.length())
            for (i in 0 until pointsJson.length()) {
                val item = pointsJson.getJSONObject(i)
                points.add(
                    SweepPoint(
                        index = item.optInt("index", i),
                        frequencyHz = item.getLong("frequency_hz"),
                        swr = item.getDouble("swr"),
                        resistanceOhm = item.getInt("r_ohm"),
                        reactanceMagnitudeOhm = item.getInt("x_magnitude_ohm"),
                        impedanceMagnitudeOhm = item.getInt("z_ohm"),
                    ),
                )
            }
            val markersJson = root.optJSONArray("markers") ?: JSONArray()
            val markers = ArrayList<Marker>()
            for (i in 0 until markersJson.length()) {
                val m = markersJson.getJSONObject(i)
                markers.add(
                    Marker(
                        id = m.optString("id", "mk$i"),
                        name = m.optString("name", "Marcador ${i + 1}"),
                        frequencyHz = m.getLong("frequency_hz"),
                        note = m.optString("note", ""),
                    ),
                )
            }
            return Measurement(
                id = root.getString("id"),
                timestampEpochMs = root.getLong("timestamp_ms"),
                device = device,
                request = request,
                points = points,
                markers = markers,
                notes = root.optString("notes", ""),
                simulated = root.optBoolean("simulated", device.simulated),
                completed = root.optBoolean("completed", true),
            )
        } catch (exc: DataError) {
            throw exc
        } catch (exc: Exception) {
            throw DataError("Arquivo de medição inválido: ${exc.message}")
        }
    }

    fun toCsv(measurement: Measurement): String {
        val builder = StringBuilder()
        builder.append("Frequencia_Hz;ROE;Resistencia_ohm;Reatancia_modulo_ohm;Impedancia_modulo_ohm;Perda_retorno_dB\n")
        for (p in measurement.points) {
            val rl = try {
                val v = RfMath.returnLossDb(p.swr)
                if (v.isFinite()) String.format(Locale.US, "%.3f", v) else ""
            } catch (_: IllegalArgumentException) {
                ""
            }
            builder.append(
                "${p.frequencyHz};${String.format(Locale.US, "%.2f", p.swr)};${p.resistanceOhm};" +
                    "${p.reactanceMagnitudeOhm};${p.impedanceMagnitudeOhm};$rl\n",
            )
        }
        return builder.toString()
    }

    fun toTxt(measurement: Measurement): String {
        val analysis = if (measurement.points.isNotEmpty()) Analyzer.analyze(measurement.points) else null
        val builder = StringBuilder()
        builder.append("AntennaLab — Medição ${measurement.id}\n")
        builder.append("Data: ${br.org.antennalab.diagnostics.ReportFormat.isoUtc(measurement.timestampEpochMs)}\n")
        builder.append("Equipamento: ${measurement.device.model}\n")
        builder.append("Origem: ${if (measurement.simulated) "SIMULAÇÃO (não é medição real)" else "equipamento físico"}\n")
        builder.append("Faixa: ${measurement.request.startHz} Hz a ${measurement.request.endHz} Hz, passo ${measurement.request.stepHz} Hz\n")
        builder.append("Pontos: ${measurement.points.size}\n")
        if (measurement.notes.isNotBlank()) builder.append("Observações: ${measurement.notes}\n")
        if (analysis != null) {
            builder.append("Análise: ${analysis.message}\n")
        }
        builder.append("\nPonto;Frequência (Hz);ROE;R (ohm);|X| (ohm);|Z| (ohm)\n")
        for (p in measurement.points) {
            builder.append(
                "${p.index + 1};${p.frequencyHz};${String.format(Locale.US, "%.2f", p.swr)};" +
                    "${p.resistanceOhm};${p.reactanceMagnitudeOhm};${p.impedanceMagnitudeOhm}\n",
            )
        }
        if (measurement.markers.isNotEmpty()) {
            builder.append("\nMarcadores:\n")
            for (m in measurement.markers) {
                builder.append("- ${m.name} em ${m.frequencyHz} Hz\n")
            }
        }
        return builder.toString()
    }
}
