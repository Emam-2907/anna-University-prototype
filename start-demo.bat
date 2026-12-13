@echo off
echo Starting MedCore Digital Healthcare Management System (Local Demo Mode)...
echo Once "Started DhmsApplication" appears below, open http://localhost:8080 in your browser.
echo.
cd /d "%~dp0backend"
start "" http://localhost:8080
mvn spring-boot:run "-Dspring-boot.run.profiles=localtest"
pause
