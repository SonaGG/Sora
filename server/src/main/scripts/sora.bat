@echo off
setlocal
set "java=java"
if defined JAVA_HOME set "java=%JAVA_HOME%\bin\java"
"%java%" -Xss64m --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow "-Dsora.home=%~dp0.." -cp "%~dp0..\server\*" gg.sona.sora.server.Launcher %*
exit /b %ERRORLEVEL%
