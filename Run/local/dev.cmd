@echo off
rem Briefly: see Run\local\README.md. This file only calls run.mjs
chcp 65001 >nul
title Briefly (dev)
node "%~dp0run.mjs" dev --open
pause
