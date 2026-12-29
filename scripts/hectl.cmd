@echo off
rem SPDX-License-Identifier: GPL-3.0-or-later
rem HyperEnhanced PC-first CLI thin launcher (Windows CMD)
setlocal
set "PYTHONIOENCODING=utf-8"
set "ENTRY=%~dp0..\tools\hectl\hectl.py"
if not exist "%ENTRY%" (
  echo error[1]: hectl entry not found: %ENTRY% 1>&2
  exit /b 1
)
where python >nul 2>nul
if %errorlevel%==0 (
  python "%ENTRY%" %*
  exit /b %errorlevel%
)
where py >nul 2>nul
if %errorlevel%==0 (
  py -3 "%ENTRY%" %*
  exit /b %errorlevel%
)
echo error[1]: Python 3 not found in PATH. Install Python 3.9+ first. 1>&2
exit /b 1
