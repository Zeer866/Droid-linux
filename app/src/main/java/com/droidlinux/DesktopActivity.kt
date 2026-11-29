package com.droidlinux

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.math.abs

class DesktopActivity : Activity() {
    private var desktop: Process? = null
    private lateinit var log: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var web: WebView
    private lateinit var panel: LinearLayout
    private lateinit var autoBtn: Button
    private lateinit var prefs: android.content.SharedPreferences
    private val bridge by lazy { VncBridge(this) }

    private var autoKeyboard = true
    private var downX = 0f
    private var downY = 0f
    private var downT = 0L
    private var multiTouch = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("droid", MODE_PRIVATE)
        val id = intent.getStringExtra("id") ?: prefs.getString("last", null)
        val d = Catalog.all.firstOrNull { it.id == id }
        val mgr = LinuxManager(this)
        if (d == null || !mgr.isInstalled(d)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        prefs.edit().putString("last", d.id).apply()
        autoKeyboard = prefs.getBoolean("auto_kb", true)

        // Horizontal (quita esta línea si quieres que gire libremente)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        if (Build.VERSION.SDK_INT >= 28) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }

        val me = this

        log = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setTextColor(Color.WHITE)
            setPadding(24, 24, 24, 24)
        }
        logScroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#222222"))
            addView(log)
        }

        web = WebView(this).apply {
            visibility = View.GONE
            isFocusableInTouchMode = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    // El WebView no soporta pantalla completa de noVNC: ocultar ese botón
                    view.evaluateJavascript(
                        "var b=document.getElementById('noVNC_fullscreen_button');" +
                            "if(b){b.style.display='none';}", null
                    )
                }
            }
            setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = ev.x; downY = ev.y; downT = ev.eventTime; multiTouch = false
                    }
                    MotionEvent.ACTION_POINTER_DOWN -> multiTouch = true
                    MotionEvent.ACTION_UP -> {
                        val tap = !multiTouch &&
                            abs(ev.x - downX) < 24 && abs(ev.y - downY) < 24 &&
                            ev.eventTime - downT < 350
                        if (tap && autoKeyboard) postDelayed({ showKeyboard() }, 250)
                    }
                }
                false
            }
        }

        // Menú flotante
        fun btn(label: String, onClick: () -> Unit) = Button(me).apply {
            text = label
            setOnClickListener { onClick() }
        }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#DD222222"))
            setPadding(8, 8, 8, 8)
        }
        panel.addView(btn("☰ Distros") { startActivity(Intent(me, MainActivity::class.java)) })
        panel.addView(btn("Launcher") { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) })
        panel.addView(btn("Log") { toggleLog() })
        autoBtn = btn("") {
            autoKeyboard = !autoKeyboard
            prefs.edit().putBoolean("auto_kb", autoKeyboard).apply()
            updateAutoText()
        }
        updateAutoText()
        panel.addView(autoBtn)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(btn("⌨") { toggleKeyboard() }.apply { alpha = 0.7f })
            addView(btn("☰") {
                panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }.apply { alpha = 0.7f })
        }
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            addView(row)
            addView(panel)
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(web, FrameLayout.LayoutParams(-1, -1))
            addView(logScroll, FrameLayout.LayoutParams(-1, -1))
            addView(
                menu,
                FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)
            )
        }
        setContentView(root)
        goImmersive()

        // Al salir el teclado, reducir el área para que no tape el escritorio
        root.viewTreeObserver.addOnGlobalLayoutListener {
            val r = Rect()
            root.getWindowVisibleDisplayFrame(r)
            val full = root.rootView.height
            val kb = full - r.bottom
            val pad = if (kb > full * 0.15) kb else 0
            if (root.paddingBottom != pad) root.setPadding(0, 0, 0, pad)
        }

        val (w, h) = screenGeometry()
        thread { runDesktop(mgr, d, w, h) }
    }

    private fun updateAutoText() {
        autoBtn.text = "Auto teclado: " + if (autoKeyboard) "ON" else "OFF"
    }

    /** Tamaño del escritorio con la misma proporción que la pantalla (horizontal). */
    private fun screenGeometry(): Pair<Int, Int> {
        val m = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(m)
        var w = maxOf(m.widthPixels, m.heightPixels).toDouble()
        var h = minOf(m.widthPixels, m.heightPixels).toDouble()
        if (w > 1280) {
            h = h * 1280 / w
            w = 1280.0
        }
        return Pair((w.toInt() / 8) * 8, (h.toInt() / 2) * 2)
    }

    private fun goImmersive() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) goImmersive()
    }

    private var keyboardOpen = false

    private fun showKeyboard() {
        if (web.visibility != View.VISIBLE) return
        web.requestFocus()
        web.evaluateJavascript(
            "var k=document.getElementById('noVNC_keyboardinput'); if(k){k.focus();}", null
        )
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(web, 0)
        keyboardOpen = true
    }

    private fun hideKeyboard() {
        web.evaluateJavascript(
            "var k=document.getElementById('noVNC_keyboardinput'); if(k){k.blur();}", null
        )
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(web.windowToken, 0)
        keyboardOpen = false
    }

    private fun toggleKeyboard() {
        if (keyboardOpen) hideKeyboard() else showKeyboard()
    }

    private fun toggleLog() {
        logScroll.visibility =
            if (logScroll.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    private fun runDesktop(mgr: LinuxManager, d: Distro, w: Int, h: Int) {
        val baseMarker = File(mgr.dir(d), ".desktop_ok")
        val appsMarker = File(mgr.dir(d), ".apps_ok")

        if (!baseMarker.exists()) {
            say("Instalando escritorio (puede tardar varios minutos)...\n")
            val p = mgr.start(d, listOf("-c", DesktopScripts.install(d.id)))
            pump(p)
            if (p.waitFor() != 0) {
                say("\nFalló la instalación. Revisa el log de arriba.\n")
                return
            }
            baseMarker.writeText("ok")
        }

        if (!appsMarker.exists()) {
            say("\nInstalando aplicaciones (Firefox y editor de texto)...\n")
            val p = mgr.start(d, listOf("-c", DesktopScripts.apps(d.id)))
            pump(p)
            if (p.waitFor() == 0) {
                appsMarker.writeText("ok")
            } else {
                say("\nNo se pudieron instalar las apps. Se abre el escritorio igual.\n")
            }
        }

        bridge.start()
        say("\nIniciando escritorio ${w}x$h...\n")
        val proc = mgr.start(d, listOf("-c", DesktopScripts.start(w, h)))
        desktop = proc
        thread { pump(proc) }

        repeat(90) {
            if (portOpen(5901)) {
                Thread.sleep(3000)
                runOnUiThread { showDesktop() }
                return
            }
            Thread.sleep(1000)
        }
        say("\nEl escritorio no abrió el puerto 5901.\n")
    }

    private fun showDesktop() {
        web.visibility = View.VISIBLE
        logScroll.visibility = View.GONE
        web.loadUrl(
            "http://127.0.0.1:6080/vnc.html?autoconnect=true&resize=scale" +
                "&host=127.0.0.1&port=6080&path=websockify"
        )
    }

    private fun portOpen(port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 500) }
        true
    } catch (_: Exception) { false }

    private fun pump(p: Process) {
        val r = p.inputStream.bufferedReader()
        val buf = CharArray(2048)
        while (true) {
            val n = r.read(buf)
            if (n < 0) break
            say(String(buf, 0, n))
        }
    }

    private fun say(s: String) = runOnUiThread {
        log.append(s)
        if (log.length() > 20000) log.text = log.text.takeLast(10000)
        logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        desktop?.destroy()
        bridge.stop()
        super.onDestroy()
    }
}
