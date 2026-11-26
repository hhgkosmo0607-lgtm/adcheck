@echo off
rem Briefly: see Run\local\README.md. This file only calls run.mjs
chcp 65001 >nul
title Briefly (dev-safe)
node "%~dp0run.mjs" dev --safe --open
pause
