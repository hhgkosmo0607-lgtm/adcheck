@echo off
rem Briefly: see Run\local\README.md. This file only calls run.mjs (real services)
chcp 65001 >nul
title Briefly (real)
node "%~dp0run.mjs" real --open
pause
