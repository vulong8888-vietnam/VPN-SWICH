package com.example.vpnswitch.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.os.ParcelFileDescriptor
import com.example.vpnswitch.data.ServerConfig
import io.nekohasu.libbox.BoxService
import io.nekohasu.libbox.ConnectionOwner
import io.nekohasu.libbox.InterfaceUpdateListener
import io.nekohasu.libbox.Libbox
import io.nekohasu.libbox.LocalDNSTransport
import io.nekohasu.libbox.NetworkInterfaceIterator
import io.nekohasu.libbox.Notification
import io.nekohasu.libbox.PlatformInterface
import io.nekohasu.libbox.SetupOptions
import io.nekohasu.libbox.StringIterator
import io.nekohasu.libbox.TunOptions
import io.nekohasu.libbox.WIFIState
import java.net.NetworkInterface

/**
 * Chạy sing-box qua libbox.aar.
 *
 * QUAN TRỌNG: file này chỉ được biên dịch khi có app/libs/libbox.aar (xem app/build.gradle.kts).
 * API của libbox thay đổi giữa các phiên bản (tên package, chữ ký PlatformInterface, SetupOptions).
 * Code dưới đây viết theo nhánh sing-box 1.12 và CHƯA được biên dịch thử với AAR thật.
 * Nếu Gradle báo lỗi "unresolved reference" hoặc "does not implement abstract member",
 * sửa import/chữ ký cho khớp bản libbox bạn dùng (xem README.md).
 */
class SingBoxRunner(private val context: Context) : CoreRunner {

    private var service: BoxService? = null

    override fun start(server: ServerConfig, tun: ParcelFileDescriptor, protect: (Int) -> Boolean) {
        SingBoxConfig.validate(server)?.let { error(it) }

        val base = context.filesDir.absolutePath
        val setup = SetupOptions()
        setup.basePath = base
        setup.workingPath = context.getExternalFilesDir(null)?.absolutePath ?: base
        setup.tempPath = context.cacheDir.absolutePath
        Libbox.setup(setup)

        val platform = Platform(context, tun, protect)
        val box = Libbox.newService(SingBoxConfig.build(server), platform)
        box.start()
        service = box
    }

    override fun stop() {
        runCatching { service?.close() }
        service = null
    }

    private class Platform(
        private val context: Context,
        private val tun: ParcelFileDescriptor,
        private val protect: (Int) -> Boolean,
    ) : PlatformInterface {

        // TUN đã được TunnelService tạo sẵn; giao fd cho sing-box và bỏ qua TunOptions.
        override fun openTun(options: TunOptions): Int = tun.detachFd()

        // Mọi socket đi ra server phải được protect để không bị đẩy ngược vào tunnel.
        override fun usePlatformAutoDetectInterfaceControl(): Boolean = true
        override fun autoDetectInterfaceControl(fd: Int) {
            if (!protect(fd)) throw IllegalStateException("protect() thất bại")
        }

        override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val net = cm.activeNetwork ?: return
            val name = cm.getLinkProperties(net)?.interfaceName ?: return
            val index = NetworkInterface.getByName(name)?.index ?: return
            listener.updateDefaultInterface(name, index, false, false)
        }

        override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) = Unit

        override fun useProcFS(): Boolean = false
        override fun findConnectionOwner(
            ipProtocol: Int, sourceAddress: String, sourcePort: Int,
            destinationAddress: String, destinationPort: Int,
        ): ConnectionOwner = throw UnsupportedOperationException("không hỗ trợ route theo app")

        override fun getInterfaces(): NetworkInterfaceIterator =
            throw UnsupportedOperationException("chưa triển khai")

        override fun localDNSTransport(): LocalDNSTransport? = null
        override fun systemCertificates(): StringIterator? = null
        override fun underNetworkExtension(): Boolean = false
        override fun includeAllNetworks(): Boolean = false
        override fun readWIFIState(): WIFIState? = null
        override fun clearDNSCache() = Unit
        override fun sendNotification(notification: Notification) = Unit
        override fun startNeighborMonitor(listener: io.nekohasu.libbox.NeighborUpdateListener) = Unit
        override fun closeNeighborMonitor(listener: io.nekohasu.libbox.NeighborUpdateListener) = Unit
        override fun registerMyInterface(name: String) = Unit
    }
}
