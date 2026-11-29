package com.droidlinux

data class Distro(
    val id: String,
    val name: String,
    val url: String,
    val shell: String,
    val base: String = id,        // familia de paquetes: "alpine" o "ubuntu"
    val preset: Boolean = false   // perfil con escritorio y apps fijos
)

object Catalog {
    val all = listOf(
        Distro(
            "droidlinux", "DroidLinux",
            "https://dl-cdn.alpinelinux.org/alpine/v3.20/releases/aarch64/alpine-minirootfs-3.20.3-aarch64.tar.gz",
            "/bin/sh", base = "alpine", preset = true
        ),
        Distro(
            "alpine", "Alpine Linux 3.20 (~4 MB)",
            "https://dl-cdn.alpinelinux.org/alpine/v3.20/releases/aarch64/alpine-minirootfs-3.20.3-aarch64.tar.gz",
            "/bin/sh"
        ),
        Distro(
            "ubuntu", "Ubuntu 24.04 base (~30 MB)",
            "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.1-base-arm64.tar.gz",
            "/bin/bash"
        )
    )
}
