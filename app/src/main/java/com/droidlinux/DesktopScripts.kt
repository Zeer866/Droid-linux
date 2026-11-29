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

    /** Aplicaciones: Firefox y editor de texto. */
    fun apps(id: String): String = when (id) {
        "alpine" -> "apk update && apk add firefox mousepad"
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

    /** Arranca Xvnc (w x h) y un XFCE ligero: ventanas + panel + fondo. */
    fun start(w: Int, h: Int): String = """
export DISPLAY=:1
export HOME=/root
export XDG_RUNTIME_DIR=/tmp/runtime-root
export LIBGL_ALWAYS_SOFTWARE=1
export MOZ_FAKE_NO_SANDBOX=1
export MOZ_DISABLE_CONTENT_SANDBOX=1
export GDK_BACKEND=x11
export NO_AT_BRIDGE=1
rm -rf /tmp/.X1-lock /tmp/.X11-unix
mkdir -p /tmp/.X11-unix /tmp/runtime-root /root/.vnc /var/lib/dbus
chmod 700 /tmp/runtime-root
[ -f /var/lib/dbus/machine-id ] || dbus-uuidgen > /var/lib/dbus/machine-id
mkdir -p /root/.config/xfce4/xfconf/xfce-perchannel-xml
cat > /root/.config/xfce4/xfconf/xfce-perchannel-xml/xfwm4.xml <<'EOF'
<?xml version="1.0" encoding="UTF-8"?>
<channel name="xfwm4" version="1.0">
  <property name="general" type="empty">
    <property name="use_compositing" type="bool" value="false"/>
  </property>
</channel>
EOF
Xvnc :1 -geometry ${w}x${h} -depth 16 -SecurityTypes None -rfbport 5901 -localhost -AlwaysShared -FrameRate 30 &
sleep 2
exec dbus-launch --exit-with-session sh -c 'xfsettingsd & xfwm4 --compositor=off & xfdesktop & xfce4-panel --disable-wm-check & wait'
"""
}
