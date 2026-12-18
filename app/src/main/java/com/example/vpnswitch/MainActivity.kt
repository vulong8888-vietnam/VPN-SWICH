package com.example.vpnswitch

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.vpnswitch.data.LinkParser
import com.example.vpnswitch.data.ServerConfig
import com.example.vpnswitch.data.ServerRepository
import com.example.vpnswitch.vpn.TunnelService
import com.example.vpnswitch.vpn.VpnState
import com.example.vpnswitch.vpn.VpnStatus

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { VpnScreen() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VpnScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { ServerRepository.get(context) }
    val servers by repo.servers.collectAsState()
    val selectedId by repo.selectedId.collectAsState()
    val status by VpnState.status.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // Hộp thoại xin quyền VPN của hệ thống; cho phép xong mới khởi động service.
    val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) TunnelService.start(context, repo.selectedId.value)
    }

    fun connect() {
        val intent = VpnService.prepare(context)
        if (intent != null) vpnPermission.launch(intent) else TunnelService.start(context, selectedId)
    }

    LaunchedEffect(status) {
        (status as? VpnStatus.Error)?.let { snackbar.showSnackbar(it.message) }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("VPN Switch") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(status, servers.firstOrNull { it.id == selectedId })

            val busy = status is VpnStatus.Connecting
            val connected = status is VpnStatus.Connected
            Button(
                onClick = { if (connected) TunnelService.stop(context) else connect() },
                enabled = !busy && (connected || selectedId != null),
                modifier = Modifier.fillMaxWidth(),
                colors = if (connected) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                else ButtonDefaults.buttonColors(),
            ) { Text(if (connected) "Ngắt kết nối" else "Kết nối") }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Server", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Button(onClick = {
                    val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val text = clip.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    val parsed = LinkParser.parseMany(text)
                    repo.add(parsed)
                    // Báo kết quả ngay ở dưới
                }) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null)
                    Text("  Dán link")
                }
            }

            if (servers.isEmpty()) {
                Text(
                    "Chưa có server. Sao chép link ss://, vmess://, vless:// hoặc trojan:// rồi bấm \"Dán link\".",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(servers, key = { it.id }) { s ->
                    ServerRow(
                        s, selected = s.id == selectedId,
                        onSelect = {
                            repo.select(s.id)
                            // Đang kết nối thì đổi server ngay.
                            if (status is VpnStatus.Connected) TunnelService.start(context, s.id)
                        },
                        onDelete = { repo.remove(s.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusCard(status: VpnStatus, server: ServerConfig?) {
    val text = when (status) {
        is VpnStatus.Disconnected -> "Chưa kết nối"
        is VpnStatus.Connecting -> "Đang kết nối…"
        is VpnStatus.Connected -> "Đã kết nối" + (server?.let { " · ${it.name}" } ?: "")
        is VpnStatus.Error -> "Lỗi: ${status.message}"
    }
    Card(Modifier.fillMaxWidth()) {
        Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ServerRow(s: ServerConfig, selected: Boolean, onSelect: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onSelect)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onSelect)
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${s.protocol.name.lowercase()} · ${s.host}:${s.port}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Xóa") }
        }
    }
}
