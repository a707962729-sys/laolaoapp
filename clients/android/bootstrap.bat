@rem Windows Gradle bootstrap script
@rem Usage: .\bootstrap.bat
@rem Requires: Java 17+ in PATH

@echo off
setlocal

set GRADLE_VERSION=8.7
set GRADLE_ZIP=gradle-%GRADLE_VERSION%-bin.zip
set GRADLE_URL=https://services.gradle.org/distributions/%GRADLE_ZIP%
set GRADLE_TMP=%TEMP%\gradle-%GRADLE_VERSION%

echo [bootstrap] Checking Java...
java -version >nul 2>&1
if errorlevel 1 (
    echo [bootstrap] Java not found. Install Java 17+ from https://adoptium.net/
    exit /b 1
)

echo [bootstrap] Downloading Gradle %GRADLE_VERSION%...
if not exist "%GRADLE_TMP%\bin\gradle.bat" (
    powershell -Command "Invoke-WebRequest -Uri '%GRADLE_URL%' -OutFile '%TEMP%\%GRADLE_ZIP%'"
    powershell -Command "Expand-Archive -Path '%TEMP%\%GRADLE_ZIP%' -DestinationPath '%TEMP%' -Force"
)

echo [bootstrap] Generating Gradle Wrapper...
cd /d "%~dp0"
call "%GRADLE_TMP%\bin\gradle.bat" wrapper --gradle-version %GRADLE_VERSION%

echo [bootstrap] Verifying wrapper...
call gradlew.bat --version

echo.
echo [bootstrap] Done! Next:
echo   1. Edit local.properties — set sdk.dir to your Android SDK path
echo   2. Run: gradlew.bat assembleDebug
