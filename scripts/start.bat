@echo off
setlocal

REM === mq-portal one-click start ===
REM NOTE: JDK 17+ required. Do NOT read system JAVA_HOME (it points to JDK 8 on this machine).
REM Override with MQ_PORTAL_JAVA_HOME if your JDK17 lives elsewhere.

docker version >nul 2>&1
if not errorlevel 1 goto dockerok
echo [start] starting Docker Desktop...
start "" "C:\Program Files\Docker\Docker\Docker Desktop.exe"
:waitdocker
timeout /t 5 >nul
docker version >nul 2>&1
if errorlevel 1 goto waitdocker
:dockerok
echo [start] docker engine ready

if defined MQ_PORTAL_JAVA_HOME (set "JAVA_BIN=%MQ_PORTAL_JAVA_HOME%\bin\java.exe") else (set "JAVA_BIN=C:\Users\Administrator\.jdks\ms-17.0.16\bin\java.exe")

cd /d %~dp0\..
if not exist target\mq-portal-0.1.0.jar (
    echo [start] jar not found, building...
    call mvn clean package -DskipTests
)

echo [start] launching mq-portal at http://localhost:8080 ...
if "%1"=="mysql" (set "EXTRA_ARGS=--spring.profiles.active=mysql") else (set "EXTRA_ARGS=")
"%JAVA_BIN%" -jar target\mq-portal-0.1.0.jar %EXTRA_ARGS%
