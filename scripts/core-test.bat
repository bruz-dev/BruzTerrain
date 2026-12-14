@echo off
cd /d "%~dp0.."
set "OUT=%TEMP%\bruzterrain-core-%RANDOM%"
mkdir "%OUT%"
javac -encoding UTF-8 -d "%OUT%" src\main\java\dev\bruz\terrain\core\*.java src\test\java\dev\bruz\terrain\core\*.java
if errorlevel 1 exit /b 1
java -cp "%OUT%" dev.bruz.terrain.core.CoreTest %*
set RESULT=%errorlevel%
rmdir /s /q "%OUT%"
exit /b %RESULT%
