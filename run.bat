@echo off
cd /d "%~dp0"
java -Xmx1g -cp out com.dsa.analyzer.cli.Main %*
