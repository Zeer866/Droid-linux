package com.droidlinux

import android.content.Context
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import kotlin.concurrent.thread

class VncBridge(
    private val ctx: Context,
    private val vncPort: Int = 5901,
    val port: Int = 6080
) {
    private var server: ServerSocket? = null

    fun start() {
        if (server != null) return
        val ss = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 50)
            }
        } catch (_: Exception) {
            return
        }
        server = ss
        thread(isDaemon = true) {
            while (true) {
                val s = try { ss.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) {
                    try { handle(s) } catch (_: Exception) { runCatching { s.close() } }
                }
            }
        }
    }

    fun stop() {
        runCatching { server?.close() }
        server = null
    }

    private fun readHeaders(i: InputStream): List<String>? {
        val sb = StringBuilder()
        while (true) {
            val c = i.read()
            if (c < 0) return null
            sb.append(c.toChar())
            if (sb.endsWith("\r\n\r\n")) break
            if (sb.length > 16384) return null
        }
        return sb.toString().split("\r\n").filter { it.isNotEmpty() }
    }

    private fun handle(s: Socket) {
        val i = s.getInputStream()
        val o = s.getOutputStream()
        val lines = readHeaders(i) ?: run { s.close(); return }
        val path = lines[0].split(" ").getOrNull(1)?.substringBefore("?") ?: "/"
        val h = lines.drop(1).mapNotNull {
            val k = it.indexOf(':')
            if (k > 0) it.substring(0, k).lowercase() to it.substring(k + 1).trim() else null
        }.toMap()
        if (h["upgrade"]?.lowercase() == "websocket") websocket(s, i, o, h) else serve(s, o, path)
    }

    private fun serve(s: Socket, o: OutputStream, path: String) {
        val p = if (path == "/") "/vnc.html" else path
        try {
            val bytes = ctx.assets.open("novnc$p").use { it.readBytes() }
            val type = when (p.substringAfterLast('.')) {
                "html" -> "text/html"
                "js" -> "text/javascript"
                "css" -> "text/css"
                "svg" -> "image/svg+xml"
                "png" -> "image/png"
                "json" -> "application/json"
                "ico" -> "image/x-icon"
                else -> "application/octet-stream"
            }
            o.write(
                ("HTTP/1.1 200 OK\r\nContent-Type: $type\r\n" +
                    "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray()
            )
            o.write(bytes)
        } catch (_: Exception) {
            o.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        }
        o.flush()
        s.close()
    }

    private fun websocket(s: Socket, i: InputStream, o: OutputStream, h: Map<String, String>) {
        val key = h["sec-websocket-key"] ?: run { s.close(); return }
        val accept = Base64.encodeToString(
            MessageDigest.getInstance("SHA-1")
                .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()),
            Base64.NO_WRAP
        )
        val proto = if (h["sec-websocket-protocol"]?.contains("binary") == true)
            "Sec-WebSocket-Protocol: binary\r\n" else ""
        o.write(
            ("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\n" +
                "Connection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n$proto\r\n").toByteArray()
        )
        o.flush()

        val vnc = Socket("127.0.0.1", vncPort)

        thread(isDaemon = true) {
            try {
                val vi = vnc.getInputStream()
                val buf = ByteArray(65536)
                while (true) {
                    val n = vi.read(buf)
                    if (n < 0) break
                    synchronized(o) { writeFrame(o, buf, n, 2) }
                }
            } catch (_: Exception) {}
            runCatching { s.close() }
            runCatching { vnc.close() }
        }

        try {
            val vo = vnc.getOutputStream()
            loop@ while (true) {
                val b0 = i.read()
                if (b0 < 0) break
                val b1 = i.read()
                if (b1 < 0) break
                val op = b0 and 0x0f
                var len = (b1 and 0x7f).toLong()
                if (len == 126L) {
                    len = ((i.read() shl 8) or i.read()).toLong()
                } else if (len == 127L) {
                    len = 0
                    repeat(8) { len = (len shl 8) or i.read().toLong() }
                }
                val mask = ByteArray(4)
                val masked = (b1 and 0x80) != 0
                if (masked) readFully(i, mask)
                val data = ByteArray(len.toInt())
                readFully(i, data)
                if (masked) for (k in data.indices)
                    data[k] = (data[k].toInt() xor mask[k % 4].toInt()).toByte()
                when (op) {
                    0, 1, 2 -> { vo.write(data); vo.flush() }
                    9 -> synchronized(o) { writeFrame(o, data, data.size, 0xA) }
                    8 -> break@loop
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { s.close() }
            runCatching { vnc.close() }
        }
    }

    private fun readFully(i: InputStream, b: ByteArray) {
        var off = 0
        while (off < b.size) {
            val n = i.read(b, off, b.size - off)
            if (n < 0) throw EOFException()
            off += n
        }
    }

    private fun writeFrame(o: OutputStream, d: ByteArray, n: Int, op: Int) {
        val hdr = ByteArrayOutputStream()
        hdr.write(0x80 or op)
        when {
            n < 126 -> hdr.write(n)
            n < 65536 -> { hdr.write(126); hdr.write(n shr 8); hdr.write(n and 0xff) }
            else -> {
                hdr.write(127)
                for (sh in 56 downTo 0 step 8) hdr.write(((n.toLong() shr sh) and 0xff).toInt())
            }
        }
        o.write(hdr.toByteArray())
        o.write(d, 0, n)
        o.flush()
    }
}
