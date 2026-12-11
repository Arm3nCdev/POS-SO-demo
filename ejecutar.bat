@echo off
rem  Compila e inicia PayOS. Se puede indicar otro puerto: ejecutar.bat 9090
setlocal
title PayOS - Simulador de POS
cd /d "%~dp0"
chcp 65001 >nul
call "%~dp0preparar.bat"
if errorlevel 1 (
    pause
    exit /b 1
)
"%JDK%\bin\java" -cp target\classes py.payos.Aplicacion %*
if errorlevel 1 pause
