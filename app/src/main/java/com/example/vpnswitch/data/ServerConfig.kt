package com.example.vpnswitch.data

import kotlinx.serialization.Serializable

enum class Protocol { SHADOWSOCKS, VMESS, VLESS, TROJAN }

/** Một server VPN đã lưu. Các trường không dùng cho giao thức hiện tại để trống. */
@Serializable
data class ServerConfig(
    val id: String,
    val name: String,
    val protocol: Protocol,
    val host: String,
    val port: Int,
    // Shadowsocks
    val method: String = "",
    val password: String = "",
    // VMess / VLESS
    val uuid: String = "",
    val alterId: Int = 0,
    val security: String = "auto",
    val flow: String = "",
    // Transport
    val network: String = "tcp",
    val tls: Boolean = false,
    val sni: String = "",
    // Reality (chỉ dùng khi reality = true)
    val reality: Boolean = false,
    val publicKey: String = "",
    val shortId: String = "",
    val fingerprint: String = "chrome",
    val path: String = "",
    val hostHeader: String = "",
    val rawLink: String = "",
)
