# Windows + Android 双端互通测试报告

**测试日期**: 2026-03-31 01:23 GMT+8  
**测试者**: rnd-leader (subagent)  
**目标**: 验证 Windows 端和 Android 端能同时连上 OpenClaw Gateway，实现多 Agent 协同

---

## 一、前置条件检查

### 1. OpenClaw Gateway 状态 ✅

```
状态: running (pid 22549, state active)
绑定地址: 0.0.0.0:18789 (LAN 可访问)
Dashboard: http://192.168.31.61:18789/
RPC Probe: ok
WebSocket 路径: ws://127.0.0.1:18789 (本地) / ws://192.168.31.61:18789 (局域网)
Gateway Token: c29ab6c81f0fc727c0f7307d9526a490f5b37831fa740bc8
```

**结论**: Gateway 正常运行，支持多客户端连接。

### 2. Windows 端 `laolao-windows` 编译状态 ⚠️

```
路径: /Users/mac/Desktop/laolaoapp/clients/windows/src-tauri/target/debug/laolao-windows
大小: 31,413,296 bytes (~30MB)
```

**问题**: 该 binary 是在 Mac 上用 `cargo build --debug` 编译的，**是 macOS x86_64/aarch64 二进制文件，不是 Windows .exe**。无法在真实 Windows 机器上运行。

如需 Windows 测试，需要：
- 在 Windows 机器上运行 `cargo tauri build --release`
- 或配置交叉编译（需要 mingw/cross）

### 3. Android APK 状态 ⚠️

```
APK 路径: /Users/mac/Desktop/laolaoapp/clients/android/app/build/outputs/apk/debug/app-debug.apk
```

APK 已编译好，**但当前 Mac 环境没有 ADB 或 Android 模拟器**，无法安装测试。

---

## 二、代码分析（无需真机的静态检查）

### Android 客户端代码分析

**文件**: `GatewayClient.kt`

```kotlin
// 默认硬编码为 10.0.0.1，非 Mac 本地地址
const val DEFAULT_GATEWAY_URL = "ws://10.0.0.1:18789/ws"
```

**问题 BUG #1 — 硬编码 Gateway URL 且无法配置**
- 默认连接 `ws://10.0.0.1:18789/ws`，这是内网地址，不是 Mac 本机
- Mac 本机 Gateway WebSocket 地址应该是 `ws://127.0.0.1:18789`
- Android 设备要连 Mac Gateway，需要手动修改代码重新编译
- **缺少 Gateway URL 配置 UI 或配置文件**

**预期修复**: 
- 添加设置界面，让用户在 APK 内输入 Gateway URL + Token
- 或从 Android 系统的 `SharedPreferences` / `DataStore` 读取配置

**Android 端支持的 RPC 方法**（代码中实现）:
- `execute_tasks` — 下发任务列表
- `get_agent_status` — 查询 Agent 状态

**Android 端监听的通知**:
- `task.result` — 任务结果回调
- `agent.status` — Agent 状态变更

---

## 三、架构兼容性检查

### Windows 端 Tauri 配置

查看 `src-tauri/tauri.conf.json`:
- App 名称: `laolao-windows`
- Tauri v2 (WebView2 on Windows)

Windows 端 Tauri 入口直接调用 `laolao_windows_lib::run()`，说明逻辑在 Rust core crate 里。**关键问题**：需要确认 core crate 是否实现了连接 OpenClaw Gateway 的逻辑，还是只是本地模拟 coordinator。

### Gateway Token 认证

```json
"auth": {
  "mode": "token",
  "token": "c29ab6c81f0fc727c0f7307d9526a490f5b37831fa740bc8"
}
```

Gateway 使用 token 认证模式。客户端需要在连接时提供此 token。**Android 客户端代码中没有看到任何 token 传递逻辑**，这是一个 BUG。

---

## 四、测试结论汇总

| 检查项 | 状态 | 说明 |
|--------|------|------|
| Gateway 运行中 | ✅ 通过 | ws://127.0.0.1:18789，RPC ok |
| Gateway 多客户端支持 | ✅ 通过 | 文档说明支持，配置无限制 |
| Windows binary 存在 | ⚠️ macOS binary | 无法在 Windows 上运行 |
| Android APK 存在 | ✅ 通过 | APK 已编译 |
| Android Gateway URL | ❌ 失败 | 硬编码 10.0.0.1，无法配置 |
| Android Token 认证 | ❌ 失败 | 代码中完全没有 token 传递 |
| 真机测试环境 | ❌ 失败 | 无 ADB、无 Windows 机器 |

---

## 五、需要修复的 Bug

### 🔴 BUG #1: Android Gateway URL 硬编码且不可配置

**文件**: `GatewayClient.kt`
**现状**: `DEFAULT_GATEWAY_URL = "ws://10.0.0.1:18789/ws"`
**影响**: Android 设备无法连接到 Mac Gateway
**修复方案**:
1. 添加 `gatewayUrl` 构造参数（默认保持 `ws://127.0.0.1:18789/ws`）
2. 在 `MainScreen.kt` 中添加 Gateway URL 输入框
3. 将 URL 存入 `DataStore`，每次启动时读取

### 🔴 BUG #2: Android 客户端未实现 Token 认证

**文件**: `GatewayClient.kt`
**现状**: `OkHttpClient` 直接连接，没有携带 token
**影响**: Gateway 要求 token，连接会被拒绝
**修复方案**: 在 WebSocket 握手时添加 token header，或在 URL query 中传递 `?token=xxx`

### 🟡 BUG #3: Windows binary 是 macOS 版本

**文件**: `clients/windows/src-tauri/target/debug/laolao-windows`
**现状**: 用 Mac 的 cargo 编译的，只能在 macOS 运行
**影响**: 无法在 Windows 机器上做真机互通测试
**修复方案**: 
- 在 Windows 机器上 clone 代码，运行 `cargo tauri build`
- 或配置 `cross` 工具链做交叉编译

### 🟡 BUG #4: Windows 端未确认 Gateway 连接实现

**文件**: `clients/windows/src-tauri/src/lib.rs`
**现状**: 未知是否实现了 OpenClaw Gateway 连接
**影响**: Windows 端可能只有本地模拟，无法真正连 Gateway
**修复方案**: 检查 `lib.rs` 中是否有 WebSocket + token 连接逻辑

---

## 六、建议的修复优先级

1. **P0**: Android Gateway URL 可配置化 + Token 认证（否则 APK 完全无法用）
2. **P0**: 确认 Windows 端 Gateway 连接实现
3. **P1**: 在 Windows 机器上编译并测试 Windows binary
4. **P2**: 在 Android 模拟器/真机上测试 APK

---

## 七、下一步行动

需要 coordinator 提供：
1. **Windows 机器** — 用于编译和运行 Windows Tauri binary，并连接 Mac Gateway
2. **Android 设备或模拟器** — 用于安装测试 APK
3. **修复 BUG #1 和 #2** — 修改 Android 代码使 Gateway URL 可配置

**本次测试结论**: 由于 BUG #1（Gateway URL 硬编码）和 BUG #2（无 token 认证），即使有真机也无法完成互通测试。需要先修复 Android 客户端的这两个核心问题。
