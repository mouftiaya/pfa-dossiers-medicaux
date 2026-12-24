@echo off
rem Double-click: backend + Angular app with MySQL (phpMyAdmin). Create the databases first (database\mysql\create-databases.sql).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-all.ps1" -WithFrontend -Mysql
pause
