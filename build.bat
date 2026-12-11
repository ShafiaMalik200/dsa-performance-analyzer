@echo off
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
javac -encoding UTF-8 -Xlint:all -sourcepath src\main\java;src\test\java -d out src\main\java\com\dsa\analyzer\cli\Main.java src\main\java\com\dsa\analyzer\web\WebServer.java src\test\java\com\dsa\analyzer\SelfTests.java src\test\java\com\dsa\analyzer\WebTests.java
if errorlevel 1 (echo BUILD FAILED & exit /b 1)
echo Build OK -^> out\
