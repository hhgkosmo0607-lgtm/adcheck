@echo off
rem Briefly: see Run\local\README.md. This file only calls run.mjs
chcp 65001 >nul
node "%~dp0run.mjs" stop
pause
