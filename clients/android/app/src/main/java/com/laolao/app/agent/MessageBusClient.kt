package com.laolao.app.agent

import com.laolao.app.AgentType
import com.laolao.app.BusMessage
import com.laolao.app.Task
import com.laolao.app.TaskResult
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

/**
 * MessageBusClient — Android client for the ZeroMQ-based message bus.
 *
 * Currently uses an in-process mock implementation that mirrors the behavior
 * of the Rust MessageBus (tokio broadcast channels).
 *
 * In production, this will use JeroMQ (pure-Java ZeroMQ) to connect to the
 * same ZeroMQ bus that the Windows Rust backend uses.
 *
 * Protocol:
 * - Pub/Sub: subscribe to topics like "task.broadcast", "agent.{type}.status"
 * - Req/Rep: request-reply for "coordinator.dispatch", "agent.{type}.execute"
 */
class MessageBusClient {

    companion object {
        const val TOPIC_TASK_BROADCAST = "task.broadcast"
        const val TOPIC_AGENT_STATUS = "agent.status"
        const val TOPIC_COORDINATOR = "coordinator.dispatch"
        const val SERVICE_COORDINATOR = "coordinator"
        const val SERVICE_AGENT_PREFIX = "agent."
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow(BusState.DISCONNECTED)
    val connectionState: StateFlow<BusState> = _connectionState.asStateFlow()

    private val _inboundMessages = MutableSharedFlow<BusMessage>(extraBufferCapacity = 64)
    val inboundMessages: SharedFlow<BusMessage> = _inboundMessages.asSharedFlow()

    private val _taskResults = MutableSharedFlow<TaskResult>(extraBufferCapacity = 64)
    val taskResults: SharedFlow<TaskResult> = _taskResults.asSharedFlow()

    private val subscriptions = mutableSetOf<String>()
    private var coordinatorHandler: (suspend (Task) -> TaskResult)? = null

    enum class BusState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        ERROR
    }

    fun connect() {
        if (_connectionState.value == BusState.CONNECTED ||
            _connectionState.value == BusState.CONNECTING) {
            return
        }
        _connectionState.value = BusState.CONNECTING

        scope.launch {
            delay(500)
            _connectionState.value = BusState.CONNECTED

            coordinatorHandler = { task: Task ->
                delay(300)
                TaskResult(
                    taskId = task.id,
                    success = true,
                    output = "[Android MockAgent:${task.agentType.name}] Processed: ${task.prompt}",
                    error = null
                )
            }
        }
    }

    fun subscribe(topic: String) {
        subscriptions.add(topic)
        scope.launch {
            _inboundMessages.emit(BusMessage(topic, "[subscribed]", "system"))
        }
    }

    fun publish(topic: String, payload: String, senderId: String = "android") {
        if (_connectionState.value != BusState.CONNECTED) return
        val msg = BusMessage(topic, payload, senderId)
        scope.launch {
            _inboundMessages.emit(msg)
        }
    }

    suspend fun dispatchTasks(tasks: List<Task>): List<TaskResult> {
        if (_connectionState.value != BusState.CONNECTED) {
            return tasks.map { task ->
                TaskResult(
                    taskId = task.id,
                    success = false,
                    output = "",
                    error = "Message bus not connected"
                )
            }
        }

        val results = mutableListOf<TaskResult>()
        val handler = coordinatorHandler
        if (handler != null) {
            for (task in tasks) {
                try {
                    val result = handler.invoke(task)
                    results.add(result)
                    _taskResults.emit(result)
                } catch (e: Exception) {
                    results.add(
                        TaskResult(
                            taskId = task.id,
                            success = false,
                            output = "",
                            error = e.message ?: "Unknown error"
                        )
                    )
                }
            }
        }
        return results
    }

    suspend fun request(service: String, payload: String): String {
        if (_connectionState.value != BusState.CONNECTED) {
            return "error: not connected"
        }
        return "reply_from_$service: $payload"
    }

    fun disconnect() {
        _connectionState.value = BusState.DISCONNECTED
        subscriptions.clear()
        coordinatorHandler = null
    }
}
