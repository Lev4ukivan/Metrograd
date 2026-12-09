@echo off
setlocal
set "APP_HOME=%~dp0"
for %%I in ("%APP_HOME%.") do set "APP_HOME=%%~fI"

if not defined GRADLE_USER_HOME set "GRADLE_USER_HOME=%USERPROFILE%\.gradle"
set "GRADLE_VERSION=8.14.8"
set "GRADLE_INSTALL_ROOT=%GRADLE_USER_HOME%\metrograd-bootstrap\distributions"
set "GRADLE_HOME=%GRADLE_INSTALL_ROOT%\gradle-%GRADLE_VERSION%"

if not exist "%GRADLE_HOME%\bin\gradle.bat" (
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%APP_HOME%\gradle\bootstrap\download-gradle.ps1" -InstallRoot "%GRADLE_INSTALL_ROOT%" -Version "%GRADLE_VERSION%"
    if errorlevel 1 exit /b %errorlevel%
)

call "%GRADLE_HOME%\bin\gradle.bat" -p "%APP_HOME%" %*
exit /b %errorlevel%
