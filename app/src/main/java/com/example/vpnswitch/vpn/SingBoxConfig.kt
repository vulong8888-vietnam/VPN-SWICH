package com.example.vpnswitch.vpn

import com.example.vpnswitch.data.Protocol
import com.example.vpnswitch.data.ServerConfig
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sinh cấu hình sing-box (JSON) từ ServerConfig.
 * Viết theo định dạng sing-box 1.12 (DNS server dạng "type"/"server", route rule dùng "action").
 * Nếu dùng bản libbox cũ hơn 1.12, cần chỉnh phần "dns" và "route" theo tài liệu của bản đó.
 */
object SingBoxConfig {

    fun build(s: ServerConfig): String {
        val root = JSONObject()

        root.put("log", JSONObject().put("level", "warn"))

        // DNS đi qua proxy để không lộ truy vấn ra ngoài tunnel.
        root.put(
            "dns", JSONObject()
                .put(
                    "servers", JSONArray()
                        .put(JSONObject().put("type", "https").put("tag", "remote").put("server", "1.1.1.1").put("detour", "proxy"))
                        .put(JSONObject().put("type", "udp").put("tag", "local").put("server", "223.5.5.5"))
                )
                .put("final", "remote")
        )

        root.put(
            "inbounds", JSONArray().put(
                JSONObject()
                    .put("type", "tun")
                    .put("tag", "tun-in")
                    .put("address", JSONArray().put("172.19.0.1/30"))
                    .put("mtu", 1500)
                    .put("auto_route", true)
                    .put("stack", "mixed")
            )
        )

        root.put(
            "outbounds", JSONArray()
                .put(proxyOutbound(s))
                .put(JSONObject().put("type", "direct").put("tag", "direct"))
        )

        root.put(
            "route", JSONObject()
                .put(
                    "rules", JSONArray()
                        .put(JSONObject().put("action", "sniff"))
                        .put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))
                        .put(
                            JSONObject()
                                .put("ip_is_private", true)
                                .put("action", "route").put("outbound", "direct")
                        )
                )
                .put("final", "proxy")
                .put("auto_detect_interface", true)
                .put("default_domain_resolver", "local")
        )

        return root.toString(2)
    }

    private fun proxyOutbound(s: ServerConfig): JSONObject {
        val o = JSONObject()
            .put("tag", "proxy")
            .put("server", s.host)
            .put("server_port", s.port)

        when (s.protocol) {
            Protocol.SHADOWSOCKS -> o.put("type", "shadowsocks")
                .put("method", s.method)
                .put("password", s.password)

            Protocol.VMESS -> o.put("type", "vmess")
                .put("uuid", s.uuid)
                .put("security", s.security.ifEmpty { "auto" })
                .put("alter_id", s.alterId)

            Protocol.VLESS -> {
                o.put("type", "vless").put("uuid", s.uuid)
                if (s.flow.isNotEmpty()) o.put("flow", s.flow)
            }

            Protocol.TROJAN -> o.put("type", "trojan").put("password", s.password)
        }

        // Shadowsocks không dùng TLS/transport kiểu này.
        if (s.protocol != Protocol.SHADOWSOCKS) {
            tlsBlock(s)?.let { o.put("tls", it) }
            transportBlock(s)?.let { o.put("transport", it) }
        }
        return o
    }

    private fun tlsBlock(s: ServerConfig): JSONObject? {
        if (!s.tls && !s.reality) return null
        val tls = JSONObject().put("enabled", true)
        val serverName = s.sni.ifEmpty { s.hostHeader }.ifEmpty { s.host }
        tls.put("server_name", serverName)
        // Reality bắt buộc có uTLS để giả dạng trình duyệt thật.
        if (s.reality || s.fingerprint.isNotEmpty()) {
            tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", s.fingerprint.ifEmpty { "chrome" }))
        }
        if (s.reality) {
            tls.put(
                "reality", JSONObject()
                    .put("enabled", true)
                    .put("public_key", s.publicKey)
                    .put("short_id", s.shortId)
            )
        }
        return tls
    }

    private fun transportBlock(s: ServerConfig): JSONObject? = when (s.network) {
        "ws" -> JSONObject().put("type", "ws")
            .put("path", s.path.ifEmpty { "/" })
            .apply {
                if (s.hostHeader.isNotEmpty()) put("headers", JSONObject().put("Host", s.hostHeader))
            }

        "grpc" -> JSONObject().put("type", "grpc").put("service_name", s.path)
        else -> null // tcp thuần
    }

    /** Kiểm tra trước khi chạy; trả về thông báo lỗi tiếng Việt nếu cấu hình thiếu. */
    fun validate(s: ServerConfig): String? = when {
        s.host.isBlank() || s.port !in 1..65535 -> "Địa chỉ hoặc cổng server không hợp lệ"
        s.protocol == Protocol.SHADOWSOCKS && (s.method.isBlank() || s.password.isBlank()) ->
            "Shadowsocks thiếu method hoặc mật khẩu"
        (s.protocol == Protocol.VLESS || s.protocol == Protocol.VMESS) && s.uuid.isBlank() -> "Thiếu UUID"
        s.protocol == Protocol.TROJAN && s.password.isBlank() -> "Trojan thiếu mật khẩu"
        s.reality && s.publicKey.isBlank() -> "Reality thiếu public key (pbk)"
        s.reality && s.protocol != Protocol.VLESS -> "Reality chỉ dùng với VLESS"
        else -> null
    }
}
