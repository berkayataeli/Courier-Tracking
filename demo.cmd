@echo off
rem Runs demo.ps1 without changing the system's PowerShell execution policy.
rem Usage: demo [-BaseUrl http://localhost:8080]
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0demo.ps1" %*
