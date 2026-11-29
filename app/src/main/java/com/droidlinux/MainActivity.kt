package com.droidlinux

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var mgr: LinuxManager
    private lateinit var list: ListView
    private lateinit var compatBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mgr = LinuxManager(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 96, 32, 32)
        }
        root.addView(TextView(this).apply { text = "DroidLinux"; textSize = 26f })
        root.addView(TextView(this).apply { text = "Toca una distro para instalar o abrir" })
        root.addView(Button(this).apply {
            text = "Tienda de programas"
            setOnClickListener { startActivity(Intent(this@MainActivity, AppsActivity::class.java)) }
        })
        root.addView(Button(this).apply {
            text = "Abrir Termux"
            setOnClickListener { openTermux() }
        })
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

    private fun updateCompat() {
        val on = getSharedPreferences("droid", MODE_PRIVATE).getBoolean("compat", false)
        compatBtn.text = "Modo compatible (más lento): " + if (on) "ON" else "OFF"
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val items = Catalog.all.map {
            val mark = when {
                mgr.config(it) != null -> "✓ "
                mgr.isInstalled(it) -> "⚠ "
                else -> "⬇ "
            }
            mark + it.name
        }
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, items)
    }

    private fun openSetup(d: Distro) {
        startActivity(Intent(this, SetupActivity::class.java).putExtra("id", d.id))
    }

    private fun onDistro(d: Distro) {
        if (!mgr.isInstalled(d)) {
            openSetup(d)
            return
        }
        val cfg = mgr.config(d)
        if (cfg != null) {
            AlertDialog.Builder(this)
                .setTitle("${d.name} · ${cfg.user}")
                .setItems(
                    arrayOf("Terminal", "Escritorio", "Tienda de programas", "Reinstalar (borra todo)")
                ) { _, which ->
                    when (which) {
                        0 -> startActivity(
                            Intent(this, TerminalActivity::class.java).putExtra("id", d.id)
                        )
                        1 -> startActivity(
                            Intent(this, DesktopActivity::class.java).putExtra("id", d.id)
                        )
                        2 -> startActivity(
                            Intent(this, AppsActivity::class.java).putExtra("id", d.id)
                        )
                        else -> openSetup(d)
                    }
                }
                .show()
        } else {
            AlertDialog.Builder(this)
                .setTitle("${d.name} (sin configurar)")
                .setItems(arrayOf("Terminal (root)", "Configurar con el asistente (reinstala)")) { _, which ->
                    if (which == 0) startActivity(
                        Intent(this, TerminalActivity::class.java).putExtra("id", d.id)
                    ) else openSetup(d)
                }
                .show()
        }
    }
}
