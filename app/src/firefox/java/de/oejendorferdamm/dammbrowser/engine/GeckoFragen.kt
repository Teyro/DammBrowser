package de.oejendorferdamm.dammbrowser.engine

import android.app.Activity
import android.app.AlertDialog
import android.widget.ArrayAdapter
import android.widget.EditText
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ChoicePrompt.Choice
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse

/** Rückfragen von Seiten. GeckoView zeigt von sich aus nichts an – ohne das hier gehen nicht einmal Auswahllisten (<select>). */
class GeckoFragen(private val a: Activity, private val e: Ereignisse) : PromptDelegate {
    private var offen: AlertDialog? = null

    fun schliessen() { offen?.dismiss(); offen = null }

    private fun zeige(p: PromptDelegate.BasePrompt, titel: String?, bau: AlertDialog.Builder.(antwort: (PromptResponse) -> Unit) -> Unit): GeckoResult<PromptResponse> {
        val r = GeckoResult<PromptResponse>()
        var beantwortet = false
        fun antwort(x: PromptResponse) { if (!beantwortet) { beantwortet = true; r.complete(x) } }
        offen = AlertDialog.Builder(a).setTitle(titel?.ifBlank { null }).apply { bau(::antwort) }
            .setOnDismissListener { if (!beantwortet) antwort(p.dismiss()) }.show()
        return r
    }

    override fun onAlertPrompt(session: GeckoSession, prompt: PromptDelegate.AlertPrompt) =
        zeige(prompt, prompt.title) { setMessage(prompt.message).setPositiveButton("OK", null) }

    override fun onButtonPrompt(session: GeckoSession, prompt: PromptDelegate.ButtonPrompt) = zeige(prompt, prompt.title) { antwort ->
        setMessage(prompt.message)
        setPositiveButton("OK") { _, _ -> antwort(prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE)) }
        setNegativeButton("Abbrechen") { _, _ -> antwort(prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE)) }
    }

    override fun onTextPrompt(session: GeckoSession, prompt: PromptDelegate.TextPrompt) = zeige(prompt, prompt.title) { antwort ->
        val feld = EditText(a).apply { setText(prompt.defaultValue) }
        setMessage(prompt.message).setView(feld)
        setPositiveButton("OK") { _, _ -> antwort(prompt.confirm(feld.text.toString())) }
        setNegativeButton("Abbrechen", null)
    }

    override fun onChoicePrompt(session: GeckoSession, prompt: PromptDelegate.ChoicePrompt): GeckoResult<PromptResponse> {
        val liste = flach(prompt.choices)
        val namen = liste.map { it.label }
        return zeige(prompt, prompt.message ?: prompt.title) { antwort ->
            if (prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE) {
                val an = BooleanArray(liste.size) { liste[it].selected }
                setMultiChoiceItems(namen.toTypedArray(), an) { _, i, ja -> an[i] = ja }
                setPositiveButton("OK") { _, _ -> antwort(prompt.confirm(liste.filterIndexed { i, c -> an[i] && waehlbar(c) }.toTypedArray())) }
                setNegativeButton("Abbrechen", null)
            } else {
                val adapter = object : ArrayAdapter<String>(a, android.R.layout.simple_list_item_single_choice, namen) {
                    override fun areAllItemsEnabled() = false
                    override fun isEnabled(position: Int) = waehlbar(liste[position])
                }
                setSingleChoiceItems(adapter, liste.indexOfFirst { it.selected }) { d, i -> antwort(prompt.confirm(liste[i])); d.dismiss() }
            }
        }
    }

    /** Gruppen (<optgroup>) als Überschrift, darunter ihre Einträge */
    private fun flach(c: Array<Choice>): List<Choice> = c.filter { !it.separator }.flatMap { listOf(it) + (it.items?.let(::flach) ?: emptyList()) }
    private fun waehlbar(c: Choice) = !c.disabled && c.items == null

    override fun onFilePrompt(session: GeckoSession, prompt: PromptDelegate.FilePrompt): GeckoResult<PromptResponse> {
        val r = GeckoResult<PromptResponse>()
        val mehrere = prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE
        e.dateien(prompt.mimeTypes?.toList().orEmpty(), mehrere) { l ->
            r.complete(when { l.isEmpty() -> prompt.dismiss(); mehrere -> prompt.confirm(a, l.toTypedArray()); else -> prompt.confirm(a, l[0]) })
        }
        return r
    }

    // „Seite wirklich verlassen?“ bzw. „Formular erneut senden?“ – am Board nie aufhalten
    override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: PromptDelegate.BeforeUnloadPrompt): GeckoResult<PromptResponse> =
        GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
    override fun onRepostConfirmPrompt(session: GeckoSession, prompt: PromptDelegate.RepostConfirmPrompt): GeckoResult<PromptResponse> =
        GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
}
