@echo off
cd /d "%~dp0"
echo Building Seismic Sense... this can take a few minutes. Please wait.
call gradlew.bat build --stacktrace --no-configuration-cache > build-log.txt 2>&1
if %ERRORLEVEL% EQU 0 (
    echo.
    echo BUILD SUCCESSFUL. Your mod is in build\libs\
    explorer build\libs
) else (
    echo.
    echo BUILD FAILED. Opening build-log.txt - send that file to Claude.
    notepad build-log.txt
)
pause
