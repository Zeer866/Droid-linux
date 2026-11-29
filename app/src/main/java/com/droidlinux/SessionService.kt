package com.droidlinux

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

/** Mantiene Linux (Xvnc + Openbox/escritorio) vivo en segundo plano. */
class SessionService : Service() {

    companion object {
        @Volatile var ready = false
        @Volatile var starting = false
        val log = StringBuffer()

        @Volatile private var proc: Process? = null
        @Volatile private var bridge: VncBridge? = null
        private val appProcs = java.util.Collections.synchronizedList(mutableListOf<Process>())

        fun start(ctx: Context, distroId: String, w: Int, h: Int) {
            val i = Intent(ctx, SessionService::class.java)
                .putExtra("id", distroId).putExtra("w", w).putExtra("h", h)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, SessionService::class.java))
        }

        /** Abre un programa de Linux dentro de la sesión como el usuario de la distro. */
        fun runApp(ctx: Context, d: Distro, user: String, cmd: String) {
            thread {
                try {
                    val script = "su -l $user -c 'export DISPLAY=:1 " +
                        "XDG_RUNTIME_DIR=/tmp/runtime-$user LIBGL_ALWAYS_SOFTWARE=1 " +
                        "MOZ_FAKE_NO_SANDBOX=1 MOZ_DISABLE_CONTENT_SANDBOX=1 " +
                        "GDK_BACKEND=x11 NO_AT_BRIDGE=1; " +
                        "exec dbus-launch --exit-with-session $cmd'"
                    val p = LinuxManager(ctx).start(d, listOf("-c", script))
                    appProcs.add(p)
                    drain(p)
                } catch (e: Exception) {
                    say("\nError al abrir $cmd: ${e.message}\n")
                }
            }
        }

        private fun say(s: String) {
            log.append(s)
            if (log.length > 20000) log.delete(0, 10000)
        }

        private fun drain(p: Process) {
            try {
                val r = p.inputStream.bufferedReader()
                val buf = CharArray(2048)
                while (true) {
                    val n = r.read(buf)
                    if (n < 0) break
                    say(String(buf, 0, n))
                }
            } catch (_: Exception) {
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        if (ready || starting) return START_NOT_STICKY

        val d = Catalog.all.firstOrNull { it.id == intent?.getStringExtra("id") }
        val w = intent?.getIntExtra("w", 1024) ?: 1024
        val h = intent?.getIntExtra("h", 576) ?: 576
        if (d == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        starting = true
        ready = false
        log.setLength(0)
        thread { launch(d, w, h) }
        return START_NOT_STICKY
    }

    private fun launch(d: Distro, w: Int, h: Int) {
        try {
            val mgr = LinuxManager(applicationContext)
            val cfg = mgr.config(d)
            if (cfg == null) {
                say("Distro sin configurar.\n")
                starting = false
                stopSelf()
                return
            }
            val br = VncBridge(applicationContext)
            br.start()
            bridge = br

            say("Iniciando ${cfg.de} (${cfg.user}) ${w}x$h...\n")
            val script = DesktopScripts.start(w, h, DesktopCatalog.byId(cfg.de), cfg.user)
            val p = mgr.start(d, listOf("-c", script))
            proc = p
            thread { drain(p) }

            var up = false
            for (i in 0 until 90) {
                if (portOpen(5901)) { up = true; break }
                if (!alive(p)) break
                Thread.sleep(1000)
            }
            if (up) {
                Thread.sleep(2500)
                ready = true
                say("\nLinux listo.\n")
            } else {
                say("\nLinux no arrancó (puerto 5901 cerrado).\n")
            }
        } catch (e: Exception) {
            say("\nError: ${e.message}\n")
        }
        starting = false
    }

    private fun alive(p: Process): Boolean = try {
        p.exitValue()
        false
    } catch (_: IllegalThreadStateException) {
        true
    }

    private fun portOpen(port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 500) }
        true
    } catch (_: Exception) {
        false
    }

    private fun startForegroundCompat() {
        val chId = "droidlinux"
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(chId, "DroidLinux", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val pi = PendingIntent.getActivity(this, 0, Intent(this, HomeActivity::class.java), 0)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, chId)
        else Notification.Builder(this)
        val n = b.setContentTitle("DroidLinux en ejecución")
            .setContentText("Toca para abrir")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentIntent(pi)
            .build()
        startForeground(1, n)
    }

    override fun onDestroy() {
        ready = false
        starting = false
        runCatching { proc?.destroy() }
        synchronized(appProcs) {
            appProcs.forEach { runCatching { it.destroy() } }
            appProcs.clear()
        }
        runCatching { bridge?.stop() }
        bridge = null
        proc = null
        super.onDestroy()
    }
}
