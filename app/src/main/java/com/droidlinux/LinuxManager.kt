package com.droidlinux

import android.content.Context
import android.system.Os
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.net.URL

data class DistroConfig(val de: String, val user: String)

class LinuxManager(private val ctx: Context) {
    private val root = File(ctx.filesDir, "distros")

    fun dir(d: Distro) = File(root, d.id)
    fun isInstalled(d: Distro) = File(dir(d), ".installed").exists()

    /** Configuración guardada al terminar el asistente (null = distro sin configurar). */
    fun config(d: Distro): DistroConfig? {
        val f = File(dir(d), ".droid_config")
        if (!f.exists()) return null
        val m = f.readLines().mapNotNull {
            val k = it.indexOf('=')
            if (k > 0) it.substring(0, k) to it.substring(k + 1) else null
        }.toMap()
        val user = m["user"] ?: return null
        return DistroConfig(m["de"] ?: "xfce", user)
    }

    fun writeConfig(d: Distro, c: DistroConfig) {
        File(dir(d), ".droid_config").writeText("de=${c.de}\nuser=${c.user}\n")
    }

    fun install(d: Distro, progress: (String) -> Unit) {
        val target = dir(d)
        target.deleteRecursively()
        target.mkdirs()

        val tmp = File(ctx.cacheDir, "${d.id}.tar.gz")
        progress("Descargando ${d.name}...")
        URL(d.url).openStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }

        progress("Extrayendo...")
        extract(tmp, target)
        tmp.delete()

        File(target, "etc").mkdirs()
        File(target, "etc/resolv.conf").apply {
            delete()
            writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
        }
        File(target, ".installed").writeText("ok")
        progress("Base instalada")
    }

    private fun extract(archive: File, target: File) {
        val input = TarArchiveInputStream(
            GzipCompressorInputStream(BufferedInputStream(archive.inputStream()))
        )
        input.use { tar ->
            while (true) {
                val e = tar.nextTarEntry ?: break
                if (e.name.contains("..")) continue
                val f = File(target, e.name)
                when {
                    e.isDirectory -> {
                        f.mkdirs()
                        Os.chmod(f.path, e.mode or 448)
                    }
                    e.isSymbolicLink -> {
                        f.parentFile?.mkdirs()
                        f.delete()
                        Os.symlink(e.linkName, f.path)
                    }
                    e.isLink -> {
                        f.parentFile?.mkdirs()
                        val src = File(target, e.linkName)
                        if (src.exists()) {
                            src.copyTo(f, overwrite = true)
                            Os.chmod(f.path, e.mode or 384)
                        }
                    }
                    e.isFile -> {
                        f.parentFile?.mkdirs()
                        f.outputStream().use { tar.copyTo(it) }
                        Os.chmod(f.path, e.mode or 384)
                    }
                }
            }
        }
    }

    /**
     * Inicia un shell dentro de proot.
     * - args: argumentos para el shell (por ejemplo "-c", script)
     * - env: variables extra dentro de la distro
     * - loginAs: si no es null, abre una sesión de ese usuario (su -l)
     */
    fun start(
        d: Distro,
        args: List<String> = emptyList(),
        env: Map<String, String> = emptyMap(),
        loginAs: String? = null
    ): Process {
        val lib = ctx.applicationInfo.nativeLibraryDir
        val libDir = File(ctx.filesDir, "lib").apply { mkdirs() }
        val tal = File(libDir, "libtalloc.so.2")
        if (!tal.exists()) Os.symlink("$lib/libtalloc.so", tal.path)
        val tmpDir = File(ctx.cacheDir, "proot-tmp").apply { mkdirs() }
        val shm = File(dir(d), "tmp").apply { mkdirs() }
        val compat = ctx.getSharedPreferences("droid", Context.MODE_PRIVATE)
            .getBoolean("compat", false)

        val extraEnv = env.map { "${it.key}=${it.value}" }
        val tail = if (loginAs != null)
            listOf(d.shell, "-c", "exec su -l $loginAs")
        else
            listOf(d.shell) + args

        val cmd = listOf(
            "$lib/libproot.so", "-0", "--link2symlink", "--kill-on-exit",
            "-r", dir(d).path,
            "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-b", "${shm.path}:/dev/shm",
            "-w", "/root",
            "/usr/bin/env", "-i",
            "HOME=/root", "TERM=xterm-256color", "LANG=C.UTF-8",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
        ) + extraEnv + tail

        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        pb.environment().apply {
            put("PROOT_LOADER", "$lib/libproot-loader.so")
            put("PROOT_TMP_DIR", tmpDir.path)
            if (compat) put("PROOT_NO_SECCOMP", "1")
            put("LD_LIBRARY_PATH", libDir.path + ":" + lib)
        }
        return pb.start()
    }
}
