package com.laolao.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.laolao.app.AgentState
import com.laolao.app.AgentStatus
import com.laolao.app.AgentType
import com.laolao.app.JsonHelper
import com.laolao.app.Task
import com.laolao.app.TaskResult
import com.laolao.app.agent.AgentRegistry
import kotlinx.serialization.serializer
import com.laolao.app.agent.MessageBusClient
import com.laolao.app.gateway.GatewayClient
import com.laolao.app.ui.theme.Background
import com.laolao.app.ui.theme.Border
import com.laolao.app.ui.theme.Cyan
import com.laolao.app.ui.theme.Primary
import com.laolao.app.ui.theme.Success
import com.laolao.app.ui.theme.Surface
import com.laolao.app.ui.theme.SurfaceVariant
import com.laolao.app.ui.theme.TextMuted
import com.laolao.app.ui.theme.TextPrimary
import com.laolao.app.ui.theme.TextSecondary
import com.laolao.app.ui.theme.Error
import com.laolao.app.ui.theme.Warning
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date

// ─────────────────────────────────────────────────────────────────────────────
// ViewModel（保留原有逻辑不变）
// ─────────────────────────────────────────────────────────────────────────────

class MainViewModel : ViewModel() {

    private val agentRegistry = AgentRegistry()
    private val messageBus = MessageBusClient()
    private val gateway = GatewayClient()

    val agents: StateFlow<List<AgentStatus>> = agentRegistry.agents
    val results: StateFlow<List<TaskResult>> = agentRegistry.results
    val gatewayState: StateFlow<GatewayClient.ConnectionState> = gateway.connectionState
    val busState: StateFlow<MessageBusClient.BusState> = messageBus.connectionState

    private val _taskPrompt = MutableStateFlow("")
    val taskPrompt: StateFlow<String> = _taskPrompt.asStateFlow()

    private val _selectedAgentType = MutableStateFlow(AgentType.CODING)
    val selectedAgentType: StateFlow<AgentType> = _selectedAgentType.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _statusMessage = MutableStateFlow("就绪")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _logMessages = MutableStateFlow<List<String>>(emptyList())
    val logMessages: StateFlow<List<String>> = _logMessages.asStateFlow()

    init {
        viewModelScope.launch {
            gateway.taskResults.collect { result ->
                agentRegistry.addResult(result)
                appendLog("📦 任务结果: ${result.taskId} → ${if (result.success) "✅" else "❌"}")
            }
        }
        viewModelScope.launch {
            gateway.rawMessages.collect { msg ->
                appendLog(msg)
            }
        }
        viewModelScope.launch {
            messageBus.inboundMessages.collect { msg ->
                appendLog("[Bus] ${msg.topic}: ${msg.payload.take(80)}")
            }
        }
    }

    fun connect() {
        viewModelScope.launch {
            appendLog("正在连接网关...")
            gateway.connect()
        }
        viewModelScope.launch {
            appendLog("正在连接消息总线...")
            messageBus.connect()
        }
    }

    fun setTaskPrompt(prompt: String) {
        _taskPrompt.value = prompt
    }

    fun setSelectedAgentType(type: AgentType) {
        _selectedAgentType.value = type
    }

    fun runTask() {
        if (_isRunning.value) return
        viewModelScope.launch {
            _isRunning.value = true
            _statusMessage.value = "运行中..."
            agentRegistry.updateAgentState(_selectedAgentType.value, AgentState.RUNNING)

            try {
                val tasks: List<Task> = try {
                    val parsed = JsonHelper.json.decodeFromString(serializer<TaskList>(), _taskPrompt.value)
                    parsed.tasks
                } catch (_: Exception) {
                    listOf(
                        Task(
                            id = System.currentTimeMillis().toString(),
                            agentType = _selectedAgentType.value,
                            prompt = _taskPrompt.value.ifBlank { "未提供任务描述" },
                            dependencies = emptyList()
                        )
                    )
                }

                appendLog("正在派发 ${tasks.size} 个任务...")
                val hasGateway = gatewayState.value == GatewayClient.ConnectionState.CONNECTED

                if (hasGateway) {
                    gateway.executeTasks(tasks)
                } else {
                    val results = messageBus.dispatchTasks(tasks)
                    agentRegistry.addResults(results)
                }
                agentRegistry.updateAgentState(_selectedAgentType.value, AgentState.SUCCESS)
                _statusMessage.value = "完成"
            } catch (e: Exception) {
                agentRegistry.updateAgentState(_selectedAgentType.value, AgentState.ERROR)
                _statusMessage.value = "错误: ${e.message}"
                appendLog("❌ 错误: ${e.message}")
            } finally {
                _isRunning.value = false
            }
        }
    }

    fun loadDemo() {
        _taskPrompt.value = """
{
  "tasks": [
    { "id": "1", "agent_type": "coding", "prompt": "用 Kotlin 写一个阶乘函数", "dependencies": [] },
    { "id": "2", "agent_type": "test", "prompt": "为阶乘函数写单元测试", "dependencies": ["1"] },
    { "id": "3", "agent_type": "review", "prompt": "审查代码", "dependencies": ["1"] }
  ]
}
        """.trimIndent()
    }

    fun clearResults() {
        agentRegistry.clearResults()
        _statusMessage.value = "结果已清除"
    }

    fun clearLogs() {
        _logMessages.value = emptyList()
    }

    fun resetAgents() {
        agentRegistry.resetAllAgents()
        _statusMessage.value = "智能体已重置"
    }

    private fun appendLog(msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss").format(Date())
        _logMessages.value = (_logMessages.value + "[$ts] $msg").takeLast(100)
    }

    @Serializable
    data class TaskList(val tasks: List<Task>)
}

// ─────────────────────────────────────────────────────────────────────────────
// 聊天消息数据模型
// ─────────────────────────────────────────────────────────────────────────────

enum class MessageRole { USER, AI, SYSTEM }

data class ChatMessage(
    val id: String = System.currentTimeMillis().toString(),
    val role: MessageRole,
    val content: String,
    val attachments: List<Attachment> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = "" // 用于显示发送/失败状态
)

sealed class Attachment {
    data class Image(val uri: Uri) : Attachment()
    data class File(val uri: Uri, val name: String) : Attachment()
}

// ─────────────────────────────────────────────────────────────────────────────
// QQ 风格配色（活泼蓝色系）
// ─────────────────────────────────────────────────────────────────────────────

object QQColors {
    // 顶部导航栏渐变
    val HeaderGradientStart = Color(0xFF12B1F5)  // QQ亮蓝
    val HeaderGradientEnd = Color(0xFF4A90E2)    // 深蓝
    val HeaderBg = Color(0xFF4A90E2)              // 纯色备用

    // 聊天区域背景
    val ChatBg = Color(0xFFEEF2F7)                // 浅灰蓝，QQ聊天背景色
    val ChatBgDark = Color(0xFF0F1117)             // 深色模式备用

    // 用户气泡（绿色系，QQ风格）
    val UserBubbleBg = Color(0xFF9EEA6B)          // QQ绿
    val UserBubbleBgDark = Color(0xFF4A8C2A)
    val UserBubbleText = Color(0xFF1A1A1A)         // 深色文字

    // AI/对方气泡（白色系）
    val AIBubbleBg = Color(0xFFFFFFFF)             // 纯白
    val AIBubbleBgDark = Color(0xFF1E2230)
    val AIBubbleText = Color(0xFF1A1A1A)

    // 系统消息
    val SystemBubbleBg = Color(0xFFE0E7FF)

    // 侧边面板
    val PanelBg = Color(0xFFF5F7FA)                // 浅灰侧边栏
    val PanelBgDark = Color(0xFF1A1D27)

    // 在线状态
    val OnlineGreen = Color(0xFF52C41A)            // 在线绿
    val OfflineGrey = Color(0xFFBFBFBF)            // 离线灰

    // 头像背景色
    val UserAvatarBg = Color(0xFF4A90E2)           // 用户头像蓝
    val AIAvatarBg = Color(0xFF52C41A)             // AI头像绿
}

// ─────────────────────────────────────────────────────────────────────────────
// 屏幕主布局 - QQ 群聊风格
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel = remember { MainViewModel() }
) {
    val agents by viewModel.agents.collectAsState()
    val results by viewModel.results.collectAsState()
    val gatewayState by viewModel.gatewayState.collectAsState()
    val busState by viewModel.busState.collectAsState()
    val taskPrompt by viewModel.taskPrompt.collectAsState()
    val selectedAgentType by viewModel.selectedAgentType.collectAsState()
    val isRunning by viewModel.isRunning.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val logMessages by viewModel.logMessages.collectAsState()

    val context = LocalContext.current

    // 聊天消息列表
    var chatMessages by remember { mutableStateOf(listOf<ChatMessage>()) }
    var inputText by remember { mutableStateOf("") }
    var pendingAttachments by remember { mutableStateOf(listOf<Attachment>()) }
    var agentsPanelExpanded by remember { mutableStateOf(false) }
    var logPanelExpanded by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    // 自动滚动到底部
    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    // 图片选择器
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            pendingAttachments = pendingAttachments + Attachment.Image(it)
        }
    }

    // 文件选择器
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val name = it.lastPathSegment ?: "文件"
            pendingAttachments = pendingAttachments + Attachment.File(it, name)
        }
    }

    // 将任务结果转换为 AI 消息
    LaunchedEffect(results) {
        results.forEach { result ->
            val existingIds = chatMessages.map { it.id }
            if (result.taskId !in existingIds) {
                val content = buildString {
                    append("📋 任务 ${result.taskId}\n")
                    if (result.output.isNotBlank()) {
                        append(result.output)
                    }
                    result.error?.let { err ->
                        append("\n⚠️ $err")
                    }
                }
                chatMessages = chatMessages + ChatMessage(
                    id = result.taskId,
                    role = MessageRole.AI,
                    content = content,
                    status = if (result.success) "✅ 成功" else "❌ 失败"
                )
            }
        }
    }

    // 监听运行状态
    LaunchedEffect(isRunning, statusMessage) {
        if (isRunning) {
            val runningMsg = "🔄 ${statusMessage}..."
            val lastMsg = chatMessages.lastOrNull()
            if (lastMsg?.role != MessageRole.SYSTEM || lastMsg.content != runningMsg) {
                chatMessages = chatMessages + ChatMessage(
                    role = MessageRole.SYSTEM,
                    content = runningMsg
                )
            }
        }
    }

    // 连接状态变更时显示系统消息
    LaunchedEffect(gatewayState, busState) {
        val gwConnected = gatewayState == GatewayClient.ConnectionState.CONNECTED
        val busConnected = busState == MessageBusClient.BusState.CONNECTED
        if (gwConnected || busConnected) {
            val msg = "🔗 ${if (gwConnected) "网关已连接" else ""} ${if (busConnected) "消息总线已连接" else ""}"
            chatMessages = chatMessages + ChatMessage(role = MessageRole.SYSTEM, content = msg.trim())
        }
    }

    fun sendMessage() {
        if (inputText.isBlank() && pendingAttachments.isEmpty()) return

        val attachments = pendingAttachments.toList()
        chatMessages = chatMessages + ChatMessage(
            role = MessageRole.USER,
            content = inputText,
            attachments = attachments
        )

        // 将内容同步到 ViewModel
        viewModel.setTaskPrompt(inputText)
        pendingAttachments = emptyList()
        inputText = ""

        // 自动执行任务
        viewModel.runTask()
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // ── QQ 风格顶部导航栏 ──────────────────────────────────────────────
        QQTopBar(
            gatewayState = gatewayState,
            busState = busState,
            agents = agents,
            isRunning = isRunning,
            statusMessage = statusMessage,
            onToggleAgentsPanel = { agentsPanelExpanded = !agentsPanelExpanded },
            agentsPanelExpanded = agentsPanelExpanded,
            onToggleLogPanel = { logPanelExpanded = !logPanelExpanded },
            logPanelExpanded = logPanelExpanded,
            onConnect = { viewModel.connect() },
            onReset = { viewModel.resetAgents() }
        )

        // ── 主聊天区域 ────────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            // ── 左侧：可折叠智能体面板 ───────────────────────────────────
            QQAgentsPanel(
                agents = agents,
                expanded = agentsPanelExpanded,
                onToggle = { agentsPanelExpanded = !agentsPanelExpanded },
                modifier = Modifier.fillMaxHeight()
            )

            // ── 中间：聊天消息区域 ─────────────────────────────────────────
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(QQColors.ChatBg)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    if (chatMessages.isEmpty()) {
                        item {
                            EmptyChatHint()
                        }
                    }

                    items(chatMessages, key = { it.id }) { msg ->
                        QQChatBubble(message = msg)
                    }
                }

                // ── 右下角：日志折叠按钮 ──────────────────────────────────
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                ) {
                    LogToggleButton(
                        expanded = logPanelExpanded,
                        onClick = { logPanelExpanded = !logPanelExpanded }
                    )
                }
            }

            // ── 右侧：可折叠日志面板 ───────────────────────────────────────
            QQLogPanel(
                logMessages = logMessages,
                expanded = logPanelExpanded,
                onToggle = { logPanelExpanded = !logPanelExpanded },
                onClear = { viewModel.clearLogs() },
                modifier = Modifier.fillMaxHeight()
            )
        }

        // ── 底部输入区域 ───────────────────────────────────────────────────
        QQInputBar(
            inputText = inputText,
            onInputChange = { inputText = it },
            onSend = { sendMessage() },
            onImagePick = { imagePicker.launch("image/*") },
            onFilePick = { filePicker.launch("*/*") },
            pendingAttachments = pendingAttachments,
            onRemoveAttachment = { att ->
                pendingAttachments = pendingAttachments - att
            },
            isRunning = isRunning
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// QQ 风格顶部导航栏
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun QQTopBar(
    gatewayState: GatewayClient.ConnectionState,
    busState: MessageBusClient.BusState,
    agents: List<AgentStatus>,
    isRunning: Boolean,
    statusMessage: String,
    onToggleAgentsPanel: () -> Unit,
    agentsPanelExpanded: Boolean,
    onToggleLogPanel: () -> Unit,
    logPanelExpanded: Boolean,
    onConnect: () -> Unit,
    onReset: () -> Unit
) {
    val gwConnected = gatewayState == GatewayClient.ConnectionState.CONNECTED
    val busConnected = busState == MessageBusClient.BusState.CONNECTED
    val runningCount = agents.count { it.status == AgentState.RUNNING }
    val totalAgents = agents.size

    Column(modifier = Modifier.fillMaxWidth()) {
        // 主导航栏（渐变蓝色，QQ 风格）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(QQColors.HeaderGradientStart, QQColors.HeaderGradientEnd)
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧菜单按钮
                IconButton(
                    onClick = onToggleAgentsPanel,
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color.White.copy(alpha = 0.2f), CircleShape)
                ) {
                    Icon(
                        Icons.Default.Menu,
                        contentDescription = "智能体",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // 群聊标题区
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "🤖 老老助手",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        if (isRunning) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "🔄",
                                fontSize = 14.sp
                            )
                        }
                    }
                    // 状态文字
                    Text(
                        text = if (isRunning) statusMessage else "在线",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // 连接状态标签
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 网关状态
                    QQStatusTag(
                        label = "网关",
                        connected = gwConnected
                    )
                    // 总线状态
                    QQStatusTag(
                        label = "总线",
                        connected = busConnected
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // 操作按钮
                Row {
                    IconButton(
                        onClick = onConnect,
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "重连",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = onReset,
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Clear,
                            contentDescription = "重置",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 底部信息栏（类 QQ 群信息栏）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(QQColors.HeaderGradientEnd.copy(alpha = 0.9f))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 在线人数
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(QQColors.OnlineGreen)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "智能体在线 $runningCount/$totalAgents",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // 快捷面板切换按钮
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QQPanelToggleChip(
                        label = "智能体",
                        active = agentsPanelExpanded,
                        onClick = onToggleAgentsPanel
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    QQPanelToggleChip(
                        label = "日志",
                        active = logPanelExpanded,
                        onClick = onToggleLogPanel
                    )
                }
            }
        }
    }
}

@Composable
fun QQStatusTag(label: String, connected: Boolean) {
    Row(
        modifier = Modifier
            .background(
                Color.White.copy(alpha = 0.2f),
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (connected) QQColors.OnlineGreen else QQColors.OfflineGrey)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontSize = 11.sp
        )
    }
}

@Composable
fun QQPanelToggleChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(
                if (active) Color.White.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.15f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontSize = 11.sp
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// QQ 风格可折叠智能体面板
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun QQAgentsPanel(
    agents: List<AgentStatus>,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val panelWidth = 200.dp
    val collapsedWidth = 48.dp

    Box(
        modifier = modifier
            .width(if (expanded) panelWidth else collapsedWidth)
            .fillMaxHeight()
            .background(QQColors.PanelBg)
    ) {
        if (expanded) {
            // 展开状态：显示完整面板
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                // 面板头部
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "智能体",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = onToggle,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowLeft,
                            contentDescription = "收起",
                            tint = TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 智能体列表
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    agents.forEach { agent ->
                        QQAgentCard(agent)
                    }
                }

                if (agents.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无智能体",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        } else {
            // 折叠状态：只显示一个图标按钮
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    IconButton(
                        onClick = onToggle,
                        modifier = Modifier
                            .size(40.dp)
                            .background(QQColors.HeaderGradientEnd.copy(alpha = 0.1f), CircleShape)
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = "展开智能体面板",
                            tint = QQColors.HeaderGradientEnd,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // 折叠时显示在线数量徽章
                    val runningCount = agents.count { it.status == AgentState.RUNNING }
                    if (runningCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(QQColors.OnlineGreen, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$runningCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }

    // 右侧分隔线（仅展开时显示）
    if (expanded) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(Border)
        )
    }
}

@Composable
fun QQAgentCard(agent: AgentStatus) {
    val statusColor = when (agent.status) {
        AgentState.IDLE -> QQColors.OfflineGrey
        AgentState.RUNNING -> QQColors.OnlineGreen
        AgentState.SUCCESS -> Success
        AgentState.ERROR -> Error
        AgentState.DISCONNECTED -> QQColors.OfflineGrey
    }
    val statusText = when (agent.status) {
        AgentState.IDLE -> "空闲"
        AgentState.RUNNING -> "运行中"
        AgentState.SUCCESS -> "成功"
        AgentState.ERROR -> "错误"
        AgentState.DISCONNECTED -> "断开"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 状态指示
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = agent.agentType.displayName(),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
            }
            // 运行动画（如果有）
            if (agent.status == AgentState.RUNNING) {
                Text(
                    text = "●●●",
                    color = QQColors.OnlineGreen,
                    fontSize = 8.sp
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// QQ 风格可折叠日志面板
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun QQLogPanel(
    logMessages: List<String>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val panelWidth = 220.dp
    val collapsedWidth = 0.dp

    AnimatedVisibility(
        visible = expanded,
        enter = slideInHorizontally(initialOffsetX = { it }) + expandHorizontally(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + shrinkHorizontally()
    ) {
        Box(
            modifier = modifier
                .width(panelWidth)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(QQColors.PanelBg)
                    .padding(12.dp)
            ) {
                // 面板头部
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.List,
                        contentDescription = null,
                        tint = QQColors.HeaderGradientEnd,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "运行日志",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.weight(1f))

                    // 清空按钮
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Default.Clear,
                            contentDescription = "清空日志",
                            tint = TextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    // 收起按钮
                    IconButton(
                        onClick = onToggle,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = "收起日志",
                            tint = TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 日志内容
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .border(1.dp, Border, RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        logMessages.takeLast(50).forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            // 左侧分隔线
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .align(Alignment.CenterStart)
                    .background(Border)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 日志折叠按钮（右下角）
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LogToggleButton(expanded: Boolean, onClick: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "rotation"
    )

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(QQColors.HeaderGradientEnd)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.List,
            contentDescription = if (expanded) "隐藏日志" else "显示日志",
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// QQ 风格聊天气泡
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun QQChatBubble(message: ChatMessage) {
    val isUser = message.role == MessageRole.USER
    val isSystem = message.role == MessageRole.SYSTEM

    when (message.role) {
        MessageRole.SYSTEM -> {
            // 系统消息居中显示（轻量风格）
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier
                        .background(QQColors.SystemBubbleBg, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        else -> {
            // QQ 风格：用户右侧，AI 左侧
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.Bottom
            ) {
                // 头像（AI 在左，用户在右）
                if (!isUser) {
                    // AI 头像
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(QQColors.AIAvatarBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "AI",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Column(
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                ) {
                    // 昵称
                    Text(
                        text = if (isUser) "我" else "AI 助手",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )

                    // 气泡主体
                    Box(
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .background(
                                color = if (isUser) QQColors.UserBubbleBg else QQColors.AIBubbleBg,
                                shape = QQBubbleShape(isUser)
                            )
                            .padding(
                                horizontal = if (message.attachments.isEmpty()) 12.dp else 8.dp,
                                vertical = 10.dp
                            )
                    ) {
                        Column {
                            // 附件预览
                            message.attachments.forEach { att ->
                                when (att) {
                                    is Attachment.Image -> {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(att.uri)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = "图片",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(160.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                    is Attachment.File -> {
                                        QQFileAttachment(att)
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                }
                            }

                            // 文字内容
                            if (message.content.isNotBlank()) {
                                Text(
                                    text = message.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isUser) QQColors.UserBubbleText else QQColors.AIBubbleText,
                                    fontFamily = if (!isUser) FontFamily.Default else FontFamily.Default,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                            }

                            // 发送状态（仅用户消息）
                            if (isUser && message.status.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = message.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }

                    // 时间戳
                    Text(
                        text = SimpleDateFormat("HH:mm").format(Date(message.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                // 用户头像（右侧）
                if (isUser) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(QQColors.UserAvatarBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "我",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

// QQ 气泡形状：用户圆角右下偏，AI 圆角左下偏
fun QQBubbleShape(isUser: Boolean) = RoundedCornerShape(
    topStart = 16.dp,
    topEnd = 16.dp,
    bottomStart = if (isUser) 16.dp else 4.dp,
    bottomEnd = if (isUser) 4.dp else 16.dp
)

@Composable
fun QQFileAttachment(att: Attachment.File) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(QQColors.ChatBg, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        Icon(
            Icons.Default.AttachFile,
            contentDescription = null,
            tint = QQColors.HeaderGradientEnd,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = att.name,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 13.sp
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 空聊天提示
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun EmptyChatHint() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "👋",
                fontSize = 56.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "欢迎使用老老助手",
                style = MaterialTheme.typography.titleMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "输入任务描述，点击发送开始\n支持图片和文件附件",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "💡 输入任务，AI 智能体将协作完成",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// QQ 风格底部输入栏
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun QQInputBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onImagePick: () -> Unit,
    onFilePick: () -> Unit,
    pendingAttachments: List<Attachment>,
    onRemoveAttachment: (Attachment) -> Unit,
    isRunning: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
    ) {
        // 分隔线
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Border)
        )

        // 附件预览区
        if (pendingAttachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(QQColors.ChatBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pendingAttachments.forEach { att ->
                    QQAttachmentPreview(attachment = att, onRemove = { onRemoveAttachment(att) })
                }
            }
        }

        // 输入行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 图片按钮
            IconButton(
                onClick = onImagePick,
                modifier = Modifier
                    .size(42.dp)
                    .background(QQColors.ChatBg, CircleShape)
            ) {
                Icon(
                    Icons.Default.Image,
                    contentDescription = "发送图片",
                    tint = QQColors.HeaderGradientEnd,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // 文件按钮
            IconButton(
                onClick = onFilePick,
                modifier = Modifier
                    .size(42.dp)
                    .background(QQColors.ChatBg, CircleShape)
            ) {
                Icon(
                    Icons.Default.AttachFile,
                    contentDescription = "发送文件",
                    tint = QQColors.HeaderGradientEnd,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // 文本输入框
            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text("输入任务描述...", color = TextMuted)
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = QQColors.HeaderGradientEnd.copy(alpha = 0.5f),
                    unfocusedBorderColor = Border,
                    focusedContainerColor = QQColors.ChatBg,
                    unfocusedContainerColor = QQColors.ChatBg,
                    cursorColor = QQColors.HeaderGradientEnd,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                shape = RoundedCornerShape(22.dp),
                singleLine = false,
                maxLines = 4
            )

            Spacer(modifier = Modifier.width(8.dp))

            // 发送按钮
            Button(
                onClick = onSend,
                enabled = !isRunning && (inputText.isNotBlank() || pendingAttachments.isNotEmpty()),
                colors = ButtonDefaults.buttonColors(
                    containerColor = QQColors.HeaderGradientEnd,
                    disabledContainerColor = Border
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                shape = RoundedCornerShape(22.dp),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 2.dp,
                    pressedElevation = 4.dp
                )
            ) {
                if (isRunning) {
                    Text("⏳", fontSize = 16.sp)
                } else {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = "发送",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// QQ 风格附件预览
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun QQAttachmentPreview(attachment: Attachment, onRemove: () -> Unit) {
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(RoundedCornerShape(10.dp))
    ) {
        when (attachment) {
            is Attachment.Image -> {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(attachment.uri)
                        .crossfade(true)
                        .build(),
                    contentDescription = "图片预览",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            is Attachment.File -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(QQColors.ChatBg, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.AttachFile,
                            contentDescription = null,
                            tint = QQColors.HeaderGradientEnd,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = attachment.name.take(6),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        // 删除按钮
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "移除",
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}
