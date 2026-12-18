package com.example.vpnswitch.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface VpnStatus {
    data object Disconnected : VpnStatus
    data object Connecting : VpnStatus
    data class Connected(val serverId: String) : VpnStatus
    data class Error(val message: String) : VpnStatus
}

/** Trạng thái dùng chung giữa Service và UI. */
object VpnState {
    private val _status = MutableStateFlow<VpnStatus>(VpnStatus.Disconnected)
    val status: StateFlow<VpnStatus> = _status.asStateFlow()

    fun set(status: VpnStatus) { _status.value = status }
}
