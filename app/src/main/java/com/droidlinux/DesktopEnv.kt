package com.droidlinux

data class DesktopEnv(
    val id: String,
    val name: String,
    val approx: String,
    val desc: String,
    val recommended: Boolean,
    val session: String
)

object DesktopCatalog {
    private val xfceSession = """
mkdir -p ~/.config/xfce4/xfconf/xfce-perchannel-xml
printf '%s\n' '<?xml version="1.0" encoding="UTF-8"?>' '<channel name="xfwm4" version="1.0">' '<property name="general" type="empty">' '<property name="use_compositing" type="bool" value="false"/>' '</property>' '</channel>' > ~/.config/xfce4/xfconf/xfce-perchannel-xml/xfwm4.xml
exec dbus-launch --exit-with-session sh -c 'xfsettingsd & xfwm4 --compositor=off & xfdesktop & xfce4-panel --disable-wm-check & wait'
"""

    // Droid Lite: solo Openbox con las ventanas maximizadas. Sin panel ni escritorio:
    // la pantalla de inicio la pone la app (HomeActivity).
    private val liteSession = """
mkdir -p ~/.config/openbox
printf '%s\n' '<?xml version="1.0" encoding="UTF-8"?>' '<openbox_config xmlns="http://openbox.org/3.4/rc">' '<applications>' '<application class="*">' '<maximized>yes</maximized>' '</application>' '</applications>' '</openbox_config>' > ~/.config/openbox/rc.xml
exec dbus-launch --exit-with-session openbox
"""

    val all = listOf(
        DesktopEnv(
            "xfce", "XFCE", "≈ 0.7 GB",
            "Ligero, rápido y con pocos recursos. Lo mejor para teléfonos.",
            true, xfceSession
        ),
        DesktopEnv(
            "lxqt", "LXQt", "≈ 0.8 GB",
            "Escritorio ligero basado en Qt, fusión de LXDE y Razor-qt.",
            false, "exec dbus-launch --exit-with-session startlxqt"
        ),
        DesktopEnv(
            "mate", "MATE", "≈ 1.1 GB",
            "Clásico y sencillo, continuación de GNOME 2.",
            false, "exec dbus-launch --exit-with-session mate-session"
        ),
        DesktopEnv(
            "lite", "Droid Lite (Openbox)", "Más ligero · ≈ 0.3 GB",
            "Sin barra de escritorio: las apps se abren a pantalla completa " +
                "desde la pantalla de inicio de DroidLinux. Lo que menos gasta.",
            false, liteSession
        )
    )

    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: all[0]
}
