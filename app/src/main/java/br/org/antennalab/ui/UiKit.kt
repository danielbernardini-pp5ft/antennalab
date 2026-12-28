package br.org.antennalab.ui

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import br.org.antennalab.AntennaLabApp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Context.antennaApp(): AntennaLabApp = applicationContext as AntennaLabApp

fun dp(context: Context, value: Int): Int =
    (value * context.resources.displayMetrics.density + 0.5f).toInt()

/**
 * Constrói uma tela rolável, com componentes nativos e acessíveis:
 * títulos como cabeçalho, botões com texto visível, textos focáveis sob demanda.
 */
class ScreenBuilder(
    private val activity: AppCompatActivity,
    title: String,
    showBack: Boolean = true,
) {
    private val outer = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 16), dp(activity, 24))
    }
    val content = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
    }
    val statusView: TextView

    init {
        val titleView = TextView(activity).apply {
            text = title
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            ViewCompat.setAccessibilityHeading(this, true)
            setPadding(0, dp(activity, 4), 0, dp(activity, 8))
        }
        content.addView(titleView)
        if (showBack) {
            content.addView(makeButton("Voltar") { activity.finish() })
        }
        statusView = makeText("", focusable = false, liveRegion = true).apply {
            setPadding(0, dp(activity, 4), 0, dp(activity, 8))
        }
        content.addView(statusView)
    }

    fun attach() {
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        // Em celulares usa a largura disponível; em tablets limita a largura e centraliza
        // para manter a leitura confortável e o foco do TalkBack previsível.
        val available = (activity.resources.displayMetrics.widthPixels - dp(activity, 32)).coerceAtLeast(dp(activity, 240))
        val width = minOf(available, dp(activity, 720))
        outer.addView(scroll, LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT))
        activity.setContentView(outer)
    }

    fun setStatus(text: String, announce: Boolean = true) {
        statusView.text = text
        if (announce && text.isNotBlank()) {
            statusView.announceForAccessibility(text)
        }
    }

    fun addHeading(text: String): TextView {
        val view = makeText(text, focusable = true).apply {
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            ViewCompat.setAccessibilityHeading(this, true)
            setPadding(0, dp(activity, 12), 0, dp(activity, 4))
        }
        content.addView(view)
        return view
    }

    fun addText(text: String, focusable: Boolean = false, liveRegion: Boolean = false): TextView {
        val view = makeText(text, focusable, liveRegion)
        content.addView(view)
        return view
    }

    fun addButton(text: String, onClick: () -> Unit): Button {
        val button = makeButton(text, onClick)
        content.addView(button)
        return button
    }

    fun addCheckBox(text: String, checked: Boolean, onChange: (Boolean) -> Unit): CheckBox {
        val check = CheckBox(activity).apply {
            this.text = text
            isChecked = checked
            minHeight = dp(activity, 48)
            setPadding(0, dp(activity, 8), 0, dp(activity, 8))
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }
        content.addView(check)
        return check
    }

    fun addInput(
        label: String,
        value: String = "",
        hint: String = "",
        numeric: Boolean = true,
        signed: Boolean = false,
    ): EditText {
        val labelView = TextView(activity).apply {
            text = label
            setPadding(0, dp(activity, 8), 0, 0)
        }
        val edit = EditText(activity).apply {
            id = View.generateViewId()
            this.hint = hint.ifBlank { label }
            if (numeric) {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or
                    (if (signed) InputType.TYPE_NUMBER_FLAG_SIGNED else 0)
            }
            setText(value)
            contentDescription = label
            minHeight = dp(activity, 48)
            setTextSize(16f)
        }
        labelView.labelFor = edit.id
        content.addView(labelView)
        content.addView(edit)
        return edit
    }

    fun addSpace(heightDp: Int = 12) {
        val space = View(activity)
        space.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, heightDp))
        content.addView(space)
    }

    fun addView(view: View) {
        content.addView(view)
    }

    private fun makeButton(text: String, onClick: () -> Unit): Button =
        Button(activity).apply {
            this.text = text
            isAllCaps = false
            minHeight = dp(activity, 48)
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { setMargins(0, dp(activity, 4), 0, dp(activity, 4)) }
            setOnClickListener { onClick() }
        }

    private fun makeText(text: String, focusable: Boolean, liveRegion: Boolean = false): TextView =
        TextView(activity).apply {
            this.text = text
            textSize = 16f
            if (focusable) {
                isFocusable = true
                isFocusableInTouchMode = true
                minHeight = dp(activity, 48)
                gravity = Gravity.CENTER_VERTICAL
            }
            if (liveRegion) {
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
            setPadding(0, dp(activity, 4), 0, dp(activity, 4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
}

fun parseMhzToHz(text: String, label: String): Long {
    val cleaned = text.trim().replace(',', '.')
    if (cleaned.isEmpty()) throw IllegalArgumentException("Informe $label em MHz.")
    val value = cleaned.toDoubleOrNull()
        ?: throw IllegalArgumentException("Valor inválido para $label.")
    if (!value.isFinite() || value <= 0.0) throw IllegalArgumentException("Valor inválido para $label.")
    return Math.round(value * 1_000_000.0)
}

fun parseKhzToHz(text: String, label: String): Long {
    val cleaned = text.trim().replace(',', '.')
    if (cleaned.isEmpty()) throw IllegalArgumentException("Informe $label em kHz.")
    val value = cleaned.toDoubleOrNull()
        ?: throw IllegalArgumentException("Valor inválido para $label.")
    if (!value.isFinite() || value <= 0.0) throw IllegalArgumentException("Valor inválido para $label.")
    return Math.round(value * 1_000.0)
}

fun parseDecimal(text: String, label: String, allowZero: Boolean = false, allowNegative: Boolean = false): Double {
    val cleaned = text.trim().replace(',', '.')
    if (cleaned.isEmpty()) throw IllegalArgumentException("Informe $label.")
    val value = cleaned.toDoubleOrNull()
        ?: throw IllegalArgumentException("Valor inválido para $label.")
    if (!value.isFinite()) throw IllegalArgumentException("Valor inválido para $label.")
    if (!allowNegative && value < 0.0) throw IllegalArgumentException("$label não pode ser negativo.")
    if (!allowZero && value == 0.0) throw IllegalArgumentException("$label deve ser maior que zero.")
    return value
}

fun formatDateTime(ms: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date(ms))
