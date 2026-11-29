package com.droidlinux

object DesktopScripts {
    fun install(id: String): String = when (id) {
        "alpine" ->
            "apk update && apk add xfce4 xfce4-terminal tigervnc dbus-x11 " +
            "xkbcomp ttf-dejavu adwaita-icon-theme"
        else ->
            "export DEBIAN_FRONTEND=noninteractive; apt-get update && " +
            "apt-get install -y -o APT::Sandbox::User=root xfce4 xfce4-terminal " +
            "tigervnc-standalone-server dbus-x11 x11-xkb-utils xkb-data fonts-dejavu-core"
    }

    const val START = """
export DISPLAY=:1
export HOME=/root
rm -rf /tmp/.X1-lock /tmp/.X11-unix
mkdir -p /tmp/.X11-unix /root/.vnc /var/lib/dbus
[ -f /var/lib/dbus/machine-id ] || dbus-uuidgen > /var/lib/dbus/machine-id
Xvnc :1 -geometry 1280x720 -depth 24 -SecurityTypes None -rfbport 5901 -localhost -AlwaysShared &
sleep 3
exec dbus-launch --exit-with-session startxfce4
"""
}
