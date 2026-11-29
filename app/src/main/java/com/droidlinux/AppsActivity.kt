package com.droidlinux

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread

class AppsActivity : Activity() {
    private lateinit var mgr: LinuxManager
    private var distro: Distro? = null
    private var configured: List<Distro> = emptyList()

    private lateinit var header: TextView
    private lateinit var changeBtn: Button
    private lateinit var listBox: LinearLayout
    private lateinit var listScroll: ScrollView
    private lateinit var logPanel: LinearLayout
    private lateinit var log: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var closeBtn: Button
    private var busy = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mgr = LinuxManager(this)
        configured = Catalog.all.filter { mgr.config(it) != null }
        if (configured.isEmpty()) {
            Toast.makeText(this, "Primero instala y configura una distro", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(40), dp(16), dp(12))
        }
        root.addView(TextView(this).apply {
            text = "Tienda de programas"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
        })
        header = TextView(this).apply {
            textSize = 14f
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(header)

        changeBtn = Button(this).apply {
            text = "Cambiar distro"
            setOnClickListener { pickDistro() }
            visibility = if (configured.size > 1) View.VISIBLE else View.GONE
        }
        val customBtn = Button(this).apply {
            text = "Otro paquete…"
            setOnClickListener { askCustom() }
        }
        val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btns.addView(changeBtn, LinearLayout.LayoutParams(0, -2, 1f))
        btns.addView(customBtn, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(btns)

        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listScroll = ScrollView(this).apply { addView(listBox) }
        root.addView(listScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        log = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11f
        }
        logScroll = ScrollView(this).apply { addView(log) }
        closeBtn = Button(this).apply {
            text = "Cerrar"
            isEnabled = false
            setOnClickListener { closeLog() }
        }
        logPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(logScroll, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(closeBtn)
        }
        root.addView(logPanel, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        val wanted = configured.firstOrNull { it.id == intent.getStringExtra("id") }
        when {
            wanted != null -> select(wanted)
            configured.size == 1 -> select(configured[0])
            else -> pickDistro()
        }
    }

    private fun pickDistro() {
        AlertDialog.Builder(this)
            .setTitle("Elige la distro")
            .setItems(configured.map { it.name }.toTypedArray()) { _, i -> select(configured[i]) }
            .setCancelable(distro != null)
            .show()
    }

    private fun select(d: Distro) {
        distro = d
        header.text = "Distro: ${d.name}"
        refreshList()
    }

    private fun refreshList() {
        val d = distro ?: return
        listBox.removeAllViews()
        val rootfs = mgr.dir(d)
        AppStore.all.map { it.category }.distinct().forEach { cat ->
            listBox.addView(TextView(this).apply {
                text = cat.uppercase()
                textSize = 13f
                setTextColor(Color.parseColor("#FFB38A"))
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(16), 0, dp(6))
            })
            AppStore.all.filter { it.category == cat }.forEach { app ->
                listBox.addView(
                    row(d, rootfs, app),
                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
                )
            }
        }
    }

    private fun row(d: Distro, rootfs: File, app: AppItem): View {
        val reason = AppStore.reason(app, d.base)
        val installed = reason == null && AppStore.isInstalled(rootfs, app)
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(Color.parseColor("#2A211C"))
        }
        c.addView(TextView(this).apply {
            text = app.name + if (installed) "  ✓" else ""
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
        })
        c.addView(TextView(this).apply {
            text = app.desc
            textSize = 14f
            setTextColor(Color.parseColor("#D8C8BE"))
        })
        if (reason != null) {
            c.addView(TextView(this).apply {
                text = "⚠ $reason"
                textSize = 13f
                setTextColor(Color.parseColor("#FF8A80"))
                setPadding(0, dp(6), 0, 0)
            })
        } else {
            c.addView(Button(this).apply {
                text = if (installed) "Quitar" else "Instalar"
                setOnClickListener {
                    val s = AppStore.script(app, d.base, installed)
                    if (s != null) {
                        runScript((if (installed) "Quitando " else "Instalando ") + app.name, s)
                    }
                }
            })
        }
        return c
    }

    private fun askCustom() {
        val d = distro ?: return
        val et = EditText(this).apply {
            hint = "ej: htop nano"
            isSingleLine = true
        }
        val tool = if (d.base == "alpine") "apk" else "apt"
        AlertDialog.Builder(this)
            .setTitle("Instalar paquetes")
            .setMessage("Nombres separados por espacios (se instalan con $tool).")
            .setView(et)
            .setPositiveButton("Instalar") { _, _ ->
                val s = AppStore.customScript(d.base, et.text.toString())
                if (s == null) {
                    Toast.makeText(this, "Nombre de paquete no válido", Toast.LENGTH_LONG).show()
                } else {
                    runScript("Instalando paquetes", s)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun say(s: String) = runOnUiThread {
        log.append(s)
        logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun runScript(title: String, script: String) {
        val d = distro ?: return
        if (busy) return
        busy = true
        log.text = ""
        logPanel.visibility = View.VISIBLE
        listScroll.visibility = View.GONE
        closeBtn.isEnabled = false
        say("== $title ==\n")
        thread {
            try {
                val p = mgr.start(d, listOf("-c", script))
                try {
                    val r = p.inputStream.bufferedReader()
                    val buf = CharArray(2048)
                    while (true) {
                        val n = r.read(buf)
                        if (n < 0) break
                        say(String(buf, 0, n))
                    }
                } catch (_: Exception) {}
                val code = p.waitFor()
                say(if (code == 0) "\n✓ Listo\n" else "\n✗ Terminó con error (código $code)\n")
            } catch (e: Exception) {
                say("\nError: ${e.message}\n")
            }
            runOnUiThread {
                busy = false
                closeBtn.isEnabled = true
            }
        }
    }

    private fun closeLog() {
        logPanel.visibility = View.GONE
        listScroll.visibility = View.VISIBLE
        refreshList()
    }

    override fun onBackPressed() {
        if (busy) return
        if (logPanel.visibility == View.VISIBLE) closeLog() else super.onBackPressed()
    }
}
