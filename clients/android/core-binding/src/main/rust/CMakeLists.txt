cmake_minimum_required(VERSION 3.22.1)

# rust_core JNI binding library
project("rust_core_binding")

# Point to the laolaoapp root (one level up from clients/android/)
# The Rust core is at: ../../core/
set(CORE_MANIFEST_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../core)

# Cargo.toml for the core crate
set(CARGO_TOML ${CORE_MANIFEST_DIR}/Cargo.toml)

# Build script: compiles Rust core to static lib
# and links it into the final .so
add_custom_command(
    OUTPUT ${CMAKE_BINARY_DIR}/librust_core.a
    COMMAND ${CMAKE_CURRENT_SOURCE_DIR}/build_rust.sh ${CORE_MANIFEST_DIR} ${CMAKE_BINARY_DIR}
    DEPENDS ${CARGO_TOML}
    COMMENT "Building Rust core crate"
    VERBATIM
)

add_library(rust_core_binding SHARED
    src/main/kotlin/com/laolao/app/binding/RustCoreBinding.kt
)

target_include_directories(rust_core_binding PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/kotlin
)

add_dependencies(rust_core_binding rust_core.a)

# Link the static Rust library into the shared JNI library
target_link_libraries(rust_core_binding
    android
    log
    ${CMAKE_BINARY_DIR}/librust_core.a
)

# System libs needed by the Rust core ( tokio, etc. )
find_library(log_lib log)
find_library(android_lib android)
find_library(openssl_lib crypto)
find_library(ssl_lib ssl)
