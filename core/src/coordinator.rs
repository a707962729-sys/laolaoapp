//! Coordinator Agent — 主控，负责任务分发（DAG）和结果汇总。

use crate::agent::{Agent, AgentType, MockAgent, Task, TaskResult};
use crate::message_bus::MessageBus;
use anyhow::{bail, Result};
use std::collections::HashMap;
use tracing::info;

/// DAG task node with execution state.
#[derive(Debug, Clone)]
struct TaskNode {
    task: Task,
    state: TaskState,
    result: Option<TaskResult>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum TaskState {
    Pending,
    Running,
    Done,
    Failed,
}

/// Coordinator responsible for orchestrating all agents via DAG execution.
pub struct Coordinator {
    agents: HashMap<AgentType, Box<dyn Agent>>,
    bus: MessageBus,
}

impl Coordinator {
    pub fn new() -> Self {
        let bus = MessageBus::new();
        let mut agents: HashMap<AgentType, Box<dyn Agent>> = HashMap::new();
        agents.insert(AgentType::Coding, Box::new(MockAgent::new(AgentType::Coding)));
        agents.insert(AgentType::Review, Box::new(MockAgent::new(AgentType::Review)));
        agents.insert(AgentType::Test, Box::new(MockAgent::new(AgentType::Test)));
        agents.insert(AgentType::DevOps, Box::new(MockAgent::new(AgentType::DevOps)));
        Self { agents, bus }
    }

    /// Execute a batch of tasks respecting dependency DAG ordering.
    pub async fn execute(&self, tasks: Vec<Task>) -> Result<Vec<TaskResult>> {
        let mut nodes: HashMap<String, TaskNode> = tasks
            .into_iter()
            .map(|t| {
                (
                    t.id.clone(),
                    TaskNode {
                        task: t,
                        state: TaskState::Pending,
                        result: None,
                    },
                )
            })
            .collect();

        // in_degree: how many unresolved dependencies each task has
        let mut in_degree: HashMap<String, usize> = HashMap::new();
        for id in nodes.keys() {
            in_degree.insert(id.clone(), 0);
        }
        for node in nodes.values() {
            for dep in &node.task.dependencies {
                if let Some(cnt) = in_degree.get_mut(dep) {
                    *cnt += 1;
                }
            }
        }

        // Kahn's algorithm — queue holds tasks with 0 remaining dependencies
        let mut queue: Vec<String> = in_degree
            .iter()
            .filter(|(_, d)| **d == 0)
            .map(|(id, _)| id.clone())
            .collect();

        let mut results: Vec<TaskResult> = Vec::new();

        while let Some(id) = queue.pop() {
            // Check deps are satisfied (done outside the mutable borrow block)
            let deps_done = {
                let node = nodes.get(&id).unwrap();
                node.task.dependencies.iter().all(|dep| {
                    nodes.get(dep).map(|n| n.state == TaskState::Done).unwrap_or(false)
                })
            };

            if !deps_done {
                // re-enqueue at end; will be picked up again once deps complete
                queue.push(id);
                continue;
            }

            // Extract task data before mutating
            let (task_clone, agent_type) = {
                let node = nodes.get_mut(&id).unwrap();
                node.state = TaskState::Running;
                info!(
                    "[Coordinator] Running task '{}' (type: {})",
                    id, node.task.agent_type
                );
                let _ = self.bus.publish("task.start", &id, "coordinator").await;
                (node.task.clone(), node.task.agent_type)
            };

            // Call agent (immutable borrow of self only)
            let result = if let Some(agent) = self.agents.get(&agent_type) {
                agent.process(task_clone).await.unwrap_or_else(|e| TaskResult {
                    task_id: id.clone(),
                    success: false,
                    output: String::new(),
                    error: Some(e.to_string()),
                })
            } else {
                TaskResult {
                    task_id: id.clone(),
                    success: false,
                    output: String::new(),
                    error: Some(format!("No agent for type {:?}", agent_type)),
                }
            };

            // Write result back (separate mutable borrow)
            {
                let node = nodes.get_mut(&id).unwrap();
                node.state = if result.success {
                    TaskState::Done
                } else {
                    TaskState::Failed
                };
                node.result = Some(result.clone());
            }
            results.push(result.clone());

            let _ = self
                .bus
                .publish(
                    "task.done",
                    &serde_json::to_string(&result).unwrap_or_default(),
                    "coordinator",
                )
                .await;

            // Decrement in-degree of dependents
            for (other_id, other_node) in &mut nodes {
                if other_node.task.dependencies.contains(&id) {
                    if let Some(cnt) = in_degree.get_mut(other_id) {
                        *cnt = cnt.saturating_sub(1);
                        if *cnt == 0 {
                            queue.push(other_id.clone());
                        }
                    }
                }
            }
        }

        // Check for cycles / unresolved tasks
        let pending: Vec<_> = nodes
            .values()
            .filter(|n| n.state == TaskState::Pending)
            .collect();
        if !pending.is_empty() {
            bail!("DAG cycle detected or unresolved dependencies");
        }

        Ok(results)
    }

    /// Returns a summary status of all agents.
    pub fn agent_status(&self) -> HashMap<AgentType, &'static str> {
        let mut status = HashMap::new();
        for (at, _) in &self.agents {
            status.insert(*at, "ready");
        }
        status
    }
}

impl Default for Coordinator {
    fn default() -> Self {
        Self::new()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn test_linear_dag() {
        let coord = Coordinator::new();
        let tasks = vec![
            Task {
                id: "1".into(),
                agent_type: AgentType::Coding,
                prompt: "Write function".into(),
                dependencies: vec![],
            },
            Task {
                id: "2".into(),
                agent_type: AgentType::Test,
                prompt: "Test function".into(),
                dependencies: vec!["1".into()],
            },
        ];
        let results = coord.execute(tasks).await.unwrap();
        assert_eq!(results.len(), 2);
        assert!(results[0].success);
        assert!(results[1].success);
    }
}
