@echo off
REM SOA System Startup Script
REM Ports: Auth(9001) Product(9002) Order(9003) Reporting(9004) Frontend(3000)

echo ========================================
echo   GreenFlow - Quản trị bán hàng
echo ========================================
echo.
echo Starting 5 services on ports: 9001-9004, 3000
echo Login: admin / 123456
echo.

cd /d "%~dp0"
if not exist "%~dp0.env" (
    echo Missing .env. Copy .env.example to .env and set the required values.
    pause
    exit /b 1
)

for /f "usebackq eol=# tokens=1,* delims==" %%A in ("%~dp0.env") do (
    if not "%%A"=="" set "%%A=%%B"
)

for %%V in (DB_USERNAME DB_PASSWORD JWT_SECRET RABBITMQ_USERNAME RABBITMQ_PASSWORD) do (
    if not defined %%V (
        echo Missing required environment variable: %%V
        pause
        exit /b 1
    )
)

powershell -NoProfile -Command "$client = New-Object System.Net.Sockets.TcpClient; try { $client.Connect('localhost', 5672); exit 0 } catch { exit 1 } finally { $client.Dispose() }" >nul 2>nul
if errorlevel 1 (
    echo RabbitMQ must be running at localhost:5672 before starting the services.
    pause
    exit /b 1
)

pause

echo [1/5] Auth Service (9001)...
cd /d "%~dp0services\auth-service"
start "Auth-9001" cmd /k "sbt -Dhttp.port=9001 run"
timeout /t 10 /nobreak

echo [2/5] Product Service (9002)...
cd /d "%~dp0services\product-service"
start "Product-9002" cmd /k "sbt -Dhttp.port=9002 run"
timeout /t 10 /nobreak

echo [3/5] Order Service (9003)...
cd /d "%~dp0services\order-service"
start "Order-9003" cmd /k "sbt -Dhttp.port=9003 run"
timeout /t 10 /nobreak

echo [4/5] Reporting Service (9004)...
cd /d "%~dp0services\reporting-service"
start "Reporting-9004" cmd /k "sbt -Dhttp.port=9004 run"
timeout /t 10 /nobreak

echo [5/5] Frontend (3000)...
cd /d "%~dp0frontend"
start "Frontend-3000" cmd /k "npm install && node server.js"

echo.
echo All services starting... Wait for all windows to show "Server started"
echo Access: http://localhost:3000
pause
