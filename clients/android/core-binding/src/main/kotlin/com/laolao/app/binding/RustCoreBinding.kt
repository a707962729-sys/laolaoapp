package com.laolao.app.binding

import kotlinx.cinterop.*
import platform.dlfcn.dlopen
import platform.dlfcn.dlsym

/**
 * JNI bindings for the Rust laolao_core crate.
 *
 * This file provides Kotlin wrappers around the native Rust functions
 * exported by librust_core_binding.so (which in turn links librust_core.a).
 *
 * The Rust core exposes:
 * - laolao_core_version() -> String
 * - laolao_process_task_json(json: String) -> String (JSON TaskResult)
 * - laolao_get_agent_status_json() -> String (JSON array of AgentStatus)
 *
 * Build:
 *   The Rust core is cross-compiled via build_rust.sh (called by CMakeLists.txt)
 *   and linked into this .so as a static archive.
 *
 * Thread safety:
 *   The Rust core uses tokio and is thread-safe (Send + Sync bounds on Agent trait).
 *   All FFI calls must happen on the same thread (enforced by Android JNI rules for
 *   the initial call; any additional threads must call AttachCurrentThread).
 *
 *   Kotlin coroutines that call into Rust MUST be running on the appropriate
 *   JNI-attached thread. Use Dispatchers.IO for FFI calls.
 *
 * @see build_rust.sh — builds the Rust core for Android targets
 */
object RustCoreBinding {

    private const val LIB_NAME = "rust_core_binding"
    private var loaded = false
    private var loadError: String? = null

    init {
        try {
            System.loadLibrary(LIB_NAME)
            loaded = true
        } catch (e: UnsatisfiedLinkError) {
            loadError = e.message
            // Not fatal — the skeleton can run without the native lib
        }
    }

    /**
     * Returns the Rust core version string, or "unavailable" if not loaded.
     */
    fun version(): String {
        return if (!loaded) {
            "unavailable: $loadError"
        } else {
            nativeVersion() ?: "unknown"
        }
    }

    /**
     * Process a single task JSON string and return a TaskResult JSON string.
     * Must be called from a JNI-attached thread (use with Dispatchers.IO).
     *
     * @param taskJson JSON string of a Task struct
     * @return JSON string of a TaskResult, or an error JSON object
     */
    fun processTaskJson(taskJson: String): String {
        checkLoaded()
        return nativeProcessTask(taskJson)
    }

    /**
     * Get the current agent statuses as a JSON array.
     */
    fun getAgentStatusJson(): String {
        checkLoaded()
        return nativeGetAgentStatus() ?: "[]"
    }

    private fun checkLoaded() {
        if (!loaded) {
            throw IllegalStateException("Rust core not loaded: $loadError")
        }
    }

    // ── Native method declarations ────────────────────────────────────────────

    /**
     * Returns the core version string from Rust.
     * Returns null if the function is not exported by the Rust lib.
     */
    private external fun nativeVersion(): String?

    /**
     * Process a task JSON string and return a TaskResult JSON string.
     * Mirrors: Coordinator::execute_task_json in core/src/coordinator.rs
     */
    private external fun nativeProcessTask(taskJson: String): String

    /**
     * Get agent statuses as JSON.
     */
    private external fun nativeGetAgentStatus(): String?

    // ── NativeInit: called once when the library is loaded ────────────────────
    // Placeholder for future initialization (e.g., setting up tokio runtime)
    // The Rust lib should export: void laolao_core_init(void)
}

// ── JNI_OnLoad ────────────────────────────────────────────────────────────────
/*
 * The Rust side should define:
 *
 * #[no_mangle]
 * pub extern "C" fn Java_com_laolao_app_binding_RustCoreBinding_nativeVersion(
 *     env: JNIEnv, _class: jclass
 * ) -> jstring { ... }
 *
 * #[no_mangle]
 * pub extern "C" fn Java_com_laolao_app_binding_RustCoreBinding_nativeProcessTask(
 *     env: JNIEnv, _class: jclass, task_json: jstring
 * ) -> jstring { ... }
 */
