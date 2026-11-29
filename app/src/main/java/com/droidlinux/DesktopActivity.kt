package com.droidlinux

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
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

class DesktopActivity : Activity() {
    private lateinit var log: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var web: WebView
    private lateinit var panel: LinearLayout
    private var keyboardOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!SessionService.ready) {
            val i = Intent(this, HomeActivity::class.java)
            intent.getStringExtra("id")?.let { i.putExtra("id", it) }
            startActivity(i)
            finish()
            return
        }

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
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#222222"))
            addView(log)
        }

        web = WebView(this).apply {
            isFocusableInTouchMode = true
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    view.evaluateJavascript(
                        "var b=document.getElementById('noVNC_fullscreen_button');" +
                            "if(b){b.style.display='none';}", null
                    )
                }
            }
        }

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
        panel.addView(btn("Tienda") {
            startActivity(Intent(me, AppsActivity::class.java).putExtra("id", intent.getStringExtra("id")))
        })
        panel.addView(btn("Log") { toggleLog() })
        panel.addView(btn("Detener Linux") {
            SessionService.stop(me)
            finish()
        })

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(btn("⌨") { toggleKeyboard() }.apply { alpha = 0.7f })
            addView(btn("🏠") { finish() }.apply { alpha = 0.7f })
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
            addView(menu, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END))
        }
        setContentView(root)
        goImmersive()

        root.viewTreeObserver.addOnGlobalLayoutListener {
            val r = Rect()
            root.getWindowVisibleDisplayFrame(r)
            val full = root.rootView.height
            val kb = full - r.bottom
            val pad = if (kb > full * 0.15) kb else 0
            if (root.paddingBottom != pad) root.setPadding(0, 0, 0, pad)
        }

        web.loadUrl(
            "http://127.0.0.1:6080/vnc.html?autoconnect=true&resize=scale" +
                "&quality=5&compression=1" +
                "&host=127.0.0.1&port=6080&path=websockify"
        )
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

    private fun showKeyboard() {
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
        if (logScroll.visibility == View.VISIBLE) {
            logScroll.visibility = View.GONE
        } else {
            log.text = SessionService.log.toString()
            logScroll.visibility = View.VISIBLE
            logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    override fun onBackPressed() {
        finish()
    }
}
