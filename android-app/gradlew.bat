@echo off
setlocal
set "APP_HOME=%~dp0"
set "JAVA_EXE=java.exe"
if defined JAVA_HOME set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
"%JAVA_EXE%" -Dfile.encoding=UTF-8 -Xmx64m -Xms64m %JAVA_OPTS% %GRADLE_OPTS% -Dorg.gradle.appname=gradlew -jar "%APP_HOME%gradle\wrapper\gradle-wrapper.jar" %*
set "EXIT_CODE=%ERRORLEVEL%"
endlocal & exit /b %EXIT_CODE%
