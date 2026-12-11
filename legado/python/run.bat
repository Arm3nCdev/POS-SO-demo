@echo off
title PayOS v5.0 - Simulador Didactico FinTech e ISO-8583
color 0b

echo ========================================================
echo        PayOS v5.0 - Simulador de Pagos Electronicos
echo ========================================================
echo.
echo Verificando instalacion de Python...
python --version >nul 2>&1
if %errorlevel% neq 0 (
    echo [ERROR] No se encontro Python en el sistema.
    echo Por favor instale Python 3.9 o superior y agreguelo al PATH.
    pause
    exit /b
)

echo I0niciando servidor Python en segundo plano...
start "" "http://127.0.0.1:5000"
echo.
echo ========================================================
echo Servidor iniciado en: http://127.0.0.1:5000
echo Presione Ctrl+C en esta ventana para detener el servidor.
echo ========================================================
echo.
python app.py

pause

