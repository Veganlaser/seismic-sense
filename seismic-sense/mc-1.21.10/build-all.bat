@echo off
setlocal
cd /d "%~dp0"
if not exist jars mkdir jars
del /q jars\*.jar 2>nul
set FAILED=

echo ============================================
echo  Seismic Sense - building Fabric, NeoForge, Forge
echo  (the first build of each takes several minutes)
echo ============================================

for %%L in (fabric neoforge forge) do (
    echo.
    echo --- Building %%L ...
    pushd %%L
    call gradlew.bat build --stacktrace --no-configuration-cache > build-log.txt 2>&1
    if errorlevel 1 (
        echo     FAILED  - see %%L\build-log.txt
        set FAILED=1
        set FAILED_%%L=1
    ) else (
        echo     OK
        for %%J in (build\libs\*.jar) do (
            echo %%~nJ | findstr /i /c:"-sources" >nul || copy /y "%%J" "..\jars\" >nul
        )
    )
    popd
)

echo.
echo ============================================
if defined FAILED (
    echo  Some builds failed. Send the build-log.txt from each failed folder to Claude.
    if defined FAILED_fabric notepad fabric\build-log.txt
    if defined FAILED_neoforge notepad neoforge\build-log.txt
    if defined FAILED_forge notepad forge\build-log.txt
) else (
    echo  All builds OK. Your jars are in the "jars" folder.
)
if exist jars\*.jar explorer jars
echo ============================================
pause
