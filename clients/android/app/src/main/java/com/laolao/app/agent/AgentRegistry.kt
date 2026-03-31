package com.laolao.app.agent

import com.laolao.app.AgentState
import com.laolao.app.AgentStatus
import com.laolao.app.AgentType
import com.laolao.app.Task
import com.laolao.app.TaskResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Registry of all available agents and their current statuses.
 * Mirrors the Coordinator's view of agent availability.
 */
class AgentRegistry {

    private val _agents = MutableStateFlow(
        listOf(
            AgentStatus(AgentType.CODING, AgentState.IDLE),
            AgentStatus(AgentType.REVIEW, AgentState.IDLE),
            AgentStatus(AgentType.TEST, AgentState.IDLE),
            AgentStatus(AgentType.DEVOPS, AgentState.IDLE)
        )
    )
    val agents: StateFlow<List<AgentStatus>> = _agents.asStateFlow()

    private val _results = MutableStateFlow<List<TaskResult>>(emptyList())
    val results: StateFlow<List<TaskResult>> = _results.asStateFlow()

    fun updateAgentState(agentType: AgentType, state: AgentState) {
        _agents.value = _agents.value.map { agent ->
            if (agent.agentType == agentType) {
                agent.copy(status = state)
            } else {
                agent
            }
        }
    }

    fun addResult(result: TaskResult) {
        _results.value = _results.value + result
    }

    fun addResults(newResults: List<TaskResult>) {
        _results.value = _results.value + newResults
    }

    fun clearResults() {
        _results.value = emptyList()
    }

    fun resetAllAgents() {
        _agents.value = listOf(
            AgentStatus(AgentType.CODING, AgentState.IDLE),
            AgentStatus(AgentType.REVIEW, AgentState.IDLE),
            AgentStatus(AgentType.TEST, AgentState.IDLE),
            AgentStatus(AgentType.DEVOPS, AgentState.IDLE)
        )
    }
}
