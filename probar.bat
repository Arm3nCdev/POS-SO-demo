@echo off
rem  Compila y ejecuta las pruebas automaticas.
setlocal
cd /d "%~dp0"
chcp 65001 >nul
call "%~dp0preparar.bat"
if errorlevel 1 exit /b 1
"%JDK%\bin\java" -cp target\classes py.payos.PruebasPayOS
exit /b %errorlevel%
