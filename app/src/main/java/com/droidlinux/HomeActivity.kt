package com.droidlinux

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class HomeActivity : Activity() {
    private lateinit var mgr: LinuxManager
    private lateinit var prefs: android.content.SharedPreferences
    private var distro: Distro? = null
    private var cfg: DistroConfig? = null
    private var wall = 0
    private var busy = false

    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var dateTv: TextView
    private lateinit var statusTv: TextView
    private lateinit var grid: LinearLayout
    private lateinit var dock: LinearLayout
    private lateinit var busyBox: TextView

    private val walls = listOf(
        intArrayOf(Color.parseColor("#CFE3E0"), Color.parseColor("#0E8F6B"), Color.parseColor("#00C98A")),
        intArrayOf(Color.parseColor("#1B1B3A"), Color.parseColor("#4A2C7A"), Color.parseColor("#B5459A")),
        intArrayOf(Color.parseColor("#0F2027"), Color.parseColor("#203A43"), Color.parseColor("#2C5364")),
        intArrayOf(Color.parseColor("#232526"), Color.parseColor("#414345"), Color.parseColor("#6B6E70"))
    )

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mgr = LinuxManager(this)
        prefs = getSharedPreferences("droid", MODE_PRIVATE)
        wall = prefs.getInt("wall", 0) % walls.size
        pickDistro()

        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        dateTv = TextView(this).apply {
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setShadowLayer(8f, 0f, 2f, Color.parseColor("#66000000"))
        }
        statusTv = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#E6FFFFFF"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener { onStatusTap() }
        }
        grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            addView(grid)
            isVerticalScrollBarEnabled = false
        }
        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setColor(Color.parseColor("#33FFFFFF"))
            }
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(48), dp(12), dp(12))
            addView(dateTv, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
            addView(statusTv, LinearLayout.LayoutParams(-1, -2))
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(24) })
            addView(dock, LinearLayout.LayoutParams(-1, -2))
        }
        busyBox = TextView(this).apply {
            visibility = View.GONE
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(16), dp(24), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#CC000000"))
            }
        }
        root = FrameLayout(this).apply {
            addView(content, FrameLayout.LayoutParams(-1, -1))
            addView(busyBox, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        }
        applyWallpaper()

        @Suppress("DEPRECATION")
        root.setOnApplyWindowInsetsListener { _, insets ->
            content.setPadding(
                dp(12), insets.systemWindowInsetTop + dp(24),
                dp(12), insets.systemWindowInsetBottom + dp(12)
            )
            insets
        }
        val change = View.OnLongClickListener { cycleWallpaper(); true }
        content.setOnLongClickListener(change)
        grid.setOnLongClickListener(change)
        scroll.setOnLongClickListener(change)

        setContentView(root)
        refreshIcons()
        updateText()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pickDistro()
        refreshIcons()
        updateText()
    }

    override fun onResume() {
        super.onResume()
        refreshIcons()
        updateText()
    }

    override fun onBackPressed() {
        // Es el launcher: no hay a dónde volver.
    }

    private fun pickDistro() {
        val configured = Catalog.all.filter { mgr.config(it) != null }
        val id = intent?.getStringExtra("id") ?: prefs.getString("last", null)
        distro = configured.firstOrNull { it.id == id }
            ?: configured.firstOrNull { it.preset }
            ?: configured.firstOrNull()
        cfg = distro?.let { mgr.config(it) }
        distro?.let { prefs.edit().putString("last", it.id).apply() }
    }

    private fun applyWallpaper() {
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, walls[wall])
    }

    private fun cycleWallpaper() {
        wall = (wall + 1) % walls.size
        prefs.edit().putInt("wall", wall).apply()
        applyWallpaper()
    }

    private fun updateText() {
        dateTv.text = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date())
        statusTv.text = when {
            distro == null -> "No hay distro instalada. Abre Ajustes para instalar DroidLinux"
            SessionService.ready -> "● Linux activo · toca para detener"
            SessionService.starting -> "◐ Iniciando Linux…"
            else -> "○ Linux apagado · se enciende al abrir una app"
        }
    }

    private fun onStatusTap() {
        if (!SessionService.ready && !SessionService.starting) return
        AlertDialog.Builder(this)
            .setTitle("¿Detener Linux?")
            .setMessage("Se cerrarán todas las apps de Linux.")
            .setPositiveButton("Detener") { _, _ ->
                SessionService.stop(this)
                statusTv.postDelayed({ updateText() }, 600)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun refreshIcons() {
        grid.removeAllViews()
        dock.removeAllViews()
        val gridCells = mutableListOf<View>()
        val dockCells = mutableListOf<View>()

        val d = distro
        if (d != null) {
            val rootfs = mgr.dir(d)
            LinuxApps.all.forEach { app ->
                val bin = LinuxApps.findBin(rootfs, app) ?: return@forEach
                val v = cell(app.emoji, app.name, app.color) { openLinuxApp(bin) }
                if (app.dock && dockCells.size < 4) dockCells.add(v) else gridCells.add(v)
            }
        }
        gridCells.add(cell("🛍️", "Tienda", "#6A1B9A") {
            startActivity(Intent(this, AppsActivity::class.java).apply {
                distro?.let { putExtra("id", it.id) }
            })
        })
        gridCells.add(cell("💻", "Termux", "#263238") { openTermux() })
        gridCells.add(cell("⚙️", "Ajustes", "#455A64") {
            startActivity(Intent(this, MainActivity::class.java))
        })

        fillRows(grid, gridCells)
        if (dockCells.isEmpty()) {
            dock.visibility = View.GONE
        } else {
            dock.visibility = View.VISIBLE
            dockCells.forEach { dock.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
        }
    }

    private fun fillRows(target: LinearLayout, cells: List<View>) {
        cells.chunked(4).forEach { rowCells ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowCells.forEach { row.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
            repeat(4 - rowCells.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            }
            target.addView(row)
        }
    }

    private fun cell(emoji: String, label: String, color: String, onClick: () -> Unit): View {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
            setOnClickListener { onClick() }
        }
        c.addView(
            TextView(this).apply {
                text = emoji
                textSize = 26f
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.parseColor(color))
                }
            },
            LinearLayout.LayoutParams(dp(60), dp(60))
        )
        c.addView(
            TextView(this).apply {
                text = label
                textSize = 12f
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setShadowLayer(4f, 0f, 1f, Color.BLACK)
            },
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) }
        )
        return c
    }

    private fun screenGeometry(): Pair<Int, Int> {
        val m = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(m)
        var w = maxOf(m.widthPixels, m.heightPixels).toDouble()
        var h = minOf(m.widthPixels, m.heightPixels).toDouble()
        if (w > 1024) {
            h = h * 1024 / w
            w = 1024.0
        }
        return Pair((w.toInt() / 8) * 8, (h.toInt() / 2) * 2)
    }

    private fun showBusy(msg: String) {
        busyBox.text = msg
        busyBox.visibility = View.VISIBLE
    }

    private fun hideBusy() {
        busyBox.visibility = View.GONE
    }

    private fun openLinuxApp(bin: String) {
        val d = distro ?: return
        val c = cfg ?: return
        if (busy) return
        if (SessionService.ready) {
            launchApp(d, c, bin)
            return
        }
        busy = true
        showBusy("Iniciando Linux…\nLa primera vez tarda un poco")
        val (w, h) = screenGeometry()
        SessionService.start(applicationContext, d.id, w, h)
        thread {
            var t = 0
            while (!SessionService.ready && t < 180) {
                if (t > 3 && !SessionService.starting) break
                Thread.sleep(1000)
                t++
            }
            runOnUiThread {
                busy = false
                hideBusy()
                updateText()
                if (SessionService.ready) {
                    launchApp(d, c, bin)
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("No se pudo iniciar Linux")
                        .setMessage(SessionService.log.toString().takeLast(1500))
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }
    }

    private fun launchApp(d: Distro, c: DistroConfig, bin: String) {
        SessionService.runApp(applicationContext, d, c.user, bin)
        startActivity(Intent(this, DesktopActivity::class.java).putExtra("id", d.id))
    }

    private fun openTermux() {
        val i = packageManager.getLaunchIntentForPackage("com.termux")
        if (i != null) {
            startActivity(i)
        } else {
            Toast.makeText(
                this, "Termux no está instalado. Descárgalo desde F-Droid.", Toast.LENGTH_LONG
            ).show()
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://f-droid.org/packages/com.termux/"))
            )
        }
    }
}
