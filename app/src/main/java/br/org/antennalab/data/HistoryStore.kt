package br.org.antennalab.data

import android.content.Context
import br.org.antennalab.domain.DataError
import br.org.antennalab.domain.Measurement
import java.io.File

/** Armazenamento local das medições em arquivos JSON privados do aplicativo. */
class HistoryStore(context: Context) {
    private val dir: File = context.filesDir.resolve("measurements").apply { mkdirs() }

    @Synchronized
    fun save(measurement: Measurement) {
        val file = File(dir, "${safeName(measurement.id)}.json")
        file.writeText(MeasurementCodec.toJson(measurement), Charsets.UTF_8)
    }

    @Synchronized
    fun load(id: String): Measurement {
        val file = File(dir, "${safeName(id)}.json")
        if (!file.exists()) throw DataError("Medição não encontrada.")
        return MeasurementCodec.fromJson(file.readText(Charsets.UTF_8))
    }

    @Synchronized
    fun delete(id: String) {
        val file = File(dir, "${safeName(id)}.json")
        file.delete()
    }

    @Synchronized
    fun listIds(): List<String> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            try {
                MeasurementCodec.fromJson(file.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.timestampEpochMs }.map { it.id }
    }

    @Synchronized
    fun listSummaries(): List<Measurement> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            try {
                MeasurementCodec.fromJson(file.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.timestampEpochMs }
    }

    @Synchronized
    fun latest(): Measurement? = listSummaries().firstOrNull()

    private fun safeName(id: String): String = id.replace(Regex("[^A-Za-z0-9_\\-]"), "_").take(80)
}
