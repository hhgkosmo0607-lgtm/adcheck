@echo off
rem AdCheck: see Run\local\README.md. This file only calls run.mjs (real services)
chcp 65001 >nul
title AdCheck (real)
node "%~dp0run.mjs" real --open
pause
