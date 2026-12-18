package com.example.vpnswitch.data

import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import java.util.UUID

/** Phân tích các link chia sẻ phổ biến: ss://, vmess://, vless://, trojan://. */
object LinkParser {

    fun parse(input: String): ServerConfig? {
        val link = input.trim()
        return try {
            when {
                link.startsWith("ss://") -> parseShadowsocks(link)
                link.startsWith("vmess://") -> parseVmess(link)
                link.startsWith("vless://") -> parseVlessOrTrojan(link, Protocol.VLESS)
                link.startsWith("trojan://") -> parseVlessOrTrojan(link, Protocol.TROJAN)
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Một đoạn văn bản có thể chứa nhiều link, mỗi link một dòng. */
    fun parseMany(text: String): List<ServerConfig> =
        text.lineSequence().mapNotNull { parse(it) }.toList()

    private fun b64(s: String): String {
        val flags = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        return String(Base64.decode(s.trim(), flags), Charsets.UTF_8)
    }

    // ss://BASE64(method:password)@host:port#name  hoặc  ss://BASE64(method:password@host:port)#name
    private fun parseShadowsocks(link: String): ServerConfig {
        val noScheme = link.removePrefix("ss://")
        val name = Uri.decode(noScheme.substringAfter('#', "Shadowsocks"))
        val main = noScheme.substringBefore('#').substringBefore('?')

        val userInfo: String
        val hostPort: String
        if (main.contains('@')) {
            val before = main.substringBeforeLast('@')
            hostPort = main.substringAfterLast('@')
            userInfo = if (before.contains(':')) before else b64(before)
        } else {
            val decoded = b64(main)
            userInfo = decoded.substringBeforeLast('@')
            hostPort = decoded.substringAfterLast('@')
        }
        val method = userInfo.substringBefore(':')
        val password = userInfo.substringAfter(':')
        val host = hostPort.substringBeforeLast(':').trim('[', ']')
        val port = hostPort.substringAfterLast(':').toInt()
        return ServerConfig(
            id = UUID.randomUUID().toString(), name = name, protocol = Protocol.SHADOWSOCKS,
            host = host, port = port, method = method, password = password, rawLink = link,
        )
    }

    // vmess://BASE64(JSON)
    private fun parseVmess(link: String): ServerConfig {
        val json = JSONObject(b64(link.removePrefix("vmess://")))
        val net = json.optString("net", "tcp")
        return ServerConfig(
            id = UUID.randomUUID().toString(),
            name = json.optString("ps", "VMess"),
            protocol = Protocol.VMESS,
            host = json.getString("add"),
            port = json.get("port").toString().toInt(),
            uuid = json.getString("id"),
            alterId = json.optString("aid", "0").toIntOrNull() ?: 0,
            security = json.optString("scy", "auto").ifEmpty { "auto" },
            network = net,
            tls = json.optString("tls") == "tls",
            sni = json.optString("sni"),
            path = json.optString("path"),
            hostHeader = json.optString("host"),
            rawLink = link,
        )
    }

    // vless://uuid@host:port?type=ws&security=tls&sni=...&path=...#name  (trojan tương tự, password thay uuid)
    private fun parseVlessOrTrojan(link: String, protocol: Protocol): ServerConfig {
        val uri = Uri.parse(link)
        val user = uri.userInfo ?: error("thiếu thông tin người dùng")
        return ServerConfig(
            id = UUID.randomUUID().toString(),
            name = uri.fragment ?: protocol.name,
            protocol = protocol,
            host = uri.host ?: error("thiếu host"),
            port = uri.port.takeIf { it > 0 } ?: 443,
            uuid = if (protocol == Protocol.VLESS) user else "",
            password = if (protocol == Protocol.TROJAN) user else "",
            flow = uri.getQueryParameter("flow").orEmpty(),
            network = uri.getQueryParameter("type") ?: "tcp",
            tls = uri.getQueryParameter("security") in setOf("tls", "reality") || protocol == Protocol.TROJAN,
            sni = uri.getQueryParameter("sni").orEmpty(),
            reality = uri.getQueryParameter("security") == "reality",
            publicKey = uri.getQueryParameter("pbk").orEmpty(),
            shortId = uri.getQueryParameter("sid").orEmpty(),
            fingerprint = uri.getQueryParameter("fp")?.ifEmpty { null } ?: "chrome",
            path = uri.getQueryParameter("path").orEmpty(),
            hostHeader = uri.getQueryParameter("host").orEmpty(),
            rawLink = link,
        )
    }
}
