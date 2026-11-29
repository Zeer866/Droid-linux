package com.droidlinux

import android.system.Os
import java.io.File

data class LinuxApp(
    val id: String,
    val name: String,
    val emoji: String,
    val color: String,
    val bins: List<String>,
    val dock: Boolean = false
)

object LinuxApps {
    val all = listOf(
        LinuxApp(
            "terminal", "Terminal", "⌨️", "#37474F",
            listOf("lxterminal", "xfce4-terminal", "qterminal", "mate-terminal"), true
        ),
        LinuxApp(
            "browser", "Firefox", "🌐", "#1565C0",
            listOf("firefox", "chromium"), true
        ),
        LinuxApp(
            "code", "Código", "📝", "#2E7D32",
            listOf("geany", "mousepad"), true
        ),
        LinuxApp(
            "files", "Archivos", "📁", "#F9A825",
            listOf("pcmanfm", "thunar", "pcmanfm-qt", "caja"), true
        ),
        LinuxApp("office", "Office", "📄", "#00897B", listOf("soffice")),
        LinuxApp("gimp", "GIMP", "🎨", "#EF6C00", listOf("gimp")),
        LinuxApp("vlc", "VLC", "🎬", "#D84315", listOf("vlc")),
        LinuxApp("telegram", "Telegram", "✈️", "#0288D1", listOf("telegram-desktop")),
        LinuxApp("tux", "SuperTuxKart", "🎮", "#6A1B9A", listOf("supertuxkart"))
    )

    private fun exists(f: File): Boolean = try {
        Os.lstat(f.path)
        true
    } catch (_: Exception) {
        false
    }

    /** Devuelve el primer ejecutable instalado de la app, o null. */
    fun findBin(rootfs: File, app: LinuxApp): String? =
        app.bins.firstOrNull { exists(File(rootfs, "usr/bin/$it")) }
}
