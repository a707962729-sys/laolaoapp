package com.laolao.app

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

// ─────────────────────────────────────────────────────────────────────────────
// Agent types (mirrors core/src/agent.rs)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Mirrors core/src/agent.rs — Task struct.
 * Represents a unit of work submitted to an Agent.
 */
@Serializable
data class Task(
    val id: String,
    @SerialName("agent_type") val agentType: AgentType,
    val prompt: String,
    val dependencies: List<String> = emptyList()
)

/**
 * Mirrors core/src/agent.rs — AgentType enum.
 */
@Serializable(with = AgentTypeSerializer::class)
enum class AgentType {
    CODING,
    REVIEW,
    TEST,
    DEVOPS;

    fun displayName(): String = name.lowercase().replaceFirstChar { it.uppercase() }
}

object AgentTypeSerializer : KSerializer<AgentType> {
    override val descriptor = buildClassSerialDescriptor("AgentType")
    override fun serialize(encoder: Encoder, value: AgentType) {
        encoder.encodeString(value.name.lowercase())
    }
    override fun deserialize(decoder: Decoder): AgentType {
        val s = decoder.decodeString()
        return AgentType.values().find { it.name.equals(s, ignoreCase = true) } ?: AgentType.CODING
    }
}

/**
 * Mirrors core/src/agent.rs — TaskResult struct.
 */
@Serializable
data class TaskResult(
    @SerialName("task_id") val taskId: String,
    val success: Boolean,
    val output: String,
    val error: String? = null
)

/**
 * Agent status for UI display.
 */
data class AgentStatus(
    val agentType: AgentType,
    val status: AgentState
)

enum class AgentState {
    IDLE,
    RUNNING,
    SUCCESS,
    ERROR,
    DISCONNECTED
}

/**
 * Mirrors core/src/message_bus.rs — BusMessage struct.
 */
@Serializable
data class BusMessage(
    val topic: String,
    val payload: String,
    @SerialName("sender_id") val senderId: String
)

// ─────────────────────────────────────────────────────────────────────────────
// JSON helpers
// ─────────────────────────────────────────────────────────────────────────────

object JsonHelper {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun <T> encodeToString(serializer: KSerializer<T>, value: T): String =
        json.encodeToString(serializer, value)

    fun <T> decodeFromString(serializer: KSerializer<T>, string: String): T =
        json.decodeFromString(serializer, string)
}
