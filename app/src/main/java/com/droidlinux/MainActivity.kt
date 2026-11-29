package com.droidlinux

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var mgr: LinuxManager
    private lateinit var status: TextView
    private lateinit var list: ListView
    private lateinit var compatBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mgr = LinuxManager(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 96, 32, 32)
        }
        root.addView(TextView(this).apply { text = "Droid Linux"; textSize = 26f })
        status = TextView(this).apply { text = "Toca una distro para instalar o abrir" }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Usar como launcher principal"
            setOnClickListener { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        })
        compatBtn = Button(this).apply {
            setOnClickListener {
                val p = getSharedPreferences("droid", MODE_PRIVATE)
                p.edit().putBoolean("compat", !p.getBoolean("compat", false)).apply()
                updateCompat()
            }
        }
        root.addView(compatBtn)
        updateCompat()
        list = ListView(this)
        root.addView(list)
        setContentView(root)

        list.setOnItemClickListener { _, _, pos, _ -> onDistro(Catalog.all[pos]) }
    }

    private fun updateCompat() {
        val on = getSharedPreferences("droid", MODE_PRIVATE).getBoolean("compat", false)
        compatBtn.text = "Modo compatible (más lento): " + if (on) "ON" else "OFF"
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val items = Catalog.all.map { (if (mgr.isInstalled(it)) "✓ " else "⬇ ") + it.name }
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, items)
    }

    private fun onDistro(d: Distro) {
        if (mgr.isInstalled(d)) {
            AlertDialog.Builder(this)
                .setTitle(d.name)
                .setItems(arrayOf("Terminal", "Escritorio (XFCE)")) { _, which ->
                    val cls = if (which == 0) TerminalActivity::class.java
                    else DesktopActivity::class.java
                    startActivity(Intent(this, cls).putExtra("id", d.id))
                }
                .show()
            return
        }
        thread {
            try {
                mgr.install(d) { msg -> runOnUiThread { status.text = msg } }
                runOnUiThread { refresh() }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }
    }
}
