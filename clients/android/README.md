# Android Client — laolaoapp

Kotlin + Jetpack Compose 移动端骨架，复用 `core/` Rust 核心逻辑。

## ✅ 交付状态

**骨架阶段完成** — `assembleDebug` 编译通过，APK 已生成。

```
app/build/outputs/apk/debug/app-debug.apk  (17.3 MB)
```

## 项目结构

```
clients/android/
├── app/                         ← Android 应用模块 ✅
│   └── src/main/
│       ├── java/com/laolao/app/
│       │   ├── MainActivity.kt           入口 ✅
│       │   ├── Models.kt                  数据模型（镜像 core/src/agent.rs）✅
│       │   ├── ui/
│       │   │   ├── theme/                 主题（暗色，与 Windows 桌面端对齐）✅
│       │   │   └── screens/
│       │   │       └── MainScreen.kt      主界面（任务输入 + Agent 状态 + 结果）✅
│       │   ├── agent/
│       │   │   ├── AgentRegistry.kt       Agent 注册表 ✅
│       │   │   └── MessageBusClient.kt   消息总线客户端（Mock）✅
│       │   └── gateway/
│       │       └── GatewayClient.kt       OpenClaw Gateway WebSocket ✅
│       └── res/
├── core-binding/                ← Rust core JNI 存根（骨架阶段）
├── gradle/wrapper/              Gradle Wrapper ✅
├── bootstrap.sh / bootstrap.bat ✅
├── build.gradle.kts             ✅
├── settings.gradle.kts          ✅
├── gradle.properties            ✅
└── local.properties             ✅（已配置本机 SDK）
```

## 技术栈

| 组件 | 技术 |
|------|------|
| UI | Jetpack Compose (Material 3) |
| 异步 | Kotlin Coroutines + Flow |
| WebSocket | OkHttp |
| HTTP | Ktor |
| 消息总线 | 本地 Mock（生产：JeroMQ） |
| 序列化 | kotlinx.serialization |
| Rust JNI | jni crate + Android NDK（存根） |

## 快速开始

### 首次引导（无 Gradle/JDK）

```bash
cd clients/android
./bootstrap.sh   # 自动下载 Gradle 8.7 + OpenJDK 17
```

### 已有 Gradle/JDK

```bash
export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
./gradlew assembleDebug
```

### 安装 APK

```bash
./gradlew installDebug
# 或
adb install app/build/outputs/apk/debug/app-debug.apk
```

## 架构

### UI 层
- `MainScreen`: 三栏布局（侧边栏 Agent 列表 + 任务输入 + 结果日志）
- 暗色主题，与 Windows 桌面端视觉一致
- 4 个 Agent 卡片：Coding / Review / Test / DevOps

### Gateway 层（WebSocket）
- `GatewayClient` → OkHttp WebSocket → OpenClaw Gateway
- 协议：JSON-RPC 2.0
- 自动重连（指数退避，最多 5 次）
- 骨架阶段：Mock 任务处理器，不依赖真实 Gateway

### MessageBus 层
- `MessageBusClient`：本地 Mock（in-process）
- 模拟 Pub/Sub + Req/Rep 模式
- 生产路径：接入 [JeroMQ](https://github.com/zeromq/jeromq)（纯 Java ZeroMQ）

## 与 Windows 端对齐

| 组件 | Windows | Android |
|------|---------|---------|
| Agent 状态 | `get_agent_status` | `GatewayClient.getAgentStatus()` |
| 任务执行 | `execute_tasks` | `GatewayClient.executeTasks()` |
| 消息总线 | ZeroMQ | MessageBusClient（Mock） |
| 协议 | JSON-RPC 2.0 | JSON-RPC 2.0 |
| 数据模型 | `core/src/agent.rs` | `Models.kt` |

## 踩坑记录

### ✅ 已解决

- **Gradle Wrapper bootstrap**：无系统 Gradle 时，`bootstrap.sh` 自动下载
- **Android SDK 检测**：`local.properties` 正确配置 `sdk.dir`
- **Kotlin Serialization**：使用 `serializer<T>()` + `JsonHelper.json`
- **AgentType 序列化**：自定义 `AgentTypeSerializer`（lowercase JSON 格式）
- **Kotlin 1.9 `entries`**：使用 `AgentType.values()` 替代

### ⚠️ 待解决（生产阶段）

- **ZeroMQ JNI**：原生 ZeroMQ 依赖 libsodium 等，骨架阶段用 Mock
  - 解法：生产接入 JeroMQ（纯 Java，无 native 依赖）
- **Rust JNI 绑定**：`core-binding/` 为存根，JNI 实现待开发
  - 需要：Android NDK + `rustup target add aarch64-linux-android`

## 下一阶段

- [ ] 接入 JeroMQ 实现真正的 ZeroMQ 消息总线
- [ ] 完成 Rust JNI 绑定（`core/` 作为 Cargo 依赖）
- [ ] 配置 Android NDK 并运行 `build_rust.sh`
- [ ] 端到端测试：Android → Gateway → Windows Rust core
- [ ] 单元测试和 UI 自动化测试
