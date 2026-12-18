package com.example.vpnswitch.vpn

import android.os.ParcelFileDescriptor
import com.example.vpnswitch.data.ServerConfig

/**
 * Điểm cắm cho "core" xử lý gói tin thật (sing-box, Xray, v2ray-core + tun2socks...).
 * VpnService chỉ tạo giao diện TUN; core mới là phần mã hóa và chuyển tiếp traffic tới server.
 */
interface CoreRunner {
    /** Bắt đầu chuyển tiếp traffic của [tun] tới [server]. Ném exception nếu thất bại. */
    fun start(server: ServerConfig, tun: ParcelFileDescriptor, protect: (Int) -> Boolean)

    fun stop()
}

/**
 * Bản mặc định: CHƯA có core nào được gắn, nên báo lỗi rõ ràng thay vì giả vờ đã kết nối
 * (nếu không, TUN sẽ chặn hết mạng mà không có đường ra).
 * Thay bằng bản cài đặt thật, xem README.md.
 */
class NoCoreRunner : CoreRunner {
    override fun start(server: ServerConfig, tun: ParcelFileDescriptor, protect: (Int) -> Boolean) {
        error("Chưa gắn core VPN (sing-box/Xray). Xem README.md, mục \"Gắn core\".")
    }

    override fun stop() = Unit
}

object CoreProvider {
    /**
     * Dùng SingBoxRunner nếu app/libs/libbox.aar có mặt lúc build (khi đó lớp này mới được biên dịch);
     * nếu không thì rơi về NoCoreRunner. Dùng reflection để project vẫn build được khi chưa có AAR.
     */
    fun create(context: android.content.Context): CoreRunner = try {
        Class.forName("com.example.vpnswitch.vpn.SingBoxRunner")
            .getConstructor(android.content.Context::class.java)
            .newInstance(context.applicationContext) as CoreRunner
    } catch (e: ClassNotFoundException) {
        NoCoreRunner()
    }
}
