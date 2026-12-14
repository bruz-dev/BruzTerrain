@echo off
cd /d "%~dp0.."
if exist gradlew.bat (call gradlew.bat clean build) else (call gradle clean build)
exit /b %errorlevel%
