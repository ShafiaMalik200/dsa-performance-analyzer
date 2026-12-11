@echo off
rem Builds the project if needed, starts the dashboard and opens it in the browser.
cd /d "%~dp0"
if not exist out\com\dsa\analyzer\web\WebServer.class call build.bat
if not exist out\com\dsa\analyzer\web\WebServer.class exit /b 1
java -Xmx1g -cp out com.dsa.analyzer.web.WebServer --open %*
