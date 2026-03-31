//! Rust core-binding source for Android JNI.
//!
//! This file is the Rust half of the JNI bridge. It exports C functions
//! that are called from Kotlin via the `#[jni]` attribute or manual JNI.
//!
//! Build NOTE:
//! This module is NOT part of the main `core/` crate — it's a separate
//! Android-specific binding crate. To include the core logic, either:
//!   1. Add `core/` as a Cargo dependency via path = "../../../../core"
//!   2. Or publish `core` to a registry and depend on it normally.
//!
//! We use method 1 for development simplicity.

use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::{jstring, jboolean};

// Since this is compiled standalone for Android, we re-export core types.
// In a real build, this crate would depend on: laolao_core = { path = "..." }
//
// For the skeleton, we define the JNI signatures and return mock values.

/// JNI: Java_com_laolao_app_binding_RustCoreBinding_nativeVersion
#[no_mangle]
pub extern "C" fn Java_com_laolao_app_binding_RustCoreBinding_nativeVersion(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let version = "laolao_core (Android JNI) v0.1.0";
    match env.new_string(version) {
        Ok(jstr) => jstr.into_raw(),
        Err(e) => {
            let _ = env.throw_new("java/lang/RuntimeException", format!("JNI error: {}", e));
            std::ptr::null_mut()
        }
    }
}

/// JNI: Java_com_laolao_app_binding_RustCoreBinding_nativeProcessTask
/// Takes a JSON Task string, processes it, returns a JSON TaskResult string.
/// Currently a stub — replace body with real laolao_core Coordinator call.
#[no_mangle]
pub extern "C" fn Java_com_laolao_app_binding_RustCoreBinding_nativeProcessTask(
    env: JNIEnv,
    _class: JClass,
    task_json: JString,
) -> jstring {
    let task_str = match env.get_string(task_json) {
        Ok(s) => s.into(),
        Err(e) => {
            let _ = env.throw_new("java/lang/IllegalArgumentException", format!("Bad string: {}", e));
            return std::ptr::null_mut();
        }
    };

    // TODO: Replace with real laolao_core dispatch:
    // let result = coordinator.execute_task_json(&task_str);
    let result = format!(
        r#"{{"task_id":"mock","success":true,"output":"[Rust JNI] Processed: {}","error":null}}"#,
        task_str
    );

    match env.new_string(&result) {
        Ok(jstr) => jstr.into_raw(),
        Err(e) => {
            let _ = env.throw_new("java/lang/RuntimeException", format!("JNI error: {}", e));
            std::ptr::null_mut()
        }
    }
}

/// JNI: Java_com_laolao_app_binding_RustCoreBinding_nativeGetAgentStatus
#[no_mangle]
pub extern "C" fn Java_com_laolao_app_binding_RustCoreBinding_nativeGetAgentStatus(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    // TODO: Replace with real agent registry from laolao_core
    let status = r#"[
        {"agent_type":"coding","status":"idle"},
        {"agent_type":"review","status":"idle"},
        {"agent_type":"test","status":"idle"},
        {"agent_type":"devops","status":"idle"}
    ]"#;

    match env.new_string(status) {
        Ok(jstr) => jstr.into_raw(),
        Err(e) => {
            let _ = env.throw_new("java/lang/RuntimeException", format!("JNI error: {}", e));
            std::ptr::null_mut()
        }
    }
}
