package com.example.vpnswitch.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.vpnswitch.MainActivity
import com.example.vpnswitch.data.ServerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class TunnelService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tun: ParcelFileDescriptor? = null
    private var core: CoreRunner? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { shutdown(); return START_NOT_STICKY }
            else -> connect(intent?.getStringExtra(EXTRA_SERVER_ID))
        }
        return START_STICKY
    }

    private fun connect(serverId: String?) {
        val repo = ServerRepository.get(this)
        val server = repo.servers.value.firstOrNull { it.id == serverId } ?: repo.selected()
        if (server == null) {
            VpnState.set(VpnStatus.Error("Chưa chọn server"))
            stopSelf()
            return
        }

        startForeground(NOTIF_ID, buildNotification("Đang kết nối ${server.name}…"))
        VpnState.set(VpnStatus.Connecting)

        scope.launch {
            // Khi đổi server: dọn kết nối cũ trước.
            teardown()
            try {
                val builder = Builder()
                    .setSession(server.name)
                    .setMtu(1500)
                    .addAddress("10.10.14.1", 30)
                    .addRoute("0.0.0.0", 0)
                    .addDnsServer("1.1.1.1")
                    .addDnsServer("8.8.8.8")
                    // Không cho chính app này đi qua tunnel để tránh vòng lặp tới server.
                    .addDisallowedApplication(packageName)

                val fd = builder.establish() ?: error("Không tạo được giao diện VPN (quyền bị từ chối?)")
                tun = fd

                val runner = CoreProvider.create(this@TunnelService)
                core = runner
                runner.start(server, fd) { socketFd -> protect(socketFd) }

                VpnState.set(VpnStatus.Connected(server.id))
                notify("Đã kết nối: ${server.name}")
            } catch (e: Exception) {
                teardown()
                VpnState.set(VpnStatus.Error(e.message ?: "Lỗi không xác định"))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun teardown() {
        runCatching { core?.stop() }
        core = null
        runCatching { tun?.close() }
        tun = null
    }

    private fun shutdown() {
        teardown()
        VpnState.set(VpnStatus.Disconnected)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        // Người dùng tắt VPN từ hệ thống hoặc app VPN khác chiếm quyền.
        shutdown()
    }

    override fun onDestroy() {
        teardown()
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "VPN", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = android.app.PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("VPN Switch")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun notify(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    companion object {
        const val ACTION_STOP = "com.example.vpnswitch.STOP"
        const val EXTRA_SERVER_ID = "server_id"
        private const val CHANNEL_ID = "vpn"
        private const val NOTIF_ID = 1

        fun start(context: Context, serverId: String?) {
            val i = Intent(context, TunnelService::class.java).putExtra(EXTRA_SERVER_ID, serverId)
            context.startForegroundService(i)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TunnelService::class.java).setAction(ACTION_STOP))
        }
    }
}
