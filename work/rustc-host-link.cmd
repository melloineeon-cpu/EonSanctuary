@echo off
python "%~dp0rustc-host-link.py" %*
exit /b %errorlevel%
