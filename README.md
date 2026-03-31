# laolaoapp

Multi-agent coding assistant — Coordinator + Agent DAG execution framework.

## Project Structure

```
laolaoapp/
├── core/                    # Rust core crate
│   ├── src/
│   │   ├── lib.rs           # Public exports
│   │   ├── agent.rs         # Agent trait + MockAgent
│   │   ├── coordinator.rs   # Coordinator (DAG executor)
│   │   └── message_bus.rs   # ZeroMQ message bus (in-process mock)
│   └── Cargo.toml
├── clients/
│   └── windows/              # Tauri v2 Windows client
│       ├── src/
│       │   └── index.html   # Minimal UI (task input + results)
│       └── src-tauri/
│           ├── src/
│           │   ├── main.rs
│           │   └── lib.rs    # Tauri commands → Coordinator
│           ├── Cargo.toml
│           └── tauri.conf.json
└── docs/                    # Design docs
```

## Build

```bash
# Core
cd core && cargo build

# Tauri client
cd clients/windows/src-tauri
cargo-tauri build --debug
```

## Architecture

- **Agent trait**: Coding / Review / Test / DevOps agents all implement `Agent`
- **Coordinator**: Topological sort (Kahn's algorithm) + parallel execution when deps allow
- **MessageBus**: In-process Pub/Sub + Request/Reply channels (ZeroMQ-ready)
- **Tauri**: Rust backend exposes `execute_tasks`, `get_agent_status`, `ping` via IPC

## Tech Stack

- Rust (2021 edition) + tokio async runtime
- Tauri v2 (WebView2 on Windows)
- ZeroMQ (zeromq crate) — in-process mock for skeleton, real transport later
