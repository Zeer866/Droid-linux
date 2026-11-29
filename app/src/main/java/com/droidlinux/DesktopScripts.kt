package com.droidlinux

object DesktopScripts {

    /** Escritorio elegido + VNC + sudo. `distro` es la familia: "alpine" o "ubuntu". */
    fun install(distro: String, de: DesktopEnv): String {
        if (distro == "alpine") {
            val pk = when (de.id) {
                "lxqt" -> "lxqt-desktop openbox"
                "mate" -> "mate-desktop-environment"
                "lite" -> "openbox xfce4-panel pcmanfm lxterminal"
                else -> "xfce4 xfce4-terminal"
            }
            return "apk update && apk add $pk tigervnc dbus dbus-x11 xkbcomp " +
                "ttf-dejavu adwaita-icon-theme sudo"
        }
        val pk = when (de.id) {
            "lxqt" -> "lxqt-core openbox qterminal"
            "mate" -> "mate-desktop-environment-core mate-terminal"
            "lite" -> "openbox xfce4-panel pcmanfm lxterminal"
            else -> "xfce4 xfce4-terminal"
        }
        return "export DEBIAN_FRONTEND=noninteractive; apt-get update && " +
            "apt-get install -y -o APT::Sandbox::User=root $pk " +
            "tigervnc-standalone-server dbus-x11 x11-xkb-utils xkb-data " +
            "fonts-dejavu-core sudo"
    }

    /** Crea el usuario. Usa las variables de entorno DL_USER y DL_PASS. */
    fun createUser(distro: String): String {
        val add = if (distro == "alpine")
            "adduser -D -s /bin/sh \"\$DL_USER\""
        else
            "useradd -m -s /bin/bash \"\$DL_USER\""
        return add +
            " && echo \"\$DL_USER:\$DL_PASS\" | chpasswd" +
            " && mkdir -p /etc/sudoers.d" +
            " && echo \"\$DL_USER ALL=(ALL:ALL) ALL\" > /etc/sudoers.d/droid" +
            " && chmod 440 /etc/sudoers.d/droid"
    }

    /**
     * Aplicaciones iniciales. Con preset=true (DroidLinux) instala Firefox,
     * Geany (editor de código) y nano.
     */
    fun apps(id: String, preset: Boolean = false): String = when (id) {
        "alpine" ->
            if (preset) "apk update && apk add firefox geany nano"
            else "apk update && apk add firefox mousepad"
        else ->
            "export DEBIAN_FRONTEND=noninteractive; " +
            "apt-get update && apt-get install -y -o APT::Sandbox::User=root " +
            "wget gnupg ca-certificates mousepad && " +
            "install -d -m 0755 /etc/apt/keyrings && " +
            "wget -q https://packages.mozilla.org/apt/repo-signing-key.gpg " +
            "-O /etc/apt/keyrings/packages.mozilla.org.asc && " +
            "echo 'deb [signed-by=/etc/apt/keyrings/packages.mozilla.org.asc] " +
            "https://packages.mozilla.org/apt mozilla main' " +
            "> /etc/apt/sources.list.d/mozilla.list && " +
            "printf 'Package: *\\nPin: origin packages.mozilla.org\\nPin-Priority: 1000\\n' " +
            "> /etc/apt/preferences.d/mozilla && " +
            "apt-get update && apt-get install -y -o APT::Sandbox::User=root firefox"
    }

    /** Prepara como root y lanza la sesión (Xvnc + escritorio) como el usuario. */
    fun start(w: Int, h: Int, de: DesktopEnv, user: String): String {
        val session = """
export DISPLAY=:1
export XDG_RUNTIME_DIR=/tmp/runtime-$user
export LIBGL_ALWAYS_SOFTWARE=1
export MOZ_FAKE_NO_SANDBOX=1
export MOZ_DISABLE_CONTENT_SANDBOX=1
export GDK_BACKEND=x11
export NO_AT_BRIDGE=1
mkdir -p /tmp/runtime-$user
chmod 700 /tmp/runtime-$user
Xvnc :1 -geometry ${w}x${h} -depth 16 -SecurityTypes None -rfbport 5901 -localhost -AlwaysShared -FrameRate 30 &
sleep 2
${de.session}
"""
        return """
rm -rf /tmp/.X1-lock /tmp/.X11-unix /tmp/dl-session.sh
mkdir -p /tmp/.X11-unix /var/lib/dbus
chmod 1777 /tmp/.X11-unix
[ -f /var/lib/dbus/machine-id ] || dbus-uuidgen > /var/lib/dbus/machine-id
cat > /tmp/dl-session.sh <<'DLEOF'
$session
DLEOF
chmod 755 /tmp/dl-session.sh
exec su -l $user -c 'sh /tmp/dl-session.sh'
"""
    }
}
