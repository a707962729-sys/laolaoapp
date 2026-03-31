//! laolao-windows — Tauri v2 Windows 客户端库

use laolao_core::{AgentType, Coordinator, Task};
use serde::{Deserialize, Serialize};
use tauri::State;

/// Application state shared across Tauri commands
pub struct AppState {
    pub coordinator: Coordinator,
}

/// Status of a single agent
#[derive(Debug, Serialize, Deserialize)]
pub struct AgentStatus {
    pub agent_type: String,
    pub status: String,
}

/// Result of task execution
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TaskResultDto {
    pub task_id: String,
    pub success: bool,
    pub output: String,
    pub error: Option<String>,
}

/// Task input from the UI
#[derive(Debug, Clone, Deserialize)]
pub struct TaskInput {
    pub id: String,
    pub agent_type: String,
    pub prompt: String,
    pub dependencies: Vec<String>,
}

impl TaskInput {
    fn to_task(&self) -> Task {
        Task {
            id: self.id.clone(),
            agent_type: match self.agent_type.to_lowercase().as_str() {
                "coding" => AgentType::Coding,
                "review" => AgentType::Review,
                "test" => AgentType::Test,
                "devops" => AgentType::DevOps,
                _ => AgentType::Coding,
            },
            prompt: self.prompt.clone(),
            dependencies: self.dependencies.clone(),
        }
    }
}

/// Execute tasks via the Coordinator
#[tauri::command]
async fn execute_tasks(
    state: State<'_, AppState>,
    tasks: Vec<TaskInput>,
) -> Result<Vec<TaskResultDto>, String> {
    let tasks: Vec<Task> = tasks.into_iter().map(|t| t.to_task()).collect();
    let results: Vec<laolao_core::TaskResult> = state
        .coordinator
        .execute(tasks)
        .await
        .map_err(|e: anyhow::Error| e.to_string())?;
    Ok(results
        .into_iter()
        .map(|r| TaskResultDto {
            task_id: r.task_id,
            success: r.success,
            output: r.output,
            error: r.error,
        })
        .collect())
}

/// Get status of all agents
#[tauri::command]
fn get_agent_status(state: State<'_, AppState>) -> Vec<AgentStatus> {
    use std::collections::HashMap;
    let map: HashMap<AgentType, &str> = state.coordinator.agent_status();
    map.into_iter()
        .map(|pair: (AgentType, &str)| {
            let (at, s) = pair;
            AgentStatus {
                agent_type: at.to_string(),
                status: s.to_string(),
            }
        })
        .collect()
}

/// Health check
#[tauri::command]
fn ping() -> String {
    "pong".to_string()
}

/// Build and run the Tauri application
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let app_state = AppState {
        coordinator: laolao_core::Coordinator::new(),
    };

    tauri::Builder::default()
        .plugin(tauri_plugin_shell::init())
        .manage(app_state)
        .invoke_handler(tauri::generate_handler![
            execute_tasks,
            get_agent_status,
            ping,
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
