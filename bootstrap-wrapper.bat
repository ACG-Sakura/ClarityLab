@echo off
setlocal
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle is not installed or not on PATH.
  echo Install Gradle 9.5.0, then run this script again.
  exit /b 1
)
gradle wrapper --gradle-version 9.5.0 --distribution-type bin
if errorlevel 1 exit /b %errorlevel%
echo Gradle Wrapper generated. You can now run gradlew.bat :app:testDebugUnitTest :app:assembleDebug
