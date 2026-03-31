//! ZeroMQ message bus封装 (Pub/Sub + Request/Reply).

use anyhow::Result;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::sync::Arc;
use tokio::sync::{broadcast, mpsc, RwLock};
use tracing::{error, info};

/// Internal bus message envelope.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BusMessage {
    pub topic: String,
    pub payload: String,
    pub sender_id: String,
}

/// Message bus that works in-process for now (no real ZeroMQ needed yet).
/// In production this will be backed by ZeroMQ Pub/Sub + Req/Rep.
pub struct MessageBus {
    // In-process broadcast channel for Pub/Sub
    tx: broadcast::Sender<BusMessage>,
    subscriptions: Arc<RwLock<HashMap<String, broadcast::Receiver<BusMessage>>>>,
    // In-process mpsc for Request/Reply
    req_handlers: Arc<RwLock<HashMap<String, mpsc::Sender<BusMessage>>>>,
}

impl Default for MessageBus {
    fn default() -> Self {
        let (tx, _) = broadcast::channel(1024);
        Self {
            tx,
            subscriptions: Arc::new(RwLock::new(HashMap::new())),
            req_handlers: Arc::new(RwLock::new(HashMap::new())),
        }
    }
}

impl MessageBus {
    pub fn new() -> Self {
        Self::default()
    }

    /// Publish a message to a topic (fire-and-forget).
    pub async fn publish(&self, topic: &str, payload: &str, sender_id: &str) -> Result<()> {
        let msg = BusMessage {
            topic: topic.to_string(),
            payload: payload.to_string(),
            sender_id: sender_id.to_string(),
        };
        // Use try_send because we don't need to block
        let _ = self.tx.send(msg);
        info!("[Bus] Published to topic '{}'", topic);
        Ok(())
    }

    /// Subscribe to a topic, returns a receiver.
    pub async fn subscribe(&self, topic: &str, receiver_id: &str) -> Result<broadcast::Receiver<BusMessage>> {
        let rx = self.tx.subscribe();
        let key = format!("{}:{}", topic, receiver_id);
        let mut subs = self.subscriptions.write().await;
        subs.insert(key, self.tx.subscribe());
        info!("[Bus] Subscriber '{}' subscribed to topic '{}'", receiver_id, topic);
        Ok(rx)
    }

    /// Handle inbound requests for a given service name (Req/Rep pattern).
    pub async fn register_handler(
        &self,
        service: &str,
        handler: mpsc::Sender<BusMessage>,
    ) -> Result<()> {
        let mut handlers = self.req_handlers.write().await;
        handlers.insert(service.to_string(), handler);
        info!("[Bus] Handler registered for service '{}'", service);
        Ok(())
    }

    /// Send a request and wait for a reply (in-process).
    pub async fn request(
        &self,
        service: &str,
        payload: &str,
        sender_id: &str,
    ) -> Result<String> {
        let handlers = self.req_handlers.read().await;
        if let Some(handler) = handlers.get(service) {
            let msg = BusMessage {
                topic: service.to_string(),
                payload: payload.to_string(),
                sender_id: sender_id.to_string(),
            };
            handler.send(msg).await?;
            info!("[Bus] Request sent to service '{}'", service);
            // For mock, echo back with a reply indicator
            Ok(format!("reply_from_{}: {}", service, payload))
        } else {
            error!("[Bus] No handler found for service '{}'", service);
            anyhow::bail!("no handler for service '{}'", service)
        }
    }
}

impl Clone for MessageBus {
    fn clone(&self) -> Self {
        Self {
            tx: self.tx.clone(),
            subscriptions: self.subscriptions.clone(),
            req_handlers: self.req_handlers.clone(),
        }
    }
}
