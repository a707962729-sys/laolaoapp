//! laolao_core — Rust 核心 crate
//!
//! 提供 Agent trait、Coordinator 主控、ZeroMQ 消息总线封装。

pub mod agent;
pub mod coordinator;
pub mod message_bus;

pub use agent::{Agent, AgentType, MockAgent, Task, TaskResult};
pub use coordinator::Coordinator;
pub use message_bus::MessageBus;
