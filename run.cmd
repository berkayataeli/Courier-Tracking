@echo off
rem One command to build, test, start and try the application on Windows.
rem   run                run the tests, start the app in the background, send the demo route
rem   run --skip-tests   same, without running the tests
rem   run stop           stop the app
rem   run -Port 9090     use another port (default 8080)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run.ps1" %*
