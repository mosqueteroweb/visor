package com.visor.archivos.editor

import android.annotation.SuppressLint
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.Layout
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText

/**
 * Cuadro de escribir de Android, solo con texto: lo que se pega pierde el formato. Se usa este y no el
 * de Compose porque al teclear recoloca solo el párrafo que cambia, y aguanta textos mucho más largos.
 * Lo que dejaría el texto sin poder editarse ([TextFile.editable]) se rechaza entero, mejor que pegar un
 * trozo sin que se note, y se entrega a [onTooLong] tal como habría quedado.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class PlainTextView(context: Context, initial: String, private val onTooLong: (String) -> Unit, private val onChange: (String) -> Unit) : EditText(context) {
    init {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        gravity = Gravity.TOP or Gravity.START
        breakStrategy = Layout.BREAK_STRATEGY_SIMPLE
        hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        background = null
        // El texto lo guarda el borrador: en el estado de la pantalla, uno largo cerraría la app
        isSaveEnabled = false
        filters = arrayOf(InputFilter { source, start, end, dest, dstart, dend -> limit(source.subSequence(start, end), dest, dstart, dend) })
        setText(initial)
        setSelection(length())
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable) = onChange(s.toString())
        })
    }

    private fun limit(added: CharSequence, dest: Spanned, dstart: Int, dend: Int): CharSequence? {
        // Solo cambian las líneas que toca el cambio
        val from = if (dstart == 0) 0 else TextUtils.lastIndexOf(dest, '\n', dstart - 1) + 1
        val to = TextUtils.indexOf(dest, '\n', dend).let { if (it < 0) dest.length else it }
        val tooMuch = added.length > dend - dstart && dest.length - (dend - dstart) + added.length > TextFile.MAX_EDIT
        val size = dstart - from + added.length + to - dend
        if (!tooMuch && size <= TextFile.MAX_LINE) return null

        fun result(first: Int, last: Int) = TextUtils.substring(dest, first, dstart) + added + TextUtils.substring(dest, dend, last)
        val tooWide = TextFile.longestLine(result(from, to)) > maxOf(TextFile.MAX_LINE, TextFile.longestLine(TextUtils.substring(dest, from, to)))
        if (!tooMuch && !tooWide) return null
        onTooLong(result(0, dest.length))
        return dest.subSequence(dstart, dend)
    }

    override fun onTextContextMenuItem(id: Int): Boolean =
        super.onTextContextMenuItem(if (id == android.R.id.paste) android.R.id.pasteAsPlainText else id)

    /** Pega en el cursor (o sobre lo seleccionado). Devuelve false si no hay texto que pegar. */
    fun pasteText(): Boolean {
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClipDescription
        if (clip == null || !clip.hasMimeType("text/*") && !clip.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)) return false
        requestFocus()
        return onTextContextMenuItem(android.R.id.pasteAsPlainText)
    }
}
