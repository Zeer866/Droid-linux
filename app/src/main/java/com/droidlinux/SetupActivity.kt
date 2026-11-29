package com.droidlinux

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.StatFs
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

class SetupActivity : Activity() {
    private lateinit var mgr: LinuxManager
    private val act: Activity get() = this

    private var step = 1
    private var distro: Distro = Catalog.all[0]
    private var de: DesktopEnv = DesktopCatalog.byId("lite")
    private var user = ""
    private var pass = ""
    private var installing = false
    private var installDone = false

    private lateinit var title: TextView
    private lateinit var stepLabel: TextView
    private lateinit var stepNum: TextView
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var back: Button
    private lateinit var next: Button
    private val segs = mutableListOf<View>()
    private var logView: TextView? = null

    private lateinit var userEt: EditText
    private lateinit var passEt: EditText
    private lateinit var pass2Et: EditText

    private val bg = Color.parseColor("#1B1512")
    private val cardColor = Color.parseColor("#2A211C")
    private val accent = Color.parseColor("#FFB38A")
    private val fg = Color.parseColor("#F5E6DC")
    private val dim = Color.parseColor("#3A302A")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mgr = LinuxManager(this)
        Catalog.all.firstOrNull { it.id == intent.getStringExtra("id") }?.let {
            distro = it
            de = if (it.preset) DesktopCatalog.byId("lite") else DesktopCatalog.all[0]
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(16), dp(36), dp(16), dp(12))
        }

        title = TextView(act).apply {
            textSize = 24f
            setTextColor(fg)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        val bar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(8))
        }
        repeat(4) {
            val v = View(act)
            segs.add(v)
            bar.addView(v, LinearLayout.LayoutParams(0, dp(4), 1f).apply {
                setMargins(dp(2), 0, dp(2), 0)
            })
        }
        root.addView(bar)

        stepLabel = TextView(act).apply {
            textSize = 13f
            setTextColor(fg)
            typeface = Typeface.DEFAULT_BOLD
        }
        stepNum = TextView(act).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#9A8A80"))
            typeface = Typeface.DEFAULT_BOLD
        }
        val labels = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
        labels.addView(stepLabel, LinearLayout.LayoutParams(0, -2, 1f))
        labels.addView(stepNum)
        root.addView(labels)

        val gb = StatFs(filesDir.path).availableBytes / 1_000_000_000.0
        root.addView(TextView(act).apply {
            text = "💾 %.1f GB libres en este teléfono".format(gb)
            textSize = 14f
            setTextColor(fg)
            setPadding(0, dp(12), 0, dp(8))
        })

        content = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(act).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        back = Button(act).apply { text = "Atrás" }
        next = Button(act).apply { text = "Siguiente" }
        val footer = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
        footer.addView(back, LinearLayout.LayoutParams(0, -2, 1f))
        footer.addView(next, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(footer)

        setContentView(root)

        back.setOnClickListener { onBackPressed() }
        next.setOnClickListener {
            when (step) {
                1, 2 -> { step++; render() }
                3 -> if (validateAccount()) { step = 4; render() }
                4 -> {
                    if (installDone) {
                        startActivity(
                            Intent(act, DesktopActivity::class.java).putExtra("id", distro.id)
                        )
                        finish()
                    } else if (!installing) {
                        runInstall()
                    }
                }
            }
        }
        render()
    }

    override fun onBackPressed() {
        if (installing) return
        if (step > 1) { step--; render() } else super.onBackPressed()
    }

    private fun render() {
        content.removeAllViews()
        logView = null
        segs.forEachIndexed { i, v -> v.setBackgroundColor(if (i < step) accent else dim) }
        stepNum.text = "PASO $step DE 4"
        back.visibility = if (step == 1) View.INVISIBLE else View.VISIBLE
        next.text = if (step == 3) "Instalar" else "Siguiente"
        next.isEnabled = true
        when (step) {
            1 -> { title.text = "Distribución"; stepLabel.text = "DISTRO"; renderDistros() }
            2 -> { title.text = "Escritorio"; stepLabel.text = "ESCRITORIO"; renderDesktops() }
            3 -> { title.text = "Tu cuenta"; stepLabel.text = "CUENTA"; renderAccount() }
            4 -> { title.text = "Instalando"; stepLabel.text = "INSTALACIÓN"; renderInstall() }
        }
    }

    private fun lp() = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }

    private fun optionCard(
        name: String, tag: String?, desc: String, selected: Boolean, onClick: () -> Unit
    ): View {
        val c = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(cardColor)
                setStroke(dp(2), if (selected) accent else cardColor)
            }
            setOnClickListener { onClick() }
        }
        c.addView(TextView(act).apply {
            text = name
            textSize = 20f
            setTextColor(fg)
            typeface = Typeface.DEFAULT_BOLD
        })
        if (tag != null) c.addView(TextView(act).apply {
            text = tag
            textSize = 13f
            setTextColor(accent)
        })
        c.addView(TextView(act).apply {
            text = desc
            textSize = 15f
            setTextColor(Color.parseColor("#D8C8BE"))
            setPadding(0, dp(6), 0, 0)
        })
        return c
    }

    private fun renderDistros() {
        val descs = mapOf(
            "droidlinux" to "Perfil listo para usar: Alpine con escritorio Droid Lite, " +
                "Firefox, editor de código (Geany) y terminal. Lo más ligero.",
            "alpine" to "Muy ligera y rápida. Tú eliges el escritorio.",
            "ubuntu" to "Más compatible con programas, pero más pesada."
        )
        Catalog.all.forEach { d ->
            content.addView(
                optionCard(
                    d.name,
                    if (d.id == "droidlinux") "Recomendada" else null,
                    descs[d.id] ?: "",
                    d.id == distro.id
                ) {
                    val wasPreset = distro.preset
                    distro = d
                    if (d.preset) de = DesktopCatalog.byId("lite")
                    else if (wasPreset) de = DesktopCatalog.all[0]
                    render()
                },
                lp()
            )
        }
    }

    private fun renderDesktops() {
        if (distro.preset) {
            val lite = DesktopCatalog.byId("lite")
            content.addView(TextView(act).apply {
                text = "DroidLinux ya incluye su escritorio ligero."
                textSize = 15f
                setTextColor(Color.parseColor("#D8C8BE"))
                setPadding(0, 0, 0, dp(12))
            })
            content.addView(optionCard(lite.name, lite.approx, lite.desc, true) {}, lp())
            return
        }
        DesktopCatalog.all.forEach { e ->
            val tag = (if (e.recommended) "Recomendado · " else "") + e.approx
            content.addView(
                optionCard(e.name, tag, e.desc, e.id == de.id) { de = e; render() },
                lp()
            )
        }
    }

    private fun field(hint: String, password: Boolean, value: String = ""): EditText =
        EditText(act).apply {
            this.hint = hint
            setText(value)
            setTextColor(fg)
            setHintTextColor(Color.parseColor("#7A6A60"))
            isSingleLine = true
            inputType = if (password)
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            else
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }

    private fun renderAccount() {
        content.addView(TextView(act).apply {
            text = "Se creará un usuario dentro de Linux. La contraseña sirve para " +
                "iniciar sesión y para usar sudo (instalar programas)."
            textSize = 15f
            setTextColor(Color.parseColor("#D8C8BE"))
            setPadding(0, 0, 0, dp(12))
        })
        userEt = field("Usuario (minúsculas)", false, user)
        passEt = field("Contraseña", true)
        pass2Et = field("Repetir contraseña", true)
        content.addView(userEt, lp())
        content.addView(passEt, lp())
        content.addView(pass2Et, lp())
    }

    private fun validateAccount(): Boolean {
        val u = userEt.text.toString().trim()
        val p = passEt.text.toString()
        val p2 = pass2Et.text.toString()
        user = u
        val msg = when {
            !Regex("^[a-z_][a-z0-9_-]{0,30}\$").matches(u) ->
                "Usuario inválido: usa minúsculas, números, - o _"
            u == "root" -> "Elige un usuario distinto de root"
            p.length < 4 -> "La contraseña debe tener al menos 4 caracteres"
            p != p2 -> "Las contraseñas no coinciden"
            else -> null
        }
        if (msg != null) {
            Toast.makeText(act, msg, Toast.LENGTH_LONG).show()
            return false
        }
        pass = p
        return true
    }

    private fun renderInstall() {
        logView = TextView(act).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setTextColor(fg)
        }
        content.addView(logView)
        back.visibility = View.INVISIBLE
        if (installDone) {
            next.text = "Abrir escritorio"
        } else if (!installing) {
            runInstall()
        } else {
            next.isEnabled = false
            next.text = "Instalando..."
        }
    }

    private fun say(s: String) = runOnUiThread {
        logView?.append(s)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun fail() = runOnUiThread {
        installing = false
        next.isEnabled = true
        next.text = "Reintentar"
        back.visibility = View.VISIBLE
    }

    private fun runInstall() {
        installing = true
        installDone = false
        next.isEnabled = false
        next.text = "Instalando..."
        back.visibility = View.INVISIBLE

        val chosenDistro = distro
        val chosenDe = if (distro.preset) DesktopCatalog.byId("lite") else de
        val chosenUser = user
        val envMap = mapOf("DL_USER" to user, "DL_PASS" to pass)
        val base = chosenDistro.base

        thread {
            try {
                mgr.install(chosenDistro) { say(it + "\n") }

                fun exec(label: String, script: String, env: Map<String, String> = emptyMap()): Boolean {
                    say("\n== $label ==\n")
                    val p = mgr.start(chosenDistro, listOf("-c", script), env)
                    val r = p.inputStream.bufferedReader()
                    val buf = CharArray(2048)
                    while (true) {
                        val n = r.read(buf)
                        if (n < 0) break
                        say(String(buf, 0, n))
                    }
                    val code = p.waitFor()
                    if (code != 0) say("\n[$label terminó con código $code]\n")
                    return code == 0
                }

                if (!exec("Instalando ${chosenDe.name}", DesktopScripts.install(base, chosenDe))) {
                    fail(); return@thread
                }
                if (!exec("Creando usuario", DesktopScripts.createUser(base), envMap)) {
                    fail(); return@thread
                }
                val appsLabel = if (chosenDistro.preset)
                    "Instalando Firefox y editor de código (Geany)"
                else
                    "Instalando Firefox y editor de texto"
                exec(appsLabel, DesktopScripts.apps(base, chosenDistro.preset))

                mgr.writeConfig(chosenDistro, DistroConfig(chosenDe.id, chosenUser))
                pass = ""
                say("\n✓ Listo\n")
                runOnUiThread {
                    installing = false
                    installDone = true
                    next.isEnabled = true
                    next.text = "Abrir escritorio"
                }
            } catch (e: Exception) {
                say("\nError: ${e.message}\n")
                fail()
            }
        }
    }
}
