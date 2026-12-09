@echo off
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -d out src\coolserve\*.java
if errorlevel 1 (echo Compile failed. Make sure JDK 17 or newer is installed: run "javac -version" & pause & exit /b 1)
echo Starting CoolServe... open http://localhost:8080 in your browser.
java -cp out coolserve.Server 8080
pause
