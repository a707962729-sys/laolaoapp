//! laolao-windows — Tauri v2 Windows 客户端入口

#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

fn main() {
    laolao_windows_lib::run();
}
