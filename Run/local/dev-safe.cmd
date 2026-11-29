@echo off
rem AdCheck: see Run\local\README.md. This file only calls run.mjs
chcp 65001 >nul
title AdCheck (dev-safe)
node "%~dp0run.mjs" dev --safe --open
pause
