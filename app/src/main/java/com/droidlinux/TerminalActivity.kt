package com.droidlinux

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

class TerminalActivity : Activity() {
    private var proc: Process? = null
    private lateinit var out: TextView
    private lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val distro = Catalog.all.first { it.id == intent.getStringExtra("id") }
        val mgr = LinuxManager(this)
        val cfg = mgr.config(distro)

        out = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setTextIsSelectable(true)
        }
        scroll = ScrollView(this).apply { addView(out) }
        val input = EditText(this).apply {
            hint = "comando"
            typeface = Typeface.MONOSPACE
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 64, 16, 16)
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(input, LinearLayout.LayoutParams(-1, -2))
        }
        setContentView(root)

        val p = try {
            mgr.start(distro, loginAs = cfg?.user)
        } catch (e: Exception) {
            append("Error al iniciar: ${e.message}\n")
            return
        }
        proc = p

        thread {
            try {
                val r = p.inputStream.bufferedReader()
                val buf = CharArray(2048)
                while (true) {
                    val n = r.read(buf)
                    if (n < 0) break
                    append(String(buf, 0, n))
                }
            } catch (_: Exception) {
            }
            append("\n[proceso terminado]\n")
        }

        input.setOnEditorActionListener { v, _, _ ->
            val cmd = v.text.toString()
            v.text = ""
            append("\$ $cmd\n")
            thread {
                try {
                    p.outputStream.apply { write((cmd + "\n").toByteArray()); flush() }
                } catch (_: Exception) {
                }
            }
            true
        }
    }

    private fun append(s: String) = runOnUiThread {
        out.append(s)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        proc?.destroy()
        super.onDestroy()
    }
}
