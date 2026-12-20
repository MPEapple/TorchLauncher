package com.torch.launcher.input.platform

import android.content.Context
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText

class TextInput(context: Context) {

    private val edit = EditText(context).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI

        alpha = 0f
        isFocusable = true
        isFocusableInTouchMode = true
        visibility = View.INVISIBLE
    }

    private val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    var onCommit: ((String) -> Unit)? = null
    var onDelete: (() -> Unit)? = null
    var onEnter: (() -> Unit)? = null

    private val watcher = object : android.text.TextWatcher {
        private var composing = false

        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {

        }

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

        override fun afterTextChanged(s: android.text.Editable?) {
            val text = s?.toString().orEmpty()
            if (text.isEmpty()) return
            onCommit?.invoke(text)
            s?.clear()
        }
    }

    init {
        edit.addTextChangedListener(watcher)
        edit.setOnKeyListener { _, keyCode, event ->
            if (event.action != android.view.KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_DEL -> { onDelete?.invoke(); true }
                android.view.KeyEvent.KEYCODE_ENTER -> { onEnter?.invoke(); true }
                else -> false
            }
        }
    }

    fun attach(view: View) {
        if (edit.parent == null) {

            (view as? android.view.ViewGroup)?.addView(
                edit, 1, 1,
            )
        }
    }

    var isShowing: Boolean = false
        private set

    fun show() {
        isShowing = true
        edit.requestFocus()
        edit.post {
            imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun hide() {
        isShowing = false
        imm.hideSoftInputFromWindow(edit.windowToken, 0)
        edit.clearFocus()
    }

    fun release() {
        edit.removeTextChangedListener(watcher)
        (edit.parent as? android.view.ViewGroup)?.removeView(edit)
    }
}
