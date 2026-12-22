package com.sakana.timetable.server

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.sakana.timetable.data.repository.TimetableRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ServerRuntimeState(
    val isRunning: Boolean = false,
    val port: Int = 8765,
    val addresses: List<DetectedAddress> = emptyList(),
    val activeSseClients: Int = 0,
    val totalRequests: Int = 0,
    val lastClientName: String? = null,
    val errorMessage: String? = null,
) {
    val primaryUrl: String
        get() {
            val best = addresses.firstOrNull { it.ip != "127.0.0.1" }
                ?: addresses.firstOrNull()
                ?: DetectedAddress("本机", "127.0.0.1", 99)
            return best.baseUrl(port)
        }
}

class AiServerManager(
    private val context: Context,
    private val repo: TimetableRepository,
) {
    private val _state = MutableStateFlow(
        ServerRuntimeState(
            isRunning = false,
            port = 8765,
            addresses = NetworkUtils.detectLocalAddresses(),
        )
    )
    val state: StateFlow<ServerRuntimeState> = _state.asStateFlow()

    @Volatile
    private var server: EmbeddedHttpServer? = null

    fun refreshAddresses() {
        _state.update { it.copy(addresses = NetworkUtils.detectLocalAddresses()) }
    }

    fun requestStart(port: Int) {
        val intent = Intent(context, AiServerForegroundService::class.java).apply {
            action = AiServerForegroundService.ACTION_START
            putExtra(AiServerForegroundService.EXTRA_PORT, port)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun requestStop() {
        val intent = Intent(context, AiServerForegroundService::class.java).apply {
            action = AiServerForegroundService.ACTION_STOP
        }
        context.startService(intent)
        stopInternal()
    }

    @Synchronized
    internal fun startInternal(port: Int): Boolean {
        stopInternal()
        val addrs = NetworkUtils.detectLocalAddresses()
        return try {
            val instance = EmbeddedHttpServer(
                port = port,
                repo = repo,
                onStatsChanged = { sseCount, totalReq, lastClient ->
                    _state.update {
                        it.copy(
                            activeSseClients = sseCount,
                            totalRequests = totalReq,
                            lastClientName = lastClient ?: it.lastClientName,
                        )
                    }
                }
            )
            instance.start()
            server = instance
            _state.value = ServerRuntimeState(
                isRunning = true,
                port = port,
                addresses = addrs,
                activeSseClients = 0,
                totalRequests = 0,
                lastClientName = null,
                errorMessage = null,
            )
            true
        } catch (e: Exception) {
            _state.value = ServerRuntimeState(
                isRunning = false,
                port = port,
                addresses = addrs,
                errorMessage = "启动失败（端口 $port 可能被占用）：${e.message}",
            )
            false
        }
    }

    @Synchronized
    internal fun stopInternal() {
        server?.stop()
        server = null
        _state.update {
            it.copy(
                isRunning = false,
                activeSseClients = 0,
                addresses = NetworkUtils.detectLocalAddresses(),
            )
        }
    }
}
