@echo off
setlocal
pushd "%~dp0" || exit /b 1
set "TOOLS=%~dp0..\..\.tools"
set "MVN=mvn.cmd"
if exist "%TOOLS%\apache-maven-3.9.16\bin\mvn.cmd" set "MVN=%TOOLS%\apache-maven-3.9.16\bin\mvn.cmd"
if exist "%ProgramFiles%\Java\jdk-21\bin\javac.exe" set "JAVA_HOME=%ProgramFiles%\Java\jdk-21"
set "MAVEN_OPTS=%MAVEN_OPTS% -Dfile.encoding=UTF-8"
if exist "%TOOLS%\maven-cache\" (
    call "%MVN%" -B -ntp "-Dmaven.repo.local=%TOOLS%\maven-cache" -f pom.xml test
) else (
    call "%MVN%" -B -ntp -f pom.xml test
)
set "RESULT=%ERRORLEVEL%"
popd
if not "%RESULT%"=="0" echo Test failed. Check your JDK 17 or 21 and Maven installation.
if /I not "%~1"=="--no-pause" pause
exit /b %RESULT%
