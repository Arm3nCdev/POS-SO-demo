@echo off
rem ============================================================
rem  Busca un JDK 17 o superior y compila el proyecto.
rem  Lo usan ejecutar.bat y probar.bat; no hace falta abrirlo.
rem
rem  Por que buscarlo? Es comun tener varias versiones de Java y
rem  que la predeterminada sea antigua (por ejemplo, Java 8).
rem  (Sin acentos a proposito: la consola de Windows los altera.)
rem ============================================================
set "JDK="
call :revisar "%JAVA_HOME%"
for /d %%D in ("%ProgramFiles%\Java\jdk*" "%ProgramFiles%\Eclipse Adoptium\jdk*" "%ProgramFiles%\Microsoft\jdk*" "%USERPROFILE%\.jdks\*") do call :revisar "%%~D"

if not defined JDK (
    echo [ERROR] No se encontro un JDK 17 o superior.
    echo Descarguelo de https://adoptium.net e intente de nuevo.
    exit /b 1
)
echo Usando %JDK%

rem  Se compila desde cero para no mezclar versiones viejas.
if exist target\classes rmdir /s /q target\classes
mkdir target\classes

rem  Las barras se invierten porque javac interpreta \ como escape.
(for /f "delims=" %%F in ('dir /s /b /a-d src\*.java') do @call :anotar "%%F") > target\fuentes.txt

"%JDK%\bin\javac" --release 17 -encoding UTF-8 -d target\classes @target\fuentes.txt
if errorlevel 1 (
    echo [ERROR] No se pudo compilar.
    exit /b 1
)
xcopy /e /i /q /y src\main\resources target\classes >nul
exit /b 0

rem  Acepta la carpeta recibida si contiene un JDK de version 17 o mayor.
:revisar
if defined JDK exit /b
if not exist "%~1\bin\javac.exe" exit /b
if not exist "%~1\release" exit /b
for /f "tokens=2 delims==." %%V in ('findstr /b "JAVA_VERSION=" "%~1\release"') do set "VERSION=%%~V"
set "VERSION=%VERSION:"=%"
if %VERSION% GEQ 17 set "JDK=%~1"
exit /b

:anotar
set "ARCHIVO=%~1"
echo "%ARCHIVO:\=/%"
exit /b
