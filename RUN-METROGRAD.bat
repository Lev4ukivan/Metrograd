@echo off
setlocal EnableExtensions
cd /d "%~dp0"
chcp 65001 >nul

rem Locate an already built JAR first.
set "APP_JAR="
if exist "%~dp0Metrograd.jar" set "APP_JAR=%~dp0Metrograd.jar"
if not defined APP_JAR if exist "%~dp0build\libs\Metrograd.jar" set "APP_JAR=%~dp0build\libs\Metrograd.jar"
if not defined APP_JAR if exist "%~dp0build\console-dist\Metrograd.jar" set "APP_JAR=%~dp0build\console-dist\Metrograd.jar"

rem If this is the source project and no JAR exists yet, build it with Gradle.
if not defined APP_JAR (
    if not exist "%~dp0gradlew.bat" (
        echo ERROR: Metrograd.jar was not found and Gradle launcher is missing.
        goto :FAILED
    )
    echo Metrograd.jar was not found. Building it with Gradle...
    call "%~dp0gradlew.bat" --no-daemon jar
    if errorlevel 1 (
        echo ERROR: Gradle could not build Metrograd.jar.
        goto :FAILED
    )
    if exist "%~dp0build\libs\Metrograd.jar" set "APP_JAR=%~dp0build\libs\Metrograd.jar"
)

if not defined APP_JAR (
    echo ERROR: Metrograd.jar was not created.
    echo Check the Gradle output above and make sure the first build has internet access.
    goto :FAILED
)

if not exist "%~dp0data\reference\stations.csv" (
    echo ERROR: data\reference\stations.csv was not found.
    echo Keep the data folder next to this batch file.
    goto :FAILED
)

where java >nul 2>nul
if errorlevel 1 (
    echo ERROR: Java was not found in PATH. Install JDK 16 and configure JAVA_HOME/PATH.
    goto :FAILED
)

echo Starting Metrograd...
java -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dsun.stderr.encoding=UTF-8 -jar "%APP_JAR%" %*
set "APP_EXIT_CODE=%ERRORLEVEL%"
if not "%APP_EXIT_CODE%"=="0" (
    echo.
    echo ERROR: Metrograd finished with exit code %APP_EXIT_CODE%.
    echo See logs\metrospb.log for details.
    pause
    exit /b %APP_EXIT_CODE%
)

endlocal
exit /b 0

:FAILED
echo.
echo Check that JDK 16 is selected and that Gradle can download its dependencies on the first run.
pause
endlocal
exit /b 1
