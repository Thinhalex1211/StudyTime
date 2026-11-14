@echo off
setlocal
cd /d "%~dp0"
echo StudyTime: build APK, unit tests and lint.
call gradlew.bat assembleDebug testDebugUnitTest lintDebug --console=plain
if errorlevel 1 (
  echo BUILD FAILED. Read the first error above.
  echo Check JDK 17, SDK 35 and Internet access. See README.md.
  pause
  exit /b 1
)
echo SUCCESS. APK: app\build\outputs\apk\debug\app-debug.apk
echo Tests: app\build\reports\tests\testDebugUnitTest\index.html
echo Lint: app\build\reports\lint-results-debug.html
pause
