package com.laolao.app.gateway

import com.laolao.app.Task
import com.laolao.app.TaskResult
import com.laolao.app.JsonHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * OpenClaw Gateway WebSocket client.
 * Connects to the Mac's OpenClaw Gateway and communicates via JSON-RPC 2.0.
 *
 * Gateway URL format: ws://<gateway-host>:<gateway-port>/ws
 * Default OpenClaw Gateway WebSocket path is typically /ws
 */
class GatewayClient(
    private val gatewayUrl: String = DEFAULT_GATEWAY_URL
) {
    companion object {
        // TODO: Make configurable — default OpenClaw Gateway WebSocket endpoint
        const val DEFAULT_GATEWAY_URL = "ws://10.0.0.1:18789/ws"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .pingInterval(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private var socket: WebSocket? = null
    private var reconnectAttempts = 0
    private val maxReconnectAttempts = 5

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _taskResults = MutableSharedFlow<TaskResult>(extraBufferCapacity = 64)
    val taskResults: SharedFlow<TaskResult> = _taskResults.asSharedFlow()

    private val _agentStatuses = MutableSharedFlow<AgentStatusUpdate>(extraBufferCapacity = 64)
    val agentStatuses: SharedFlow<AgentStatusUpdate> = _agentStatuses.asSharedFlow()

    private val _rawMessages = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val rawMessages: SharedFlow<String> = _rawMessages.asSharedFlow()

    // JSON-RPC request ID counter
    private var requestId = 0L

    enum class ConnectionState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        RECONNECTING,
        ERROR
    }

    @Serializable
    data class JsonRpcRequest(
        val jsonrpc: String = "2.0",
        val id: Long,
        val method: String,
        val params: Map<String, String>? = null,
        val tasks: List<Task>? = null
    )

    @Serializable
    data class JsonRpcResponse(
        val jsonrpc: String = "2.0",
        val id: Long? = null,
        val result: String? = null,
        val error: JsonRpcError? = null
    )

    @Serializable
    data class JsonRpcError(
        val code: Int,
        val message: String,
        val data: String? = null
    )

    @Serializable
    data class AgentStatusUpdate(
        val agentType: String,
        val status: String
    )

    @Serializable
    data class RpcNotification(
        val jsonrpc: String = "2.0",
        val method: String,
        val params: NotificationParams? = null
    )

    @Serializable
    data class NotificationParams(
        val task_result: TaskResult? = null,
        val agent_status: AgentStatusUpdate? = null
    )

    fun connect() {
        if (_connectionState.value == ConnectionState.CONNECTED ||
            _connectionState.value == ConnectionState.CONNECTING) {
            return
        }
        _connectionState.value = ConnectionState.CONNECTING

        val request = Request.Builder()
            .url(gatewayUrl)
            .build()

        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _connectionState.value = ConnectionState.CONNECTED
                reconnectAttempts = 0
                scope.launch {
                    _rawMessages.emit("[Gateway] Connected to $gatewayUrl")
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch {
                    _rawMessages.emit("[Gateway] Received: $text")
                    handleMessage(text)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connectionState.value = ConnectionState.DISCONNECTED
                scope.launch {
                    _rawMessages.emit("[Gateway] Closed ($code): $reason")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scope.launch {
                    _rawMessages.emit("[Gateway] Error: ${t.message}")
                }
                _connectionState.value = ConnectionState.ERROR
                attemptReconnect()
            }
        })
    }

    private fun handleMessage(text: String) {
        try {
            val response = Json.decodeFromString<JsonRpcResponse>(text)
            if (response.id != null) {
                scope.launch {
                    _rawMessages.emit("[Gateway] RPC Response id=${response.id}: ${response.result ?: response.error}")
                }
                return
            }
        } catch (_: Exception) {
            // Not a standard JSON-RPC response, try notification
        }

        try {
            val notification = Json.decodeFromString<RpcNotification>(text)
            when (notification.method) {
                "task.result" -> {
                    notification.params?.task_result?.let { result ->
                        _taskResults.tryEmit(result)
                    }
                }
                "agent.status" -> {
                    notification.params?.agent_status?.let { status ->
                        _agentStatuses.tryEmit(status)
                    }
                }
                else -> {
                    _rawMessages.tryEmit("[Gateway] Unknown notification method: ${notification.method}")
                }
            }
        } catch (e: Exception) {
            _rawMessages.tryEmit("[Gateway] Failed to parse message: $text")
        }
    }

    private fun attemptReconnect() {
        if (reconnectAttempts >= maxReconnectAttempts) {
            _connectionState.value = ConnectionState.ERROR
            return
        }
        reconnectAttempts++
        _connectionState.value = ConnectionState.RECONNECTING
        scope.launch {
            delay(2000L * reconnectAttempts)
            connect()
        }
    }

    /**
     * Send tasks to the Gateway via JSON-RPC "execute_tasks" method.
     */
    fun executeTasks(tasks: List<Task>) {
        val id = ++requestId
        val payload = JsonRpcRequest(
            id = id,
            method = "execute_tasks",
            tasks = tasks
        )
        send(Json.encodeToString(serializer<JsonRpcRequest>(), payload))
    }

    /**
     * Request current agent statuses via JSON-RPC "get_agent_status" method.
     */
    fun getAgentStatus() {
        val id = ++requestId
        val payload = JsonRpcRequest(
            id = id,
            method = "get_agent_status"
        )
        send(Json.encodeToString(serializer<JsonRpcRequest>(), payload))
    }

    private fun send(message: String) {
        socket?.send(message)
    }

    fun disconnect() {
        reconnectAttempts = maxReconnectAttempts
        socket?.close(1000, "Client disconnect")
        socket = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }
}
