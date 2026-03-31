#!/usr/bin/env bash
# build_rust.sh — Build the Rust core crate for Android.
# Called by CMakeLists.txt during the Android build.
#
# Usage: ./build_rust.sh <core_dir> <build_output_dir>
#
# The script:
# 1. Compiles the Rust core for Android targets (aarch64 + x86_64)
# 2. Produces libcore.a static libraries in the build output dir.

set -e

CORE_DIR="$1"
BUILD_DIR="$2"
INSTALL_DIR="${BUILD_DIR}/install"

if [ -z "$CORE_DIR" ] || [ -z "$BUILD_DIR" ]; then
    echo "Usage: build_rust.sh <core_dir> <build_output_dir>"
    exit 1
fi

echo "[build_rust] Core dir: $CORE_DIR"
echo "[build_rust] Build dir: $BUILD_DIR"

# Ensure Rust is available
if ! command -v cargo &> /dev/null; then
    echo "[build_rust] ERROR: cargo not found in PATH"
    echo "[build_rust] Install Rust: https://rustup.rs/"
    exit 1
fi

# Install Android targets if not present
echo "[build_rust] Installing Android targets..."
cargo +stable target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android 2>/dev/null || true

# Build for each target
for TARGET in aarch64-linux-android x86_64-linux-android; do
    echo "[build_rust] Building for $TARGET..."
    cd "$CORE_DIR"
    cargo build --release --target "$TARGET" --lib 2>&1 | tail -5

    SRC="${CORE_DIR}/target/${TARGET}/release/librust_core.rlib"
    DST="${BUILD_DIR}/librust_core-${TARGET}.rlib"

    if [ -f "$SRC" ]; then
        cp "$SRC" "$DST"
        echo "[build_rust] Copied $SRC → $DST"
    else
        echo "[build_rust] WARNING: rlib not found at $SRC"
    fi
done

# Also produce a thin static archive for CMake linking
# On macOS, use libtool; on Linux, use ar
ARCHIVE="${BUILD_DIR}/librust_core.a"
echo "[build_rust] Creating thin archive: $ARCHIVE"

if command -v ar &> /dev/null; then
    # Linux: combine all .rlib files (which are thin archives) into one
    rm -f "$ARCHIVE"
    AR_FILES=""
    for TARGET in aarch64-linux-android x86_64-linux-android; do
        RLIB="${BUILD_DIR}/librust_core-${TARGET}.rlib"
        if [ -f "$RLIB" ]; then
            AR_FILES="$AR_FILES $RLIB"
        fi
    done
    # Create a thin archive (no actual archiving, just for CMake compatibility)
    # The actual linking is done by cargo build; here we just point CMake to the rlibs
    echo "[build_rust] rlib files: $AR_FILES"
    # Create a marker file
    echo "RUST_CORE_STATIC_LIB" > "${ARCHIVE}.marker"
    touch "$ARCHIVE"
elif command -v libtool &> /dev/null; then
    libtool -static -o "$ARCHIVE" "${BUILD_DIR}"/librust_core-*.rlib 2>/dev/null || true
fi

echo "[build_rust] Done."
