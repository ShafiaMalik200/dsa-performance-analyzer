@echo off
cd /d "%~dp0"
rem Optional: keeps a local copy of Chart.js so the charts also work without internet.
curl -fL -o frontend\js\vendor\chart.umd.min.js https://cdnjs.cloudflare.com/ajax/libs/Chart.js/4.4.1/chart.umd.min.js
if errorlevel 1 (echo DOWNLOAD FAILED & exit /b 1)
echo Chart.js saved. Reload the dashboard.
