//! Agent trait definitions for all agent types.

use anyhow::Result;
use serde::{Deserialize, Serialize};
use std::fmt::Debug;
use std::pin::Pin;

/// Represents a unit of work to be performed by an agent.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Task {
    pub id: String,
    pub agent_type: AgentType,
    pub prompt: String,
    pub dependencies: Vec<String>,
}

/// Agent types supported by the system.
#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Hash)]
#[serde(rename_all = "lowercase")]
pub enum AgentType {
    Coding,
    Review,
    Test,
    DevOps,
}

impl std::fmt::Display for AgentType {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            AgentType::Coding => write!(f, "coding"),
            AgentType::Review => write!(f, "review"),
            AgentType::Test => write!(f, "test"),
            AgentType::DevOps => write!(f, "devops"),
        }
    }
}

/// Result returned after an agent completes a task.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TaskResult {
    pub task_id: String,
    pub success: bool,
    pub output: String,
    pub error: Option<String>,
}

/// The `Agent` trait must be implemented by all agent types.
/// Each agent processes tasks and returns results.
pub trait Agent: Send + Sync {
    /// Returns the type of this agent.
    fn agent_type(&self) -> AgentType;

    /// Processes a task and returns the result.
    fn process(&self, task: Task) -> Pin<Box<dyn std::future::Future<Output = Result<TaskResult>> + Send>>;
}

// Implement a mock agent for testing/skeleton purposes.
pub struct MockAgent {
    agent_type: AgentType,
}

impl MockAgent {
    pub fn new(agent_type: AgentType) -> Self {
        Self { agent_type }
    }
}

impl Agent for MockAgent {
    fn agent_type(&self) -> AgentType {
        self.agent_type
    }

    fn process(&self, task: Task) -> Pin<Box<dyn std::future::Future<Output = Result<TaskResult>> + Send>> {
        let agent_type = self.agent_type;
        Box::pin(async move {
            // Simulate work
            tokio::time::sleep(tokio::time::Duration::from_millis(100)).await;
            Ok(TaskResult {
                task_id: task.id,
                success: true,
                output: format!("Mock {} agent processed: {}", agent_type, task.prompt),
                error: None,
            })
        })
    }
}
