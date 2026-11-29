package com.droidlinux

import android.system.Os
import java.io.File

data class AppItem(
    val id: String,
    val name: String,
    val category: String,
    val desc: String,
    val bin: String,
    val apk: String? = null,
    val apt: String? = null,
    val apkPre: String = "",
    val aptPre: String = "",
    val apkPost: String = "",
    val aptPost: String = "",
    val unavailable: String? = null
)

object AppStore {
    private val firefoxAptPre =
        "apt-get install -y -o APT::Sandbox::User=root wget gnupg ca-certificates && " +
        "install -d -m 0755 /etc/apt/keyrings && " +
        "wget -q https://packages.mozilla.org/apt/repo-signing-key.gpg " +
        "-O /etc/apt/keyrings/packages.mozilla.org.asc && " +
        "echo 'deb [signed-by=/etc/apt/keyrings/packages.mozilla.org.asc] " +
        "https://packages.mozilla.org/apt mozilla main' " +
        "> /etc/apt/sources.list.d/mozilla.list && " +
        "printf 'Package: *\\nPin: origin packages.mozilla.org\\nPin-Priority: 1000\\n' " +
        "> /etc/apt/preferences.d/mozilla && " +
        "apt-get update"

    private val chromiumConf =
        "mkdir -p /etc/chromium && " +
        "echo 'CHROMIUM_FLAGS=\"--no-sandbox --disable-gpu --disable-dev-shm-usage\"' " +
        "> /etc/chromium/chromium.conf"

    val all = listOf(
        AppItem(
            "firefox", "Firefox", "Internet", "Navegador web.", "firefox",
            apk = "firefox", apt = "firefox", aptPre = firefoxAptPre
        ),
        AppItem(
            "chromium", "Chromium", "Internet",
            "Navegador basado en Chrome (solo Alpine).", "chromium",
            apk = "chromium", apkPost = chromiumConf
        ),
        AppItem(
            "telegram", "Telegram Desktop", "Internet", "Mensajería.", "telegram-desktop",
            apk = "telegram-desktop", apt = "telegram-desktop"
        ),
        AppItem(
            "libreoffice", "LibreOffice", "Oficina",
            "Word, Excel y PowerPoint libres. Es grande y pesado.", "soffice",
            apk = "libreoffice", apt = "libreoffice"
        ),
        AppItem(
            "gimp", "GIMP", "Gráficos", "Editor de imágenes.", "gimp",
            apk = "gimp", apt = "gimp"
        ),
        AppItem(
            "vlc", "VLC", "Multimedia", "Reproductor de video y audio.", "vlc",
            apk = "vlc", apt = "vlc"
        ),
        AppItem(
            "geany", "Geany", "Desarrollo", "Editor de código ligero.", "geany",
            apk = "geany", apt = "geany"
        ),
        AppItem(
            "git", "Git", "Desarrollo", "Control de versiones.", "git",
            apk = "git", apt = "git"
        ),
        AppItem(
            "python", "Python 3 + pip", "Desarrollo", "Lenguaje Python.", "python3",
            apk = "python3 py3-pip", apt = "python3 python3-pip"
        ),
        AppItem(
            "node", "Node.js + npm", "Desarrollo", "JavaScript fuera del navegador.", "node",
            apk = "nodejs npm", apt = "nodejs npm"
        ),
        AppItem(
            "build", "Compiladores (gcc, make)", "Desarrollo", "Para compilar programas.", "gcc",
            apk = "build-base", apt = "build-essential"
        ),
        AppItem(
            "htop", "htop", "Herramientas", "Monitor de procesos y memoria.", "htop",
            apk = "htop", apt = "htop"
        ),
        AppItem(
            "nano", "nano", "Herramientas", "Editor de texto para terminal.", "nano",
            apk = "nano", apt = "nano"
        ),
        AppItem(
            "supertuxkart", "SuperTuxKart", "Juegos",
            "Juego de karts. Sin GPU irá lento.", "supertuxkart",
            apk = "supertuxkart", apt = "supertuxkart"
        ),
        AppItem(
            "steam", "Steam", "Juegos", "Tienda de juegos de Valve.", "steam",
            unavailable = "Steam solo existe para procesadores x86/x64. Tu teléfono es ARM, " +
                "así que no funciona directamente (haría falta emulación con box64, " +
                "que aún no está soportada aquí)."
        )
    )

    /** Motivo por el que no se puede instalar en esa distro, o null si se puede. */
    fun reason(app: AppItem, distro: String): String? {
        if (app.unavailable != null) return app.unavailable
        val has = if (distro == "alpine") app.apk != null else app.apt != null
        return if (has) null else "No disponible para esta distro"
    }

    fun script(app: AppItem, distro: String, remove: Boolean): String? {
        if (reason(app, distro) != null) return null
        return if (distro == "alpine") {
            val pk = app.apk!!
            if (remove) "apk del $pk"
            else listOf("apk update", app.apkPre, "apk add $pk", app.apkPost)
                .filter { it.isNotBlank() }.joinToString(" && ")
        } else {
            val pk = app.apt!!
            val env = "export DEBIAN_FRONTEND=noninteractive; "
            val opt = "-o APT::Sandbox::User=root"
            if (remove) env + "apt-get remove -y $opt $pk"
            else env + listOf(
                "apt-get update", app.aptPre, "apt-get install -y $opt $pk", app.aptPost
            ).filter { it.isNotBlank() }.joinToString(" && ")
        }
    }

    /** Instalar paquetes por nombre (validados). */
    fun customScript(distro: String, input: String): String? {
        val pkgs = input.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (pkgs.isEmpty() || pkgs.size > 10) return null
        val ok = Regex("^[a-zA-Z0-9][a-zA-Z0-9+._-]*\$")
        if (!pkgs.all { ok.matches(it) }) return null
        val list = pkgs.joinToString(" ")
        return if (distro == "alpine") "apk update && apk add $list"
        else "export DEBIAN_FRONTEND=noninteractive; apt-get update && " +
            "apt-get install -y -o APT::Sandbox::User=root $list"
    }

    fun isInstalled(rootfs: File, app: AppItem): Boolean = try {
        Os.lstat(File(rootfs, "usr/bin/${app.bin}").path)
        true
    } catch (_: Exception) {
        false
    }
}
