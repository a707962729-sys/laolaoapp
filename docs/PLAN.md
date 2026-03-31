# 老老 App（LaoLao App）- 多 Agent 协同工作平台

> OpenClaw 新渠道 · Windows + Android · 多 Agent 并行/串行协同

---

## 一、项目概述

### 1.1 定位

老老 App 是 OpenClaw 生态的全新跨平台客户端，旨在突破 QQ 单 Session 的限制，为用户提供**多 Agent 并行协同工作**的能力。用户在单一应用内可以同时调动 Coding Agent、Review Agent、Test Agent、DevOps Agent 等多个专业 Agent，各司其职、互相通信，像一个真正的开发团队一样协作完成任务。

### 1.2 核心价值

| 维度 | 现状（QQ 渠道） | 老老 App |
|------|----------------|----------|
| 并发 Agent 数 | 1（单 Session） | N（多 Agent 并行） |
| Agent 间通信 | 无 | 消息总线 + 共享上下文 |
| 任务分发 | 单线任务流 | DAG 任务图（并行/串行） |
| 结果汇总 | 手动复制粘贴 | 自动聚合回传 |
| 平台覆盖 | 仅 QQ | Windows + Android |
| 上下文保持 | 受限于 Session | 独立持久化上下文 |

### 1.3 目标用户

- **开发者团队**：需要 AI 辅助 coding、review、test、deploy 全流程
- **独立开发者**：一人分饰多角，通过多 Agent 并行加速开发
- **学习和研究**：观察多 Agent 协作过程，理解 AI 工作流

---

## 二、技术选型

### 2.1 Windows 端

| 方案 | Electron | Tauri |
|------|----------|-------|
| 成熟度 | ⭐⭐⭐⭐⭐ 业界标杆（VS Code、Slack 等） | ⭐⭐⭐ 快速崛起（2024+） |
| 性能 | 中等（Chromium 内存开销大） | 极优（Rust 后端） |
| Rust 集成 | 需要通过 FFI | 原生，零成本 |
| 包体积 | 150-200 MB | 10-20 MB |
| 开发效率 | ⭐⭐⭐⭐ 高（生态丰富） | ⭐⭐⭐ 中（社区尚小） |
| Web 技术复用 | 完全支持 | 完全支持 |

**决策：Tauri v2**

理由：
1. 老大已熟悉 Rust 技术栈，减少学习成本
2. 包体积小，用户体验好（Windows 用户对安装包大小敏感）
3. Rust 后端与 OpenClaw Core（同为 Rust）天然亲和，便于未来深度集成
4. MVP 阶段性能优势明显，冷启动快

> **备选**：Electron 作为第二阶段备选（如 Tauri 生态不足时）

### 2.2 Android 端

| 方案 | Kotlin + Jetpack Compose | Flutter |
|------|--------------------------|---------|
| 原生体验 | ⭐⭐⭐⭐⭐ | ⭐⭐⭐⭐ |
| OpenClaw 集成 | 直接（OpenClaw Core 为 JVM 兼容） | 需要平台通道 |
| 开发效率 | 中（Android 专属） | 高（跨平台一致） |
| Agent SDK | 可直接复用 OpenClaw Rust -> JVM binding | 同左 |
| UI 一致性 | 仅 Android | Android + iOS + Win + Mac |

**决策：Kotlin + Jetpack Compose**

理由：
1. OpenClaw Core 已有部分 Kotlin/JVM 绑定，直接复用
2. Android 原生 UI 与系统深度整合，推送、通知、后台 Agent 服务更可控
3. 老老 App 短期内目标平台为 Windows + Android，无需 Flutter 的 iOS 覆盖
4. Jetpack Compose 现代声明式 UI 开发效率已大幅提升

> **长期**：若项目扩展到 iOS，可考虑 Kotlin Multiplatform (KMP) 迁移

### 2.3 通信协议

| 层次 | 协议选择 | 说明 |
|------|---------|------|
| Agent ↔ Gateway | WebSocket (JSON-RPC 2.0) | OpenClaw Gateway 已有支持，复用现有 API |
| Agent ↔ Agent（本地） | ZeroMQ (inproc + IPC) | 高性能消息总线，支持 Pub/Sub + Request/Reply |
| 客户端 ↔ Gateway | HTTP REST + WebSocket | 与 OpenClaw Gateway 现有接口对齐 |
| 跨设备同步 | WebSocket over TLS | 复用 OpenClaw Gateway 公网能力 |
| 数据序列化 | JSON + MessagePack | JSON 用于日志/调试，MessagePack 用于高频内部消息 |

**协议决策要点：**
- OpenClaw Gateway 已原生支持 WebSocket + JSON-RPC，保持一致
- ZeroMQ 用于**本地多进程 Agent 通信**，不穿越 Gateway（内网高效）
- 所有外网通信统一经由 Gateway，不暴露 Agent 直连端口

---

## 三、系统架构

### 3.1 整体架构图

```
┌─────────────────────────────────────────────────────────────────┐
│                        老老 App（客户端）                         │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌──────────┐        │
│  │ Coordinator│ │ Coding  │  │ Review   │  │  Test    │  ...  │
│  │  Agent   │  │  Agent   │  │  Agent   │  │  Agent   │        │
│  │(主控/调度) │  │          │  │          │  │          │        │
│  └────┬─────┘  └────┬─────┘  └────┬─────┘  └────┬─────┘        │
│       │             │             │             │               │
│  ─────┴─────────────┴─────────────┴─────────────┴───────────   │
│                    ZeroMQ 消息总线（本地）                       │
│               Pub/Sub（广播） + Router（路由）                   │
│  ──────────────────────────────────────────────────────────   │
│                         │                                        │
│              ┌──────────┴──────────┐                           │
│              │   Shared Context    │                           │
│              │  (SQLite + 内存缓存)  │                           │
│              └──────────┬──────────┘                           │
│                         │                                        │
│  ┌──────────────────────┴───────────────────────┐             │
│  │         OpenClaw Gateway Client SDK           │             │
│  │         (WebSocket + REST HTTP)               │             │
│  └──────────────────────┬───────────────────────┘             │
└─────────────────────────┼───────────────────────────────────────┘
                          │ WebSocket / HTTPS
                          ▼
            ┌─────────────────────────────┐
            │     OpenClaw Gateway          │
            │   (现有 OpenClaw 基础设施)     │
            │                               │
            │  • 用户认证 / Token 管理        │
            │  • 消息路由 / Session 管理       │
            │  • 外网穿透（Tailscale 等）     │
            │  • Plugin 生态接入              │
            └─────────────────────────────┘
```

### 3.2 核心组件

#### 3.2.1 Coordinator Agent（主控 Agent）

> 相当于团队的 PM + Tech Lead，是用户的主要交互界面

**职责：**
- 解析用户意图，拆解任务为子任务图
- 将子任务分发给专业 Agent（Coding/Review/Test/DevOps）
- 追踪子任务状态，收集结果
- 做最终汇总，返回用户
- 维护全局会话上下文

**实现要点：**
- 内置任务分解（Task Decomposition）能力
- 使用 DAG（有向无环图）表示任务依赖关系
- 支持并行分支（parallel）和串行链（chain）
- 异常处理：子 Agent 失败时决定重试、降级或中止

#### 3.2.2 专业 Agent（Specialist Agents）

| Agent | 职责 | 典型工具链 |
|-------|------|-----------|
| Coding Agent | 写代码、改 bug、重构 | 文件系统、Shell、Git |
| Review Agent | Code Review、安全扫描 | AST 分析、LLM 推理 |
| Test Agent | 单元测试、集成测试、报告 | 测试框架、覆盖率工具 |
| DevOps Agent | 构建、部署、监控 | CI/CD API、容器编排 |
| Research Agent | 查文档、搜资料、总结 | Web Search、PDF 读取 |
| Data Agent | 数据处理、分析、可视化 | Python/pandas、图表库 |

**扩展机制：**
- Agent 以**插件**形式注册，支持动态加载
- 每个 Agent 独立进程，拥有独立 LLM 调用预算
- Agent 可选择性启用（按需分配资源）

#### 3.2.3 ZeroMQ 消息总线

**设计：**

```
Topic 规范：
  agent.coordinator.broadcast    → 主控广播（如全局上下文更新）
  agent.<type>.subscribe         → Agent 订阅自身相关消息
  agent.<type>.result            → Agent 结果上报
  agent.<type>.error             → Agent 错误上报
  agent.coordinator.dispatch     → 主控分发任务（Router Pattern）
```

**消息格式（MessagePack）：**
```json
{
  "msg_id": "uuid-v4",
  "from": "coding-agent",
  "to": "coordinator",
  "topic": "agent.coding.result",
  "type": "task_result",
  "payload": {
    "task_id": "task-001",
    "status": "success",
    "output": "...",
    "artifacts": ["file:///tmp/code-snippet.rs"]
  },
  "timestamp": 1743369600
}
```

**优势：**
- in-process（同一机器多线程）延迟 < 1μs
- IPC（多进程）延迟 < 10μs
- 天然支持扇出（fan-out）和扇入（fan-in）

#### 3.2.4 共享上下文存储

**层级：**

```
内存缓存（LRU）
    ↓ miss
SQLite 本地持久化（per-project workspace）
    ↓ sync
OpenClaw Gateway 云端同步（可选）
```

**Schema（SQLite）：**
```sql
CREATE TABLE sessions (
  id TEXT PRIMARY KEY,
  created_at INTEGER,
  updated_at INTEGER,
  context_json TEXT,  -- 全局上下文快照
  metadata TEXT       -- 标签、优先级等
);

CREATE TABLE task_graph (
  id TEXT PRIMARY KEY,
  session_id TEXT,
  status TEXT,        -- pending/running/completed/failed
  dag_json TEXT,      -- DAG 描述
  result_json TEXT,   -- 汇总结果
  FOREIGN KEY (session_id) REFERENCES sessions(id)
);

CREATE TABLE agent_memory (
  agent_id TEXT,
  key TEXT,
  value TEXT,
  updated_at INTEGER,
  PRIMARY KEY (agent_id, key)
);
```

### 3.3 与 OpenClaw Gateway 的对接

#### 3.3.1 连接模型

```
老老 App（作为 Gateway Client）
    │
    ├─ 1 个 WS 连接（主控连接）→ Gateway
    │    • 用户认证（Token）
    │    • 主控消息收发（coordinator ↔ Gateway）
    │    • 订阅个人消息/通知
    │
    └─ N 个 Agent 消息（经由本地 ZeroMQ 聚合后，通过主控连接透传）
```

**关键设计：不走 Agent 直连 Gateway**

所有 Agent 对外通信统一经由 Coordinator 聚合，原因是：
1. 减少 Gateway 连接数（1 vs N）
2. Coordinator 可以做消息过滤、敏感信息脱敏
3. 统一鉴权，Agent 不感知外部网络细节

#### 3.3.2 Gateway API 扩展需求

| API | 方向 | 说明 |
|-----|------|------|
| `session.launch_multi` | Client → Gateway | 启动多 Agent Session，返回 session_id |
| `agent.dispatch` | Client → Gateway | 分发任务到指定 Agent |
| `agent.result_subscribe` | Client → Gateway | 订阅 Agent 结果流（Server-Sent Events） |
| `context.sync` | Bidirectional | 上下文同步（本地 ↔ 云端） |

> 初期可复用现有 `session.start` + `agent.talk` API，MVP 后再扩展

#### 3.3.3 离线支持

- Agent 任务执行优先本地
- 仅需网络的操作（外网搜索、云端 LLM）才需要 Gateway 连接
- 断线时 Agent 继续工作，连线后自动同步结果
- SQLite 本地缓存保障上下文不丢失

---

## 四、多 Agent 协同机制详解

### 4.1 任务分解与 DAG 执行

**示例：用户输入 "帮我写一个用户登录 API，然后写测试，最后部署"**

```
用户输入
    │
    ▼
Coordinator 分解
    │
    ├─→ Coding Agent: 写登录 API  ←─────┐
    │       │                            │ 串行依赖
    │       ▼                            │
    ├─→ Test Agent: 写单元测试  ──────────┤
    │       │                   并行启动  │
    │       ▼                            │
    └─→ DevOps Agent: 部署  ←─────────────┘
```

**DAG 描述格式：**
```json
{
  "tasks": [
    { "id": "task-1", "agent": "coding", "action": "write_login_api", "depends": [] },
    { "id": "task-2", "agent": "test",    "action": "write_tests",    "depends": ["task-1"] },
    { "id": "task-3", "agent": "devops",  "action": "deploy",         "depends": ["task-2"] }
  ],
  "execution": "sequential"
}
```

**并行执行场景（无依赖任务）：**
```json
{
  "tasks": [
    { "id": "task-1", "agent": "coding", "action": "write_user_api",  "depends": [] },
    { "id": "task-2", "agent": "coding", "action": "write_order_api", "depends": [] },
    { "id": "task-3", "agent": "review",  "action": "review_code",    "depends": ["task-1", "task-2"] }
  ],
  "execution": "parallel"
}
```

### 4.2 Agent 间通信协议

**场景 1：Coding Agent 写完代码，主动通知 Review Agent**

```python
# Coding Agent 内部
zmq_pub.send({
    "topic": "agent.review.subscribe",
    "msg": {
        "type": "code_ready",
        "task_id": "task-1",
        "artifacts": [{"type": "file", "path": "/workspace/login.rs"}],
        "summary": "实现了用户登录 API，包含 JWT 验证"
    }
})
```

**场景 2：Review Agent 向 Coordinator 报告结果**

```python
# Review Agent 内部
zmq_pub.send({
    "topic": "agent.coordinator.result",
    "msg": {
        "task_id": "task-review-1",
        "status": "completed",
        "findings": ["L12: 潜在的 SQL 注入风险", "L45: 未处理的异常"],
        "score": 72
    }
})
```

**场景 3：Coordinator 广播上下文更新**

```python
# Coordinator 内部
zmq_pub.send({
    "topic": "agent.coordinator.broadcast",
    "msg": {
        "type": "context_update",
        "key": "current_file",
        "value": "/workspace/login.rs",
        "reason": "Coding Agent 刚创建了该文件"
    }
})
```

### 4.3 上下文共享策略

| 信息类型 | 共享方式 | 说明 |
|---------|---------|------|
| 当前项目结构 | Coordinator 维护，Agent 可读 | 通过 broadcast 同步 |
| 文件内容 | 按需拉取（Agent → FS） | 不主动推送，减少带宽 |
| 中间产物 | Artifacts 路径 | Agent 输出文件路径，供下游 Agent 使用 |
| 决策历史 | SQLite 持久化 | 用于审计和上下文恢复 |
| LLM 对话历史 | 各 Agent 独立持有 | 避免上下文窗口污染 |

---

## 五、实现路径

### 5.1 Windows MVP（目标：第 1-2 个月）

**Phase 1：最小可用原型（1-4 周）**

| 功能 | 说明 |
|------|------|
| Tauri 骨架应用 | 窗口、导航、最小 UI 框架 |
| 单 Agent 通信 | 一个 Coding Agent + Coordinator，通过 ZeroMQ 通信 |
| OpenClaw Gateway 连接 | 复用现有连接，验证通道可用性 |
| 基础 UI | 任务输入框 + Agent 回复展示 + 日志面板 |

**Phase 2：多 Agent 基础（5-8 周）**

| 功能 | 说明 |
|------|------|
| 3 个专业 Agent | Coding + Review + Test Agent |
| ZeroMQ 消息总线 | Pub/Sub + Router，完整消息协议 |
| SQLite 上下文存储 | Session 持久化，支持多 Session |
| DAG 任务执行 | 支持并行/串行任务分发 |
| 结果汇总展示 | 树状任务结果 UI |

### 5.2 Android MVP（目标：第 2-3 个月）

**Phase 1：基础框架（6-10 周）**

| 功能 | 说明 |
|------|------|
| Jetpack Compose 骨架 | 单 Activity + Compose Navigation |
| OpenClaw Gateway SDK 集成 | Android 版 Gateway Client |
| 单 Agent 对话 | 与 Windows 共用同一套 Agent Core（Rust JNI 或纯 Kotlin 重写） |
| 基础 UI | 移动端优化界面 |

**Phase 2：多 Agent 协同（10-14 周）**

| 功能 | 说明 |
|------|------|
| 多 Agent 并行支持 | 与 Windows 相同架构（ZeroMQ → Kotlin Coroutines 桥接） |
| 推送通知 | Agent 任务完成、结果汇总通知 |
| 后台 Agent 服务 | 进程保活，长任务后台执行 |
| 与 Windows 功能对齐 | 3 Agent + DAG + SQLite |

### 5.3 里程碑计划

```
Month 1:  Windows Tauri 骨架 + 单 Agent 对话 MVP
Month 2:  Windows 多 Agent 协同 MVP（DAG + 3 Agent）
Month 3:  Android 骨架 + 单 Agent MVP
Month 4:  Android 多 Agent MVP + 双端功能对齐
Month 5+: 性能优化、插件系统、UI/UX 打磨
          云端同步、团队协作、企业功能
```

---

## 六、源码结构

### 6.1 整体目录

```
laolaoapp/
├── docs/                      # 文档
│   ├── PLAN.md               # 本文档
│   └── ARCHITECTURE.md       # 详细架构文档（后续）
│
├── core/                      # 【核心共享模块】跨平台核心
│   ├── src/
│   │   ├── lib.rs           # Core crate 入口
│   │   ├── coordinator/      # Coordinator Agent
│   │   │   ├── mod.rs
│   │   │   ├── task_dag.rs   # DAG 任务分解
│   │   │   ├── dispatcher.rs # 任务分发器
│   │   │   └── aggregator.rs  # 结果汇总器
│   │   ├── agents/           # 专业 Agent 基类
│   │   │   ├── mod.rs
│   │   │   ├── base.rs       # Agent trait
│   │   │   ├── coding.rs     # Coding Agent
│   │   │   ├── review.rs      # Review Agent
│   │   │   ├── test.rs       # Test Agent
│   │   │   └── devops.rs     # DevOps Agent
│   │   ├── bus/              # ZeroMQ 消息总线
│   │   │   ├── mod.rs
│   │   │   ├── publisher.rs
│   │   │   ├── subscriber.rs
│   │   │   └── router.rs
│   │   ├── storage/          # SQLite 存储层
│   │   │   ├── mod.rs
│   │   │   ├── session.rs
│   │   │   └── context.rs
│   │   ├── gateway/          # OpenClaw Gateway 客户端
│   │   │   ├── mod.rs
│   │   │   ├── ws_client.rs
│   │   │   └── protocol.rs
│   │   └── protocol/         # 统一消息协议
│   │       ├── mod.rs
│   │       └── messages.rs
│   └── Cargo.toml
│
├── clients/                   # 各平台客户端
│   ├── windows/              # Tauri Windows 客户端
│   │   ├── src/
│   │   │   ├── main.rs       # Tauri 入口
│   │   │   ├── lib.rs
│   │   │   ├── ui/           # 窗口 UI（轻量，因为核心逻辑在 core）
│   │   │   │   ├── main_window.rs
│   │   │   │   └── components/
│   │   │   └── tray.rs       # 系统托盘
│   │   ├── icons/
│   │   ├── Cargo.toml
│   │   └── tauri.conf.json
│   │
│   └── android/              # Android 客户端
│       ├── app/
│       │   └── src/main/
│       │       ├── java/com/laolao/app/
│       │       │   ├── MainActivity.kt
│       │       │   ├── ui/   # Compose UI
│       │       │   │   ├── theme/
│       │       │   │   ├── screens/
│       │       │   │   └── components/
│       │       │   ├── agent/  # Android 端 Agent 桥接
│       │       │   ├── service/ # 后台 Agent 服务
│       │       │   └── gateway/ # Gateway SDK 封装
│       │       └── res/
│       ├── build.gradle.kts
│       └── settings.gradle.kts
│
├── shared/                    # 跨平台共享代码（非 Rust）
│   └── protocol/
│       └── messages.fbs      # FlatBuffers Schema（如选用 FB）
│
├── scripts/                   # 开发脚本
│   ├── build-windows.sh
│   ├── build-android.sh
│   └── run-dev.sh
│
├── tests/                     # 集成测试
│   ├── multi_agent_test.rs
│   └── dag_execution_test.rs
│
├── Cargo.toml                # Workspace 根
└── README.md
```

### 6.2 各模块职责边界

```
core/                    → 纯 Rust 核心，零 UI 依赖
  coordinator/           → 调度逻辑，不直接操作网络
  agents/                → Agent 行为定义，不直接操作 UI
  bus/                   → ZeroMQ 封装，与平台无关
  storage/               → SQLite 操作，不感知 UI

clients/windows/         → Tauri 应用，引用 core
  UI 职责：窗口管理、用户输入展示、日志展示
  与 core 通过 Rust API 交互（fn 调用 + 事件回调）

clients/android/        → Kotlin 应用
  Agent 通过 JNI 调用 core（Rust）或纯 Kotlin Agent SDK
  UI 职责：Compose 界面、通知、下拉刷新
```

### 6.3 跨平台共享策略

| 类型 | Windows (Rust) | Android (Kotlin) |
|------|---------------|-----------------|
| Agent Core | Rust Core (`core/`) | JNI 绑定 → 复用同一 Rust Core |
| 消息协议 | MessagePack (Rust) | MessagePack (Kotlin JVM) |
| ZeroMQ | `zmq` crate | JNI 或纯 Kotlin MQTT/Redis PubSub 替代 |
| SQLite | `rusqlite` | `android.database.sqlite` + Room ORM |
| Gateway SDK | `core/gateway/` | `clients/android/app/.../gateway/` |

---

## 七、关键技术难点与应对

### 7.1 ZeroMQ 在 Android 的兼容性

**问题**：ZeroMQ 官方有 Java binding，但 Android NDK 支持不完美

**应对方案**：
1. **MVP 阶段**：Android 不使用 ZeroMQ，改用 **Kotlin Coroutines + Channel** 作为进程内消息总线
2. **多进程场景**：通过 Android AIDL 或 LocalBound Service 通信
3. **长期**：当 Android 需要真正的多进程 Agent 时，再引入 C++ NDK ZeroMQ binding

**本质**：Android MVP 中 Agent 可以共享一个进程（协程并行），ZeroMQ 主要用在 Windows 的多进程场景

### 7.2 LLM 调用成本与隔离

**问题**：多个 Agent 同时调用 LLM 可能超过速率限制或预算

**应对**：
- 每个 Agent 独立 LLM Client 配置（可指向不同 Provider）
- Coordinator 做全局 LLM 预算控制器（令牌桶算法）
- 支持配置每个 Agent 的最大并发数

### 7.3 会话上下文在双端同步

**问题**：用户在 Windows 开始任务，切换到 Android 继续

**应对**：
- 统一 SQLite 存储（可放到云端，如 GitHub Gist 或 OpenClaw Cloud）
- Session ID 统一，双端通过 Gateway 同步上下文增量
- **MVP 阶段**：双端独立工作，暂不强制同步

---

## 八、附录

### 8.1 技术栈总结

| 层级 | 技术 |
|------|------|
| 语言 | Rust（核心）+ Kotlin（Android）+ TypeScript（可选 Tauri UI） |
| 框架 | Tauri v2（Windows）+ Jetpack Compose（Android） |
| 消息总线 | ZeroMQ（Windows）+ Coroutines Channel（Android MVP） |
| 存储 | SQLite（双端）+ 可选云同步 |
| 通信 | WebSocket + JSON-RPC 2.0 + MessagePack |
| LLM | OpenAI / Claude / Gemini（通过 OpenClaw 插件） |
| 构建 | Cargo（Rust）+ Gradle（Android） |

### 8.2 参考资料

- [Tauri v2 文档](https://v2.tauri.app/)
- [ZeroMQ Guide](http://zguide.zeromq.org/)
- [Jetpack Compose 文档](https://developer.android.com/compose)
- [OpenClaw Gateway API](./gateway-api) （待补充）
- [JSON-RPC 2.0 规范](https://www.jsonrpc.org/specification)

### 8.3 术语表

| 术语 | 定义 |
|------|------|
| Coordinator | 主控 Agent，负责任务分解和结果汇总 |
| Specialist Agent | 专业 Agent，如 Coding/Review/Test 等 |
| DAG | 有向无环图（Directed Acyclic Graph），描述任务依赖关系 |
| ZeroMQ | 高性能消息队列库，支持多种消息模式 |
| MessagePack | 高效的二进制序列化格式，比 JSON 更小更快 |

---

*本文档版本：v0.1.0 | 创建日期：2026-03-31 | 维护者：R&D Team*
