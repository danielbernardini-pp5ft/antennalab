package br.org.antennalab.ui

import android.os.Bundle
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.domain.Formatting
import br.org.antennalab.domain.RfMath
import java.util.Locale

class ToolsActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var freqEdit: EditText
    private lateinit var vfEdit: EditText
    private lateinit var antennaResult: TextView
    private lateinit var rEdit: EditText
    private lateinit var xEdit: EditText
    private lateinit var z0Edit: EditText
    private lateinit var swrResult: TextView
    private lateinit var convertEdit: EditText
    private lateinit var convertResult: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Ferramentas")
        screen.addText(
            "Todas as ferramentas desta tela são CALCULADORAS. Os resultados são calculados, não medidos pelo equipamento.",
        )

        screen.addHeading("Comprimento de onda e antenas")
        freqEdit = screen.addInput("Frequência em MHz", "7.1", "Exemplo: 7.1")
        vfEdit = screen.addInput("Fator de velocidade", "0.95", "Padrão 0.95")
        screen.addButton("Calcular comprimento de onda e antenas") { calculateAntenna() }
        antennaResult = screen.addText("", focusable = true, liveRegion = true)

        screen.addHeading("ROE a partir de impedância")
        screen.addText("Informe resistência e reatância (reatância com sinal: positiva indutiva, negativa capacitiva).")
        rEdit = screen.addInput("Resistência R em ohms", "50", "Exemplo: 50")
        xEdit = screen.addInput("Reatância X em ohms", "0", "Exemplo: 10 ou -10", numeric = true, signed = true)
        z0Edit = screen.addInput("Impedância de referência em ohms", "50", "Padrão 50")
        screen.addButton("Calcular ROE e perda de retorno") { calculateSwr() }
        swrResult = screen.addText("", focusable = true, liveRegion = true)

        screen.addHeading("Conversão de unidades")
        convertEdit = screen.addInput("Valor para converter", "1", "Exemplo: 1")
        screen.addButton("MHz para Hz") { convert("mhz_hz") }
        screen.addButton("Hz para MHz") { convert("hz_mhz") }
        screen.addButton("Metros para pés") { convert("m_ft") }
        screen.addButton("Pés para metros") { convert("ft_m") }
        screen.addButton("pF para nF") { convert("pf_nf") }
        screen.addButton("nF para pF") { convert("nf_pf") }
        screen.addButton("µH para mH") { convert("uh_mh") }
        screen.addButton("mH para µH") { convert("mh_uh") }
        convertResult = screen.addText("", focusable = true, liveRegion = true)

        screen.attach()
    }

    private fun calculateAntenna() {
        try {
            val mhz = parseDecimal(freqEdit.text.toString(), "frequência")
            val vf = parseDecimal(vfEdit.text.toString(), "fator de velocidade")
            require(vf <= 1.0) { "O fator de velocidade deve ficar entre 0 e 1." }
            val hz = mhz * 1_000_000.0
            val lambda = RfMath.wavelengthMeters(hz)
            val dipole = RfMath.halfWaveDipoleMeters(hz, vf)
            val vertical = RfMath.quarterWaveVerticalMeters(hz, vf)
            val radial = RfMath.radialLengthMeters(hz, vf)
            antennaResult.text = buildString {
                append("[calculado] Frequência: ${Formatting.mhz(hz.toLong())} MHz.\n")
                append("Comprimento de onda: ${Formatting.meters(lambda)}.\n")
                append("Dipolo de meia onda (fator $vf): ${Formatting.meters(dipole)} no total, ")
                append("cada lado ${Formatting.meters(dipole / 2.0)}.\n")
                append("Vertical de quarto de onda (fator $vf): ${Formatting.meters(vertical)}.\n")
                append("Radiais de plano de terra: ${Formatting.meters(radial)}.\n")
                append("Valores aproximados de projeto; ajuste na medição real da antena.")
            }
        } catch (exc: Exception) {
            antennaResult.text = "Valor inválido: ${exc.message}"
        }
    }

    private fun calculateSwr() {
        try {
            val r = parseDecimal(rEdit.text.toString(), "resistência", allowZero = true)
            val x = parseDecimal(xEdit.text.toString(), "reatância", allowZero = true, allowNegative = true)
            val z0 = parseDecimal(z0Edit.text.toString(), "impedância de referência")
            val swr = RfMath.swrFromResistanceReactance(r, x, z0)
            if (!swr.isFinite()) {
                swrResult.text = "[calculado] Impedância fora da faixa de cálculo."
                return
            }
            val rl = try {
                RfMath.returnLossDb(swr).let { if (it.isFinite()) Formatting.db(it) else "infinita" }
            } catch (_: Exception) {
                "não disponível"
            }
            val ml = try {
                RfMath.mismatchLossDb(swr).let { if (it.isFinite()) Formatting.db(it) else "infinita" }
            } catch (_: Exception) {
                "não disponível"
            }
            swrResult.text = buildString {
                append("[calculado] R = ${Formatting.ohms(r.toInt())}, X = ${Formatting.ohms(x.toInt())}, Z0 = ${Formatting.ohms(z0.toInt())}.\n")
                append("ROE: ${Formatting.swr(swr)}.\n")
                append("Perda de retorno: $rl.\n")
                append("Perda por descasamento: $ml.\n")
                append("Ângulo da impedância: ${String.format(Locale.US, "%.1f", RfMath.phaseDegrees(r, x))} graus.")
            }
        } catch (exc: Exception) {
            swrResult.text = "Valor inválido: ${exc.message}"
        }
    }

    private fun convert(kind: String) {
        try {
            val value = parseDecimal(convertEdit.text.toString(), "valor", allowZero = true)
            val (result, label) = when (kind) {
                "mhz_hz" -> value * 1_000_000.0 to "Hz"
                "hz_mhz" -> value / 1_000_000.0 to "MHz"
                "m_ft" -> value * 3.280839895 to "pés"
                "ft_m" -> value * 0.3048 to "metros"
                "pf_nf" -> value / 1000.0 to "nF"
                "nf_pf" -> value * 1000.0 to "pF"
                "uh_mh" -> value / 1000.0 to "mH"
                "mh_uh" -> value * 1000.0 to "µH"
                else -> return
            }
            val formatted = if (result != 0.0 && (Math.abs(result) < 1e-4 || Math.abs(result) >= 1e9)) {
                String.format(Locale.US, "%.6e", result)
            } else {
                String.format(Locale.US, "%.6f", result).trimEnd('0').trimEnd('.')
            }
            convertResult.text = "[calculado] $value convertido: $formatted $label."
        } catch (exc: Exception) {
            convertResult.text = "Valor inválido: ${exc.message}"
        }
    }
}
