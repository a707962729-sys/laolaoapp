#!/usr/bin/env bash
# bootstrap.sh — Bootstrap the Android project on a fresh machine.
#
# Usage: ./bootstrap.sh
# Requirements: curl, unzip, Java 17+ (for Gradle)

set -e

ANDROID_DIR="$(cd "$(dirname "$0")" && pwd)"

echo "[bootstrap] Setting up Gradle Wrapper..."

# 1. Download the Gradle distribution (no system Gradle required)
GRADLE_VERSION="8.7"
GRADLE_ZIP="gradle-${GRADLE_VERSION}-bin.zip"
GRADLE_URL="https://services.gradle.org/distributions/${GRADLE_ZIP}"

if ! command -v java &> /dev/null; then
    echo "[bootstrap] Java not found. Installing via Homebrew..."
    if command -v brew &> /dev/null; then
        brew install openjdk@17
        export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
    else
        echo "[bootstrap] ERROR: Java not found and Homebrew not available."
        echo "Install Java 17+ manually: https://adoptium.net/"
        exit 1
    fi
fi

echo "[bootstrap] Java: $(java -version 2>&1 | head -1)"

# 2. Download and extract Gradle
GRADLE_TMP="/tmp/gradle-${GRADLE_VERSION}"
if [ ! -d "$GRADLE_TMP" ]; then
    echo "[bootstrap] Downloading Gradle ${GRADLE_VERSION}..."
    curl -fsSL "$GRADLE_URL" -o "/tmp/${GRADLE_ZIP}"
    unzip -q "/tmp/${GRADLE_ZIP}" -d /tmp/
fi

# 3. Use Gradle to generate the wrapper (creates gradle-wrapper.jar)
echo "[bootstrap] Generating Gradle Wrapper..."
cd "$ANDROID_DIR"
"$GRADLE_TMP/bin/gradle" wrapper --gradle-version "$GRADLE_VERSION"
chmod +x gradlew

# 4. Verify
echo "[bootstrap] Verifying wrapper..."
./gradlew --version

echo ""
echo "[bootstrap] ✅ Done! Next steps:"
echo "  1. Edit local.properties — set sdk.dir to your Android SDK path"
echo "  2. Install Android SDK: brew install --cask android-sdk"
echo "  3. Run: ./gradlew assembleDebug"
