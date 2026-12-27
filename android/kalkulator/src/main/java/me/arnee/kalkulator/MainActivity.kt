package me.arnee.kalkulator

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.math.BigDecimal
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private lateinit var felt: EditText
    private lateinit var svar: TextView
    private lateinit var logg: LinearLayout
    private lateinit var rull: ScrollView
    private lateinit var taster: LinearLayout
    private lateinit var modus: TextView
    private var andre = false
    private var ferdig = false
    private var verdi: BigDecimal? = null
    private var forrige = BigDecimal.ZERO
    private var historikk: List<Pair<String, BigDecimal>> = emptyList()

    private fun lager() = getSharedPreferences("kalkulator", MODE_PRIVATE)
    private fun avansert() = lager().getBoolean("avansert", false)
    private fun grader() = lager().getBoolean("grader", true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        historikk = lager().getString("historikk", "")!!.lines().filter { "=" in it }.mapNotNull { l -> l.substringAfterLast("=").toBigDecimalOrNull()?.let { l.substringBeforeLast("=") to it } }
        forrige = historikk.lastOrNull()?.second ?: BigDecimal.ZERO
        bygg()
        felt.setText(savedInstanceState?.getString("felt").orEmpty())
        felt.setSelection(felt.length())
    }

    override fun onSaveInstanceState(ut: Bundle) {
        super.onSaveInstanceState(ut)
        ut.putString("felt", felt.text.toString())
    }

    private fun bygg() {
        val ui = WaddleUi
        val k = this
        val p = ui.palette(k)
        val pad = ui.dp(k, WaddleTokens.SPACE_4)
        modus = ui.button(k, "") {
            lager().edit().putBoolean("avansert", !avansert()).apply()
            andre = false
            byggTaster()
        }
        logg = ui.column(k, WaddleTokens.SPACE_1).apply { gravity = Gravity.BOTTOM }
        rull = ScrollView(k).apply {
            isFillViewport = true
            addView(logg)
        }
        felt = EditText(k).apply {
            showSoftInputOnFocus = false
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            gravity = Gravity.END
            background = null
            typeface = ui.font(k)
            setTextColor(p.text)
            setPadding(0, 0, 0, 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, WaddleTokens.TEXT_XL)
            contentDescription = "Regnestykke"
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable) = regnUnderveis()
            })
            setOnKeyListener { _, tast, e ->
                if (e.action == KeyEvent.ACTION_DOWN && (tast == KeyEvent.KEYCODE_ENTER || tast == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                    erLik()
                    true
                } else false
            }
        }
        svar = ui.text(k, "", WaddleTokens.TEXT_LG, bold = true).apply {
            gravity = Gravity.END
            isSingleLine = true
            minHeight = ui.dp(k, WaddleTokens.SPACE_8)
            Deler.klikkbar(this) { visFormer() }
        }
        taster = ui.column(k, WaddleTokens.SPACE_1)
        val rot = ui.column(k, WaddleTokens.SPACE_3).apply {
            setBackgroundColor(p.bg)
            setPadding(pad, pad, pad, pad)
            addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                addView(Deler.pingvin(k))
                addView(View(k), LinearLayout.LayoutParams(0, 1, 1f))
                addView(modus)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(rull, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(felt, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(svar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(taster, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        rot.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(pad + i.left, pad + i.top, pad + i.right, pad + i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(pad + insets.systemWindowInsetLeft, pad + insets.systemWindowInsetTop, pad + insets.systemWindowInsetRight, pad + insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(rot)
        if (Build.VERSION.SDK_INT >= 30) {
            val lys = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (ui.isDark(k)) 0 else lys, lys)
        }
        byggTaster()
        visHistorikk()
        felt.requestFocus()
    }

    private class Tast(val merke: String, val navn: String, val valgt: Boolean = false, val hoved: Boolean = false, val gjor: () -> Unit)

    private fun skriver(merke: String, inn: String = merke, navn: String = merke) = Tast(merke, navn) { skriv(inn) }

    private fun byggTaster() {
        modus.text = if (avansert()) "Enkel" else "Avansert"
        val enkle = listOf(
            listOf(Tast("C", "Tøm") { tom() }, skriver("( )", "()", "Parentes"), skriver("%", navn = "Prosent"), skriver("÷", navn = "Delt på")),
            listOf(skriver("7"), skriver("8"), skriver("9"), skriver("×", navn = "Ganger")),
            listOf(skriver("4"), skriver("5"), skriver("6"), skriver("−", navn = "Minus")),
            listOf(skriver("1"), skriver("2"), skriver("3"), skriver("+", navn = "Pluss")),
            listOf(skriver("0"), skriver(",", navn = "Komma"), Tast("⌫", "Slett ett tegn") { slett() }, Tast("=", "Er lik", hoved = true) { erLik() }),
        )
        val ekstra = if (!avansert()) emptyList() else listOf(
            listOf(
                Tast("2nd", "Andre funksjoner", valgt = andre) { andre = !andre; byggTaster() },
                Tast(if (grader()) "grad" else "rad", if (grader()) "Grader. Trykk for radianer" else "Radianer. Trykk for grader") {
                    lager().edit().putBoolean("grader", !grader()).apply()
                    byggTaster()
                    regnUnderveis()
                },
                skriver("π", navn = "Pi"), skriver("e"), skriver("Svar", navn = "Forrige svar"),
            ),
            if (andre) listOf(skriver("asin", "asin("), skriver("acos", "acos("), skriver("atan", "atan("), skriver("nCr", "C", "Kombinasjoner"), skriver("nPr", "P", "Permutasjoner"))
            else listOf(skriver("sin", "sin("), skriver("cos", "cos("), skriver("tan", "tan("), skriver("ln", "ln("), skriver("log", "log(")),
            if (andre) listOf(skriver("sinh", "sinh("), skriver("cosh", "cosh("), skriver("tanh", "tanh("), skriver("∛", "∛(", "Kubikkrot"), skriver("eˣ", "e^(", "e opphøyd i"))
            else listOf(skriver("x²", "^2", "Kvadrat"), skriver("xʸ", "^", "Opphøyd i"), skriver("√", "√(", "Kvadratrot"), skriver("n!", "!", "Fakultet"), skriver("1/x", "^−1", "Invers")),
            if (andre) listOf(skriver("|x|", "abs(", "Absoluttverdi"), skriver("ʸ√x", "^(1÷", "Rot av"), skriver("10ˣ", "10^(", "Ti opphøyd i"), skriver("mod", navn = "Rest"), skriver("EE", "E", "Ganger ti opphøyd i")) else emptyList(),
        ).filter { it.isNotEmpty() }
        taster.removeAllViews()
        ekstra.forEach { rad(it, if (andre) 40 else 44, WaddleTokens.TEXT_BASE) }
        enkle.forEach { rad(it, if (avansert()) 52 else 72, WaddleTokens.TEXT_LG) }
    }

    private fun rad(rad: List<Tast>, hoyde: Int, storrelse: Float) {
        val ui = WaddleUi
        val k = this
        taster.addView(ui.row(k, WaddleTokens.SPACE_1).apply {
            rad.forEach { t ->
                addView(ui.button(k, t.merke, primary = t.hoved || t.valgt) {
                    it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    t.gjor()
                }.apply {
                    contentDescription = t.navn
                    textSize = storrelse
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = 0
                    minimumHeight = 0
                    setPadding(0, 0, 0, 0)
                }, LinearLayout.LayoutParams(0, ui.dp(k, hoyde), 1f))
            }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun skriv(inn: String) {
        val operator = inn[0] in "+−×÷%^!CPE" || inn == "mod"
        if (ferdig && !operator) felt.setText("")
        ferdig = false
        val fra = minOf(felt.selectionStart, felt.selectionEnd).coerceAtLeast(0)
        val til = maxOf(felt.selectionStart, felt.selectionEnd).coerceAtLeast(0)
        val for_ = felt.text.substring(0, fra)
        val tekst = when {
            inn == "()" -> if (for_.count { it == '(' } > for_.count { it == ')' } && for_.last().let { it.isDigit() || it in ")%!πe," || it == 'r' }) ")" else "("
            inn == "," && !Regex(".*\\d").matches(for_) -> "0,"
            else -> inn
        }
        if (inn == "," && Regex(".*,\\d*").matches(for_)) return
        val bytter = tekst in listOf("+", "×", "÷") && for_.isNotEmpty() && for_.last() in "+−×÷" && fra == til
        if (operator && inn != "−" && for_.isEmpty()) {
            if (historikk.isEmpty()) return
            felt.text.replace(fra, til, "Svar$tekst")
        } else felt.text.replace(if (bytter) fra - 1 else fra, til, tekst)
    }

    private fun slett() {
        ferdig = false
        val fra = minOf(felt.selectionStart, felt.selectionEnd)
        val til = maxOf(felt.selectionStart, felt.selectionEnd)
        if (fra != til) {
            felt.text.delete(fra, til)
            return
        }
        if (fra <= 0) return
        val enhet = Regex("(asin|acos|atan|sinh|cosh|tanh|sin|cos|tan|log|ln|abs|√|∛)\\($|Svar$|mod$").find(felt.text.substring(0, fra))
        felt.text.delete(fra - (enhet?.value?.length ?: 1), fra)
    }

    private fun tom() {
        ferdig = false
        if (felt.text.isEmpty() && historikk.isNotEmpty()) {
            AlertDialog.Builder(this).setMessage("Tøm historikken?").setPositiveButton("Tøm") { _, _ ->
                historikk = emptyList()
                lagre()
                visHistorikk()
            }.setNegativeButton("Avbryt", null).show()
        } else felt.setText("")
    }

    private fun regnUnderveis() {
        val r = runCatching { Motor.regn(felt.text.toString(), grader(), forrige) }
        verdi = r.getOrNull()
        val bareTall = Regex("[\\d,]*").matches(felt.text)
        svar.setTextColor(WaddleUi.palette(this).muted)
        svar.text = if (bareTall && !ferdig) "" else verdi?.let { Motor.vis(it) }.orEmpty()
    }

    private fun erLik() {
        val stykke = felt.text.toString()
        if (stykke.isEmpty() || ferdig) return
        val r = runCatching { Motor.regn(stykke, grader(), forrige) }
        val v = r.getOrElse {
            svar.setTextColor(WaddleUi.palette(this).text)
            svar.text = it.message?.ifEmpty { null } ?: "Kan ikke regnes ut"
            return
        }
        historikk = (historikk + (stykke to v)).takeLast(100)
        forrige = v
        lagre()
        visHistorikk()
        ferdig = true
        felt.setText(Motor.vis(v, grupper = false))
        felt.setSelection(felt.length())
        verdi = v
        svar.setTextColor(WaddleUi.palette(this).accent)
        svar.text = "= " + Motor.vis(v)
    }

    private fun lagre() {
        lager().edit().putString("historikk", historikk.joinToString("\n") { "${it.first}=${it.second}" }).apply()
    }

    private fun visHistorikk() {
        val ui = WaddleUi
        val k = this
        logg.removeAllViews()
        historikk.takeLast(30).forEach { (stykke, v) ->
            logg.addView(ui.column(k, 0).apply {
                val pad = ui.dp(k, WaddleTokens.SPACE_1)
                setPadding(0, pad, 0, pad)
                addView(ui.text(k, stykke, WaddleTokens.TEXT_SM, muted = true).apply { gravity = Gravity.END })
                addView(ui.text(k, Motor.vis(v)).apply { gravity = Gravity.END })
                contentDescription = "$stykke er lik ${Motor.vis(v)}. Trykk for å sette inn svaret, hold for å endre stykket."
                Deler.klikkbar(this) {
                    if (ferdig) felt.setText("")
                    ferdig = false
                    val s = Motor.vis(v, grupper = false)
                    val fra = felt.selectionStart.coerceAtLeast(0)
                    felt.text.insert(fra, if (s.startsWith("−") && fra > 0) "($s)" else s)
                }
                setOnLongClickListener {
                    ferdig = false
                    felt.setText(stykke)
                    felt.setSelection(felt.length())
                    true
                }
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        rull.post { rull.scrollTo(0, logg.height) }
    }

    private fun visFormer() {
        val v = verdi ?: return
        val alle = listOf("Svar" to Motor.vis(v)) + Motor.former(v)
        AlertDialog.Builder(this)
            .setTitle("Trykk for å kopiere")
            .setItems(alle.map { "${it.first}: ${it.second}" }.toTypedArray()) { _, i ->
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Svar", alle[i].second.replace("\u00A0", "").removeSuffix(" %").replace('−', '-')))
            }
            .show()
    }
}
