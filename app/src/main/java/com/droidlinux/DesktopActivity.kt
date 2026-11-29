package com.droidlinux

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.View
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

class DesktopActivity : Activity() {
    private var desktop: Process? = null
    private lateinit var log: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var web: WebView
    private val bridge by lazy { VncBridge(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("droid", MODE_PRIVATE)
        val id = intent.getStringExtra("id") ?: prefs.getString("last", null)
        val d = Catalog.all.firstOrNull { it.id == id }
        val mgr = LinuxManager(this)
        if (d == null || !mgr.isInstalled(d)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        prefs.edit().putString("last", d.id).apply()

        val me = this
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(me).apply {
                text = "☰ Distros"
                setOnClickListener { startActivity(Intent(me, MainActivity::class.java)) }
            })
            addView(Button(me).apply {
                text = "Launcher"
                setOnClickListener { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            })
            addView(Button(me).apply {
                text = "Log"
                setOnClickListener { toggleLog() }
            })
        }
        log = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setTextColor(Color.WHITE)
        }
        logScroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#222222"))
            addView(log)
        }
        web = WebView(this).apply {
            visibility = View.GONE
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    // El WebView no soporta pantalla completa: ocultar ese botón
                    view.evaluateJavascript(
                        "var b=document.getElementById('noVNC_fullscreen_button');" +
                            "if(b){b.style.display='none';}", null
                    )
                }
            }
        }
        val frame = FrameLayout(this).apply {
            addView(web)
            addView(logScroll)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 48, 0, 0)
            addView(bar)
            addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        })

        thread { runDesktop(mgr, d) }
    }

    private fun toggleLog() {
        if (logScroll.visibility == View.VISIBLE && web.visibility == View.VISIBLE) {
            logScroll.visibility = View.GONE
        } else {
            logScroll.visibility = View.VISIBLE
            logScroll.bringToFront()
        }
    }

    private fun runDesktop(mgr: LinuxManager, d: Distro) {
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
        say("\nIniciando escritorio...\n")
        val proc = mgr.start(d, listOf("-c", DesktopScripts.START))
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
